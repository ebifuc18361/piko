package app.crimera.patches.newx.misc.videofit

import app.crimera.patches.newx.utils.unsupportedOnMount
import app.crimera.patches.newx.settings.Categories
import app.crimera.patches.newx.settings.newXToggle
import app.crimera.patches.settings.settingStrings
import app.crimera.patches.newx.utils.Constants.COMPATIBILITY_NEW_X
import app.crimera.patches.common.requireExactlyOne
import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.patch

private const val EXTENSION_DESCRIPTOR = "Lapp/morphe/extension/newx/misc/VideoFitOverride;"

// The player configuration data class keeps its Kotlin toString labels across releases, while
// its class and enum names are obfuscated. Its first constructor argument is the videoScale enum
// (Zoom, Fill, FixedWidth, Fit); both the PlayerView path and the custom video output read it.
private object PlayerConfigurationToStringFingerprint : Fingerprint(
    name = "toString",
    returnType = "Ljava/lang/String;",
    parameters = listOf(),
    strings = listOf("PlayerConfiguration(videoScale="),
)

// The immersive (tap-to-open) video screen picks its own scale before building the player
// configuration: upright videos close to the screen shape get Zoom plus top/bottom insets.
// The data class keeps its Kotlin toString label; its constructor is (bottomInset, scale, topInset).
private object ImmersiveVideoCoverToStringFingerprint : Fingerprint(
    name = "toString",
    returnType = "Ljava/lang/String;",
    parameters = listOf(),
    strings = listOf("ImmersiveVideoCover(bottomInsetPx="),
)

@Suppress("unused")
val newXFitVideoToScreenPatch =
    patch(
        name = "NewX: Fit videos to screen",
        description =
            "Shows the whole video frame in the fullscreen player instead of zooming in and cropping the edges.",
    ) {
        unsupportedOnMount()
        compatibleWith(COMPATIBILITY_NEW_X)
        category("NewX patches")

        newXToggle(
            id = "newx.post_actions_media.fit_video_to_screen",
            category = Categories.TIMELINE,
            strings = settingStrings("piko_newx_fit_video_to_screen_title", summary = "piko_newx_fit_video_to_screen_summary"),
            order = 102,
            defaultValue = true,
        )

        execute {
            val match =
                requireExactlyOne(
                    label = "NewX PlayerConfiguration toString",
                    candidates = PlayerConfigurationToStringFingerprint.matchAllOrNull().orEmpty(),
                )
            val classDef = match.classDef
            // The enum type is the first constructor parameter of the full constructor.
            val constructors =
                classDef.methods.filter { it.name == "<init>" && it.parameterTypes.isNotEmpty() }
            val scaleType =
                constructors.maxByOrNull { it.parameterTypes.size }?.parameterTypes?.first()?.toString()
                    ?: throw PatchException("NewX PlayerConfiguration has no constructor")
            val targets = constructors.filter { it.parameterTypes.first().toString() == scaleType }
            if (targets.isEmpty()) throw PatchException("NewX PlayerConfiguration constructors not found")

            targets.forEach { constructor ->
                constructor.addInstructions(
                    0,
                    """
                        invoke-static/range { p1 .. p1 }, $EXTENSION_DESCRIPTOR->apply(Ljava/lang/Object;)Ljava/lang/Object;
                        move-result-object p1
                        check-cast p1, $scaleType
                    """,
                )
            }

            // Optional: older or newer releases may not have the immersive cover model.
            ImmersiveVideoCoverToStringFingerprint.matchAllOrNull().orEmpty().singleOrNull()?.let { cover ->
                val coverConstructors =
                    cover.classDef.methods.filter { method ->
                        method.name == "<init>" &&
                            method.parameterTypes.map(CharSequence::toString) == listOf("I", scaleType, "I")
                    }
                if (coverConstructors.size != 1) {
                    throw PatchException("NewX ImmersiveVideoCover constructor not found")
                }
                // Match the native non-Zoom result exactly: Fit with no cover insets.
                coverConstructors.single().addInstructions(
                    0,
                    """
                        invoke-static { p2, p1 }, $EXTENSION_DESCRIPTOR->coverInset(Ljava/lang/Object;I)I
                        move-result p1
                        invoke-static { p2, p3 }, $EXTENSION_DESCRIPTOR->coverInset(Ljava/lang/Object;I)I
                        move-result p3
                        invoke-static/range { p2 .. p2 }, $EXTENSION_DESCRIPTOR->apply(Ljava/lang/Object;)Ljava/lang/Object;
                        move-result-object p2
                        check-cast p2, $scaleType
                    """,
                )
            }
        }
    }
