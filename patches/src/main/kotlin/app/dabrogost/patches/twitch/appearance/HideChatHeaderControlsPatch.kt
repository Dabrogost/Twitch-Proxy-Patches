package app.dabrogost.patches.twitch.appearance

import app.dabrogost.patches.shared.Constants.TWITCH_COMPATIBILITY
import app.dabrogost.patches.twitch.common.addHelperMethod
import app.dabrogost.patches.twitch.common.constStrings
import app.dabrogost.patches.twitch.common.fieldRef
import app.dabrogost.patches.twitch.common.findSingleClass
import app.dabrogost.patches.twitch.common.hasToStringLiteral
import app.dabrogost.patches.twitch.common.indexOfFirstInsn
import app.dabrogost.patches.twitch.common.ref
import app.dabrogost.patches.twitch.common.replaceMethodBody
import app.dabrogost.patches.twitch.player.enableRnOverlayHideFlag
import app.dabrogost.patches.twitch.player.rnPlayerOverlayBasePatch
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction

private const val UI_HELPERS_TYPE = "Lapp/dabrogost/extension/twitch/ui/UiFilterHelpers;"

@Suppress("unused")
val hideChatHeaderControlsPatch = bytecodePatch(
    name = "Hide Subscribe / Gift Sub / Bits controls above chat",
    description = "Hides Subscribe, Gift a Sub, Upgrade Sub, and Bits buttons above chat while keeping Follow and Notification controls.",
    default = true,
) {
    compatibleWith(TWITCH_COMPATIBILITY)
    dependsOn(rnPlayerOverlayBasePatch)
    extendWith("extensions/twitch.mpe")

    execute {
        enableRnOverlayHideFlag("isHideRnChatHeaderSubControlsEnabled")
        val helpersClass = mutableClassDefBy(UI_HELPERS_TYPE)

        // 1. Chat header Compose button row (Lbv5; + Luw5;)
        val chatHeaderVisible = findSingleClass("ChatHeaderButtonsState.Visible") { cls ->
            cls.hasToStringLiteral("Visible(buttons=") &&
                cls.hasToStringLiteral(", isViewerFollowing=")
        }
        val chatHeaderStateBase = chatHeaderVisible.superclass
            ?: throw PatchException("Superclass missing on ${chatHeaderVisible.type}")
        val chatHeaderHidden = findSingleClass("ChatHeaderButtonsState.Hidden") { cls ->
            cls.superclass == chatHeaderStateBase && cls.hasToStringLiteral("Hidden")
        }
        val hiddenSingletonField = chatHeaderHidden.fields.firstOrNull {
            AccessFlags.STATIC.isSet(it.accessFlags) && it.type == chatHeaderHidden.type
        } ?: throw PatchException("Singleton field missing on ${chatHeaderHidden.type}")
        val visibleButtonsField = chatHeaderVisible.fields.firstOrNull {
            it.type == "Ljava/util/List;"
        } ?: throw PatchException("buttons List field missing on ${chatHeaderVisible.type}")

        val chatHeaderFollowButton = findSingleClass("Chat header FollowButton") { cls ->
            cls.hasToStringLiteral("FollowButton") &&
                cls.methods.any { m -> m.name == "<clinit>" && "follow_button_chat" in m.constStrings() }
        }

        replaceMethodBody(
            targetClass = helpersClass,
            methodName = "shouldKeepChatHeaderButton",
            localsCount = 1,
            smaliBody = """
                instance-of v0, p0, ${chatHeaderFollowButton.type}
                return v0
            """.trimIndent(),
        )

        val chatHeaderVisibleCtor = chatHeaderVisible.methods.firstOrNull {
            it.name == "<init>" && it.parameters.size == 2 && it.parameters[0].type == "Ljava/util/List;"
        } ?: throw PatchException("Constructor not found on ${chatHeaderVisible.type}")
        chatHeaderVisibleCtor.addInstructions(
            0,
            """
            invoke-static/range {p1 .. p1}, $UI_HELPERS_TYPE->filterChatHeaderButtons(Ljava/util/List;)Ljava/util/List;
            move-result-object p1
            """.trimIndent(),
        )

        // Collapse chat_header_buttons_container + spacer to Hidden when all buttons are filtered out.
        val chatHeaderViewDelegate = findSingleClass("ChatHeaderViewDelegate") { cls ->
            cls.superclass == "Ltv/twitch/android/core/mvp/viewdelegate/RxViewDelegate;" &&
                cls.methods.any { m ->
                    m.parameters.size == 1 &&
                        m.parameters[0].type == "Ltv/twitch/android/core/mvp/viewdelegate/ViewDelegateState;" &&
                        m.implementation?.instructions?.any { ins ->
                            ins.opcode == Opcode.IGET_OBJECT && ins.fieldRef()?.type == chatHeaderStateBase
                        } == true
                }
        }
        addHelperMethod(
            targetClass = chatHeaderViewDelegate,
            name = "morpheNormalizeChatHeaderButtons",
            paramTypes = listOf(chatHeaderStateBase),
            returnType = chatHeaderStateBase,
            accessFlags = AccessFlags.PRIVATE.value or AccessFlags.STATIC.value,
            localsCount = 1,
            smaliBody = """
                instance-of v0, p0, ${chatHeaderVisible.type}
                if-eqz v0, :keep
                move-object v0, p0
                check-cast v0, ${chatHeaderVisible.type}
                iget-object v0, v0, ${visibleButtonsField.ref()}
                invoke-interface {v0}, Ljava/util/List;->isEmpty()Z
                move-result v0
                if-eqz v0, :keep
                sget-object p0, ${hiddenSingletonField.ref()}
                :keep
                return-object p0
            """.trimIndent(),
        )
        val chatHeaderRender = chatHeaderViewDelegate.methods.first { m ->
            m.parameters.size == 1 &&
                m.parameters[0].type == "Ltv/twitch/android/core/mvp/viewdelegate/ViewDelegateState;"
        }
        val stateReadIdx = chatHeaderRender.indexOfFirstInsn("read chat header buttons state") { ins ->
            ins.opcode == Opcode.IGET_OBJECT && ins.fieldRef()?.type == chatHeaderStateBase
        }
        val stateReg = (chatHeaderRender.instructions[stateReadIdx] as TwoRegisterInstruction).registerA
        chatHeaderRender.addInstructions(
            stateReadIdx + 1,
            """
            invoke-static/range {v$stateReg .. v$stateReg}, ${chatHeaderViewDelegate.type}->morpheNormalizeChatHeaderButtons($chatHeaderStateBase)$chatHeaderStateBase
            move-result-object v$stateReg
            """.trimIndent(),
        )

        // 2. Player metadata Compose button row (Lgtp;)
        val metadataVisible = findSingleClass("PlayerMetadataButtonsState.Visible") { cls ->
            cls.hasToStringLiteral("Visible(buttons=") &&
                cls.hasToStringLiteral(", onNotificationSettingSelected=")
        }
        val unfollowIcon = findSingleClass("Metadata UnfollowIconButton") {
            it.hasToStringLiteral("UnfollowIconButton")
        }
        val allNotifIcon = findSingleClass("Metadata AllNotificationsIconButton") {
            it.hasToStringLiteral("AllNotificationsIconButton")
        }
        val liveNotifIcon = findSingleClass("Metadata LiveOnlyNotificationsIconButton") {
            it.hasToStringLiteral("LiveOnlyNotificationsIconButton")
        }
        val noneNotifIcon = findSingleClass("Metadata NoneNotificationsIconButton") {
            it.hasToStringLiteral("NoneNotificationsIconButton")
        }
        val personalizedNotifIcon = findSingleClass("Metadata PersonalizedNotificationsIconButton") {
            it.hasToStringLiteral("PersonalizedNotificationsIconButton")
        }
        val iconButtonSuper = unfollowIcon.superclass
            ?: throw PatchException("Superclass missing on ${unfollowIcon.type}")
        val metadataButtonRoot = classDefByOrNull(iconButtonSuper)?.superclass
            ?: throw PatchException("Root button superclass missing on $iconButtonSuper")
        val metadataFollowButton = findSingleClass("Metadata FollowButton") { cls ->
            cls.hasToStringLiteral("FollowButton") &&
                cls.superclass?.let { sc -> classDefByOrNull(sc)?.superclass == metadataButtonRoot } == true
        }

        replaceMethodBody(
            targetClass = helpersClass,
            methodName = "shouldKeepMetadataButton",
            localsCount = 1,
            smaliBody = """
                instance-of v0, p0, ${metadataFollowButton.type}
                if-nez v0, :keep
                instance-of v0, p0, ${unfollowIcon.type}
                if-nez v0, :keep
                instance-of v0, p0, ${allNotifIcon.type}
                if-nez v0, :keep
                instance-of v0, p0, ${liveNotifIcon.type}
                if-nez v0, :keep
                instance-of v0, p0, ${noneNotifIcon.type}
                if-nez v0, :keep
                instance-of v0, p0, ${personalizedNotifIcon.type}
                if-nez v0, :keep
                const/4 v0, 0x0
                return v0
                :keep
                const/4 v0, 0x1
                return v0
            """.trimIndent(),
        )

        val metadataVisibleCtor = metadataVisible.methods.firstOrNull {
            it.name == "<init>" && it.parameters.size == 2 && it.parameters[0].type == "Ljava/util/ArrayList;"
        } ?: throw PatchException("Constructor not found on ${metadataVisible.type}")
        metadataVisibleCtor.addInstructions(
            0,
            """
            invoke-static/range {p1 .. p1}, $UI_HELPERS_TYPE->filterMetadataButtons(Ljava/util/ArrayList;)Ljava/util/ArrayList;
            move-result-object p1
            """.trimIndent(),
        )
    }
}
