package com.subdebt.nativeapp.ui.theme

import com.subdebt.nativeapp.data.GlassRenderMode

enum class GlassSurfaceRole {
    FLOATING_CONTROL,
    SELECTED_PILL,
    SHEET_HEADER,
    HERO_HEADER,
    CONTENT_GROUP,
    PRIVATE_SURFACE,
}

enum class EffectiveGlassTreatment(
    val label: String,
) {
    LIVE_GLASS("Live glass"),
    LIGHTWEIGHT_GLASS("Lightweight glass"),
    SOLID("Solid"),
}

enum class GlassDecisionReason {
    PRIVATE_SURFACE,
    CONTENT_GROUP,
    USER_SOLID,
    USER_LIGHTWEIGHT,
    LEGACY_REDUCED_EFFECTS,
    API_BELOW_31,
    LOW_RAM_HINT,
    NO_HARDWARE_ACCEL,
    NO_BACKDROP,
    ROLE_NOT_FLOATING,
    CAPABLE_LIVE,
}

data class GlassDecision(
    val treatment: EffectiveGlassTreatment,
    val allowBlur: Boolean,
    val allowRefraction: Boolean,
    val reason: GlassDecisionReason,
)

object GlassRenderingPolicy {
    const val MIN_RENDER_EFFECT_API = 31
    const val MIN_REFRACTION_API = 33

    fun decide(
        role: GlassSurfaceRole,
        userMode: GlassRenderMode,
        sdkInt: Int,
        isLowRamDevice: Boolean,
        isHardwareAccelerated: Boolean = true,
        hasBackdropSource: Boolean,
        legacyReducedEffects: Boolean = false,
    ): GlassDecision =
        when {
            role == GlassSurfaceRole.PRIVATE_SURFACE ->
                GlassDecision(
                    EffectiveGlassTreatment.SOLID,
                    false,
                    false,
                    GlassDecisionReason.PRIVATE_SURFACE,
                )
            role == GlassSurfaceRole.CONTENT_GROUP ->
                GlassDecision(
                    EffectiveGlassTreatment.SOLID,
                    false,
                    false,
                    GlassDecisionReason.CONTENT_GROUP,
                )
            userMode == GlassRenderMode.SOLID -> GlassDecision(EffectiveGlassTreatment.SOLID, false, false, GlassDecisionReason.USER_SOLID)
            legacyReducedEffects -> GlassDecision(EffectiveGlassTreatment.SOLID, false, false, GlassDecisionReason.LEGACY_REDUCED_EFFECTS)
            userMode == GlassRenderMode.LIGHTWEIGHT ->
                GlassDecision(
                    EffectiveGlassTreatment.LIGHTWEIGHT_GLASS,
                    false,
                    false,
                    GlassDecisionReason.USER_LIGHTWEIGHT,
                )
            sdkInt < MIN_RENDER_EFFECT_API ->
                GlassDecision(
                    EffectiveGlassTreatment.LIGHTWEIGHT_GLASS,
                    false,
                    false,
                    GlassDecisionReason.API_BELOW_31,
                )
            isLowRamDevice -> GlassDecision(EffectiveGlassTreatment.LIGHTWEIGHT_GLASS, false, false, GlassDecisionReason.LOW_RAM_HINT)
            !isHardwareAccelerated ->
                GlassDecision(
                    EffectiveGlassTreatment.LIGHTWEIGHT_GLASS,
                    false,
                    false,
                    GlassDecisionReason.NO_HARDWARE_ACCEL,
                )
            !hasBackdropSource -> GlassDecision(EffectiveGlassTreatment.LIGHTWEIGHT_GLASS, false, false, GlassDecisionReason.NO_BACKDROP)
            role != GlassSurfaceRole.FLOATING_CONTROL && role != GlassSurfaceRole.SELECTED_PILL ->
                GlassDecision(EffectiveGlassTreatment.LIGHTWEIGHT_GLASS, false, false, GlassDecisionReason.ROLE_NOT_FLOATING)
            else ->
                GlassDecision(
                    treatment = EffectiveGlassTreatment.LIVE_GLASS,
                    allowBlur = true,
                    allowRefraction = sdkInt >= MIN_REFRACTION_API,
                    reason = GlassDecisionReason.CAPABLE_LIVE,
                )
        }

    fun resolve(
        role: GlassSurfaceRole,
        userMode: GlassRenderMode,
        sdkInt: Int,
        isLowRamDevice: Boolean,
        hasBackdropSource: Boolean,
        legacyReducedEffects: Boolean = false,
        isHardwareAccelerated: Boolean = true,
    ): EffectiveGlassTreatment =
        decide(
            role = role,
            userMode = userMode,
            sdkInt = sdkInt,
            isLowRamDevice = isLowRamDevice,
            isHardwareAccelerated = isHardwareAccelerated,
            hasBackdropSource = hasBackdropSource,
            legacyReducedEffects = legacyReducedEffects,
        ).treatment
}
