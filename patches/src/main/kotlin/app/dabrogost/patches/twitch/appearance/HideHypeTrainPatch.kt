package app.dabrogost.patches.twitch.appearance

import app.dabrogost.patches.shared.Constants.TWITCH_COMPATIBILITY
import app.dabrogost.patches.twitch.common.constStrings
import app.dabrogost.patches.twitch.common.enableGqlFilterFlag
import app.dabrogost.patches.twitch.common.findSingleClass
import app.dabrogost.patches.twitch.common.methodRef
import app.dabrogost.patches.twitch.common.replaceMethodBody
import app.dabrogost.patches.twitch.common.twitchGqlFilterBasePatch
import app.dabrogost.patches.twitch.player.enableRnOverlayHideFlag
import app.dabrogost.patches.twitch.player.rnPlayerOverlayBasePatch
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode

private const val GQL_FEED_FILTER_TYPE = "Lapp/dabrogost/extension/twitch/gql/GqlFeedFilter;"
private const val WEBSOCKET_MODULE_TYPE = "Lcom/facebook/react/modules/websocket/WebSocketModule;"

@Suppress("unused")
val hideHypeTrainPatch = bytecodePatch(
    name = "Hide Hype Train in chat",
    description = "Hides Hype Train banners, overlays, and reward callouts in chat.",
    default = true,
) {
    compatibleWith(TWITCH_COMPATIBILITY)
    dependsOn(twitchGqlFilterBasePatch, rnPlayerOverlayBasePatch)

    execute {
        // 1. Strip GQL Hype Train queries (GetOngoingHypeTrain, GetOngoingPinata,
        // GetHypeTrainExecution, BulkAllActiveHypeTrainStatuses).
        enableGqlFilterFlag("isHideHypeTrainEnabled")

        // 2. Defense-in-depth: hide RN Hype Train banner/overlay/callout views if ever mounted.
        enableRnOverlayHideFlag("isHideRnHypeTrainEnabled")

        // 3. Drop live React Native Hermes PubSub Hype Train frames inside WebSocketModule's
        // text-message listener before they reach JS HypeTrainHighlightService.
        val wsListenerClass = findSingleClass("React Native WebSocket text message listener") { cls ->
            cls.methods.any { m ->
                !AccessFlags.STATIC.isSet(m.accessFlags) &&
                    m.returnType == "V" &&
                    m.parameters.size == 2 &&
                    m.parameters[1].type == "Ljava/lang/String;" &&
                    m.constStrings().let { strs ->
                        "websocketMessage" in strs && "text" in strs && "data" in strs
                    } &&
                    m.implementation?.instructions?.any { ins ->
                        ins.methodRef()?.let {
                            it.definingClass == WEBSOCKET_MODULE_TYPE &&
                                (it.name == "sendEvent" || it.name == "access\$sendEvent")
                        } == true
                    } == true
            }
        }
        val onTextMessage = wsListenerClass.methods.first { m ->
            !AccessFlags.STATIC.isSet(m.accessFlags) &&
                m.returnType == "V" &&
                m.parameters.size == 2 &&
                m.parameters[1].type == "Ljava/lang/String;" &&
                m.constStrings().let { strs ->
                    "websocketMessage" in strs && "text" in strs && "data" in strs
                }
        }
        val regCount = onTextMessage.implementation?.registerCount
            ?: throw PatchException("Missing code on ${wsListenerClass.type}->${onTextMessage.name}")
        if (regCount < 4) {
            throw PatchException(
                "Expected at least 1 local register on ${wsListenerClass.type}->${onTextMessage.name}, got $regCount",
            )
        }
        onTextMessage.addInstructions(
            0,
            """
            invoke-static {p2}, $GQL_FEED_FILTER_TYPE->shouldDropWebSocketMessage(Ljava/lang/String;)Z
            move-result v0
            if-eqz v0, :allow_ws_msg
            return-void
            :allow_ws_msg
            nop
            """.trimIndent(),
        )

        // 4. Disable the shared native Hype Train provider presenter (Lkyk;->j()V) that feeds both
        // portrait community-highlight and landscape chat Hype Train presenters.
        val hypeTrainTrackerClass = findSingleClass("Native Hype Train analytics tracker") { cls ->
            cls.methods.any { m -> "hype_train_card_interaction" in m.constStrings() }
        }
        val providerPresenterClass = findSingleClass("Native Hype Train provider presenter") { cls ->
            cls.superclass == "Ltv/twitch/android/core/mvp/presenter/RxPresenter;" &&
                cls.fields.any { it.type == "Ltv/twitch/android/util/CoreDateUtil;" } &&
                cls.fields.any { it.type == "Ltv/twitch/android/core/mvp/viewdelegate/EventDispatcher;" } &&
                cls.fields.any { it.type == hypeTrainTrackerClass.type } &&
                cls.methods.any { m ->
                    !AccessFlags.STATIC.isSet(m.accessFlags) &&
                        !AccessFlags.CONSTRUCTOR.isSet(m.accessFlags) &&
                        m.parameters.isEmpty() &&
                        m.returnType == "V" &&
                        m.implementation?.instructions?.any { ins ->
                            ins.opcode == Opcode.INVOKE_SUPER &&
                                ins.methodRef()?.let {
                                    it.definingClass == "Ltv/twitch/android/core/mvp/presenter/BasePresenter;" &&
                                        it.parameterTypes.isEmpty() &&
                                        it.returnType == "V"
                                } == true
                        } == true
                }
        }
        val onActiveMethod = providerPresenterClass.methods.firstOrNull { m ->
            !AccessFlags.STATIC.isSet(m.accessFlags) &&
                !AccessFlags.CONSTRUCTOR.isSet(m.accessFlags) &&
                m.parameters.isEmpty() &&
                m.returnType == "V" &&
                m.implementation?.instructions?.any { ins ->
                    ins.opcode == Opcode.INVOKE_SUPER &&
                        ins.methodRef()?.let {
                            it.definingClass == "Ltv/twitch/android/core/mvp/presenter/BasePresenter;" &&
                                it.parameterTypes.isEmpty() &&
                                it.returnType == "V"
                        } == true
                } == true
        } ?: throw PatchException(
            "onActive lifecycle method not found on ${providerPresenterClass.type}",
        )
        val superRef = onActiveMethod.instructions
            .first { ins ->
                ins.opcode == Opcode.INVOKE_SUPER &&
                    ins.methodRef()?.definingClass == "Ltv/twitch/android/core/mvp/presenter/BasePresenter;"
            }.methodRef()!!

        replaceMethodBody(
            targetClass = providerPresenterClass,
            method = onActiveMethod,
            localsCount = 0,
            smaliBody = """
                invoke-super {p0}, ${superRef.definingClass}->${superRef.name}()V
                return-void
            """.trimIndent(),
        )
    }
}
