package io.github.nekoouo.patches.netflix.dualsubs

import app.morphe.patcher.patch.BytecodePatchContext
import app.morphe.patcher.patch.PatchException
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference

internal data class ResolvedHooks(
    val pvvClass: ClassDef,
    val setCurrentSessionMethod: Method,
    val setCurrentSessionIputIndex: Int,
    val releaseMethodE: Method,
    val releaseMethodM: Method,
    val controlsOwnerClass: ClassDef,
    val controlsWokenMethod: Method,
    val configMap: Map<String, String>
)

/**
 * Patch-time anti-obfuscation resolver orchestrating PlayerActivity verification,
 * PlaylistVideoView lifecycle hooks, oBM.bq() controls hook, and ManifestSymbolResolver.
 */
internal object SymbolResolver {
    private const val PLAYER_ACTIVITY_DESC = "Lcom/netflix/mediaclient/ui/player/PlayerActivity;"

    fun resolve(context: BytecodePatchContext): ResolvedHooks {
        // 0. Verify unobfuscated fullscreen PlayerActivity host class exists for runtime gating.
        if (context.classDefByOrNull(PLAYER_ACTIVITY_DESC) == null) {
            throw PatchException("Required fullscreen host class missing: $PLAYER_ACTIVITY_DESC")
        }

        // 1. PlaylistVideoView
        val pvvClass = context.findUniqueClassByStrings(
            "PlaylistVideoView",
            "com.netflix.mediaclient.intent.action.PLAYER_LOCAL_PLAYBACK_ENDED",
            "com.netflix.mediaclient.intent.action.PLAYER_LOCAL_PLAYBACK_STARTED"
        )
        val setCurrentSessionMethod = pvvClass.methods.singleOrNull { m ->
            m.name == "setCurrentSession" && m.returnType == "V" && m.parameterTypes.size == 1
        } ?: throw PatchException("Failed to locate PlaylistVideoView.setCurrentSession(session)")

        val sessionIfaceType = setCurrentSessionMethod.parameterTypes[0].toString()
        val setSessionInsns = setCurrentSessionMethod.instructionsOrThrow()
        val iputIndex = setSessionInsns.indexOfFirst { insn ->
            insn.opcode == Opcode.IPUT_OBJECT &&
                (insn as? ReferenceInstruction)?.reference?.let { ref ->
                    ref is FieldReference && ref.definingClass == pvvClass.type && ref.type == sessionIfaceType
                } == true
        }
        if (iputIndex < 0) {
            throw PatchException("Failed to locate session field write in setCurrentSession")
        }
        val pvvSessionField = ((setSessionInsns[iputIndex] as ReferenceInstruction).reference as FieldReference).name

        val pvvGetPosMethod = pvvClass.methods.firstOrNull { m ->
            m.parameterTypes.isEmpty() &&
                m.returnType == "J" &&
                AccessFlags.PUBLIC.isSet(m.accessFlags) &&
                AccessFlags.FINAL.isSet(m.accessFlags) &&
                m.readsField(pvvClass.type, pvvSessionField) &&
                m.callsMethod { ref ->
                    ref.definingClass == sessionIfaceType && ref.parameterTypes.isEmpty() && ref.returnType == "J"
                }
        } ?: throw PatchException("Failed to locate PlaylistVideoView position getter ()J")

        val releaseMethodE = pvvClass.methods.singleOrNull { m ->
            m.parameterTypes.isEmpty() &&
                m.returnType == "V" &&
                m.containsString("com.netflix.mediaclient.intent.action.PLAYER_LOCAL_PLAYBACK_ENDED")
        } ?: throw PatchException("Failed to locate PlaylistVideoView release method e()")

        val releaseMethodM = pvvClass.methods.singleOrNull { m ->
            m.parameterTypes.isEmpty() &&
                m.returnType == "V" &&
                m != releaseMethodE &&
                m.callsMethod { ref ->
                    ref.definingClass == pvvClass.type &&
                        ref.name == releaseMethodE.name &&
                        ref.parameterTypes.isEmpty()
                } &&
                m.callsMethod { ref -> ref.name == "removeAllViewsInLayout" }
        } ?: throw PatchException("Failed to locate PlaylistVideoView release method m()")

        // 2. Controls woken hook (oBM.bq()) - explicitly guarded against elapsedRealtime timeout block.
        val oBmClass = context.findUniqueClassByStrings(
            "SPY-17130 Start playback with null videoId",
            "releaseVideoGroup"
        )
        val interactionClass = context.findUniqueClassByStrings("PlayerUserInteraction") { cls ->
            AccessFlags.PUBLIC.isSet(cls.accessFlags) &&
                AccessFlags.FINAL.isSet(cls.accessFlags) &&
                cls.staticFields.any { f -> f.type == cls.type }
        }
        val interactionSingleton = interactionClass.staticFields.firstOrNull { it.type == interactionClass.type }
            ?: throw PatchException("Failed to locate PlayerUserInteraction singleton field")

        val controlsWokenMethod = oBmClass.methods.singleOrNull { m ->
            m.parameterTypes.isEmpty() &&
                m.returnType == "V" &&
                AccessFlags.PUBLIC.isSet(m.accessFlags) &&
                AccessFlags.FINAL.isSet(m.accessFlags) &&
                m.instructionsList().any { insn ->
                    insn.opcode == Opcode.SGET_OBJECT &&
                        (insn as? ReferenceInstruction)?.reference?.let { ref ->
                            ref is FieldReference &&
                                ref.definingClass == interactionClass.type &&
                                ref.name == interactionSingleton.name
                        } == true
                } &&
                !m.callsMethod { ref -> ref.name == "elapsedRealtime" }
        } ?: throw PatchException("Failed to locate controls-woken method (oBM.bq) without elapsedRealtime")

        // 3. Manifest / hydration config map (21 used getters, fail-fast)
        val configMap = linkedMapOf(
            "pvvSessionField" to pvvSessionField,
            "pvvGetPositionMsMethod" to pvvGetPosMethod.name
        )
        configMap.putAll(ManifestSymbolResolver.resolve(context))

        return ResolvedHooks(
            pvvClass = pvvClass,
            setCurrentSessionMethod = setCurrentSessionMethod,
            setCurrentSessionIputIndex = iputIndex,
            releaseMethodE = releaseMethodE,
            releaseMethodM = releaseMethodM,
            controlsOwnerClass = oBmClass,
            controlsWokenMethod = controlsWokenMethod,
            configMap = configMap
        )
    }
}
