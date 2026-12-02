package app.dabrogost.patches.twitch.home

import app.dabrogost.patches.shared.Constants.TWITCH_COMPATIBILITY
import app.dabrogost.patches.twitch.common.enableGqlFilterFlag
import app.dabrogost.patches.twitch.common.findSingleClass
import app.dabrogost.patches.twitch.common.hasToStringLiteral
import app.dabrogost.patches.twitch.common.replaceMethodBody
import app.dabrogost.patches.twitch.common.twitchGqlFilterBasePatch
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch

@Suppress("unused")
val hideContinueWatchingPatch = bytecodePatch(
    name = "Hide Continue Watching",
    description = "Hides the Continue Watching section from the Following feed.",
    default = true,
) {
    compatibleWith(TWITCH_COMPATIBILITY)
    dependsOn(twitchGqlFilterBasePatch)

    execute {
        // 1. React Native Following feed ContinueWatchingFeedVod GQL filter
        enableGqlFilterFlag("isHideContinueWatchingEnabled")

        // 2. Native Following feed ResumeWatching section: always report empty (Lj4i;->a()Z)
        val resumeWatchingClass = findSingleClass("Following ResumeWatching section") { cls ->
            cls.hasToStringLiteral("ResumeWatching(vods=")
        }
        val isEmptyMethod = resumeWatchingClass.methods.firstOrNull {
            it.parameters.isEmpty() && it.returnType == "Z"
        } ?: throw PatchException("isEmpty() method not found on ${resumeWatchingClass.type}")

        replaceMethodBody(
            targetClass = resumeWatchingClass,
            method = isEmptyMethod,
            localsCount = 1,
            smaliBody = """
                const/4 v0, 0x1
                return v0
            """.trimIndent(),
        )
    }
}
