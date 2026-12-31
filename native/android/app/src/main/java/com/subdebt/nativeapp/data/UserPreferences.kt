package com.subdebt.nativeapp.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine

enum class AppearanceMode(
    val key: String,
    val label: String,
) {
    SYSTEM("system", "System"),
    LIGHT("light", "Light"),
    DARK("dark", "Dark"),
    AMOLED("amoled", "AMOLED"),
    ;

    companion object {
        fun fromKey(key: String?): AppearanceMode = entries.firstOrNull { it.key == key } ?: SYSTEM
    }
}

enum class AccentOption(
    val key: String,
    val label: String,
) {
    DYNAMIC("dynamic", "System"),
    TEAL("teal", "SubDebt"),
    BLUE("blue", "Blue"),
    INDIGO("indigo", "Indigo"),
    EMERALD("emerald", "Emerald"),
    PURPLE("purple", "Purple"),
    ORANGE("orange", "Orange"),
    ROSE("rose", "Rose"),
    SLATE("slate", "Neutral"),
    AMBER("amber", "Amber"),
    ;

    companion object {
        fun fromKey(key: String?): AccentOption = entries.firstOrNull { it.key == key } ?: TEAL
    }
}

enum class RowDensity(
    val key: String,
    val label: String,
) {
    COMFORTABLE("comfortable", "Comfortable"),
    COMPACT("compact", "Compact"),
    ;

    companion object {
        fun fromKey(key: String?): RowDensity = entries.firstOrNull { it.key == key } ?: COMFORTABLE
    }
}

enum class OnboardingGoal(
    val key: String,
    val title: String,
    val description: String,
) {
    TRACK_SPENDING("spending", "Track spending", "Log daily expenses, splits, refunds, and monthly caps."),
    MANAGE_ACCOUNTS("accounts", "Manage accounts", "Keep bank, cash, wallet, and savings balances aligned."),
    KEEP_KHATA("khata", "Keep a khata", "Track money given, received, and partial settlements."),
    ;

    companion object {
        fun fromKey(key: String?): OnboardingGoal? = entries.firstOrNull { it.key == key }
    }
}

enum class GlassRenderMode(
    val key: String,
    val label: String,
    val summary: String,
) {
    AUTO("auto", "Auto", "Live glass when supported, lightweight on older phones."),
    LIGHTWEIGHT("lightweight", "Lightweight", "Directional highlights with no blur. Best for Android 11 / 2 GB RAM."),
    SOLID("solid", "Solid", "Opaque high-contrast surfaces with zero transparency."),
    ;

    companion object {
        fun fromKey(
            key: String?,
            legacyReducedEffects: Boolean,
        ): GlassRenderMode =
            when {
                key != null -> entries.firstOrNull { it.key == key } ?: AUTO
                legacyReducedEffects -> SOLID
                else -> AUTO
            }
    }
}

data class AppPreferences(
    val appearanceMode: AppearanceMode = AppearanceMode.SYSTEM,
    val accentOption: AccentOption = AccentOption.TEAL,
    val rowDensity: RowDensity = RowDensity.COMFORTABLE,
    val glassRenderMode: GlassRenderMode = GlassRenderMode.AUTO,
    val reducedEffects: Boolean = false,
    val reduceMotion: Boolean = false,
    val privacyMaskEnabled: Boolean = false,
    val hiddenHomeSections: Set<String> = emptySet(),
    val onboardingDone: Boolean = false,
    val onboardingGoal: OnboardingGoal? = null,
    val telegramHomeDismissed: Boolean = false,
    val telegramOpenedOnce: Boolean = false,
    val accountBrands: Map<String, String> = emptyMap(),
)

interface PreferencesRepository {
    fun showImportedDefaults(json: String?) {}

    val preferencesFlow: Flow<AppPreferences>

    suspend fun setAccountBrand(
        accountId: String,
        brandId: String?,
    ) {}

    suspend fun setAppearanceMode(mode: AppearanceMode)

    suspend fun setAccentOption(accent: AccentOption)

    suspend fun setRowDensity(density: RowDensity)

    suspend fun setGlassRenderMode(mode: GlassRenderMode) {}

    suspend fun setReducedEffects(enabled: Boolean)

    suspend fun setReduceMotion(enabled: Boolean)

    suspend fun setPrivacyMaskEnabled(enabled: Boolean)

    suspend fun setHiddenHomeSections(hidden: Set<String>)

    suspend fun setOnboardingDone(
        done: Boolean,
        goal: OnboardingGoal? = null,
    )

    suspend fun setTelegramHomeDismissed(dismissed: Boolean) {}

    suspend fun setTelegramOpenedOnce(opened: Boolean) {}
}

private val Context.subDebtDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "subdebt_native_prefs",
)

class UserPreferencesStore(
    private val context: Context,
) : PreferencesRepository {
    private object Keys {
        val ACCOUNT_BRANDS = stringSetPreferencesKey("account_brands_v1")
        val APPEARANCE = stringPreferencesKey("appearance_mode")
        val ACCENT = stringPreferencesKey("accent_option")
        val DENSITY = stringPreferencesKey("row_density")
        val GLASS_MODE = stringPreferencesKey("glass_render_mode_v1")
        val REDUCED_EFFECTS = booleanPreferencesKey("reduced_effects")
        val REDUCE_MOTION = booleanPreferencesKey("reduce_motion")
        val PRIVACY_MASK = booleanPreferencesKey("privacy_mask_enabled")
        val HIDDEN_HOME = stringPreferencesKey("hidden_home_sections")
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done_v2")
        val ONBOARDING_GOAL = stringPreferencesKey("onboarding_goal_v2")
        val TELEGRAM_DISMISSED = booleanPreferencesKey("telegram_home_dismissed_v1")
        val TELEGRAM_OPENED = booleanPreferencesKey("telegram_opened_once_v1")
    }

    private val imported = MutableStateFlow<String?>(null)

    override fun showImportedDefaults(json: String?) {
        imported.value = json
    }

    override val preferencesFlow: Flow<AppPreferences> =
        context.subDebtDataStore.data.combine(imported) { prefs, raw ->
            val legacy = raw?.let { runCatching { org.json.JSONObject(it) }.getOrNull() }
            val hiddenRaw = prefs[Keys.HIDDEN_HOME].orEmpty()
            val legacyReduced = prefs[Keys.REDUCED_EFFECTS] ?: false
            val glassMode = GlassRenderMode.fromKey(prefs[Keys.GLASS_MODE], legacyReduced)
            AppPreferences(
                accountBrands =
                    prefs[Keys.ACCOUNT_BRANDS].orEmpty().associate { pair ->
                        pair.substringBeforeLast('|') to pair.substringAfterLast('|')
                    },
                appearanceMode = AppearanceMode.fromKey(prefs[Keys.APPEARANCE] ?: legacy?.optString("themeMode")?.lowercase()),
                accentOption = AccentOption.fromKey(prefs[Keys.ACCENT] ?: legacy?.optString("accentColor")?.lowercase()),
                rowDensity = RowDensity.fromKey(prefs[Keys.DENSITY] ?: legacy?.optString("cardDensityMode")?.lowercase()),
                glassRenderMode = glassMode,
                reducedEffects = glassMode == GlassRenderMode.SOLID,
                reduceMotion = prefs[Keys.REDUCE_MOTION] ?: false,
                privacyMaskEnabled = prefs[Keys.PRIVACY_MASK] ?: legacy?.optBoolean("privacyModeEnabled") ?: false,
                hiddenHomeSections = hiddenRaw.split(",").filter { it.isNotBlank() }.toSet(),
                onboardingDone = prefs[Keys.ONBOARDING_DONE] ?: false,
                onboardingGoal = OnboardingGoal.fromKey(prefs[Keys.ONBOARDING_GOAL]),
                telegramHomeDismissed = prefs[Keys.TELEGRAM_DISMISSED] ?: false,
                telegramOpenedOnce = prefs[Keys.TELEGRAM_OPENED] ?: false,
            )
        }

    override suspend fun setAccountBrand(
        accountId: String,
        brandId: String?,
    ) {
        context.subDebtDataStore.edit { prefs ->
            val entries = prefs[Keys.ACCOUNT_BRANDS].orEmpty().filterNot { it.substringBeforeLast('|') == accountId }
            prefs[Keys.ACCOUNT_BRANDS] = if (brandId == null) entries.toSet() else entries.toSet() + "$accountId|$brandId"
        }
    }

    override suspend fun setAppearanceMode(mode: AppearanceMode) {
        context.subDebtDataStore.edit { it[Keys.APPEARANCE] = mode.key }
    }

    override suspend fun setAccentOption(accent: AccentOption) {
        context.subDebtDataStore.edit { it[Keys.ACCENT] = accent.key }
    }

    override suspend fun setRowDensity(density: RowDensity) {
        context.subDebtDataStore.edit { it[Keys.DENSITY] = density.key }
    }

    override suspend fun setGlassRenderMode(mode: GlassRenderMode) {
        context.subDebtDataStore.edit {
            it[Keys.GLASS_MODE] = mode.key
            it[Keys.REDUCED_EFFECTS] = (mode == GlassRenderMode.SOLID)
        }
    }

    override suspend fun setReducedEffects(enabled: Boolean) {
        context.subDebtDataStore.edit {
            it[Keys.REDUCED_EFFECTS] = enabled
            it[Keys.GLASS_MODE] = if (enabled) GlassRenderMode.SOLID.key else GlassRenderMode.AUTO.key
        }
    }

    override suspend fun setReduceMotion(enabled: Boolean) {
        context.subDebtDataStore.edit { it[Keys.REDUCE_MOTION] = enabled }
    }

    override suspend fun setPrivacyMaskEnabled(enabled: Boolean) {
        context.subDebtDataStore.edit { it[Keys.PRIVACY_MASK] = enabled }
    }

    override suspend fun setHiddenHomeSections(hidden: Set<String>) {
        context.subDebtDataStore.edit { it[Keys.HIDDEN_HOME] = hidden.joinToString(",") }
    }

    override suspend fun setOnboardingDone(
        done: Boolean,
        goal: OnboardingGoal?,
    ) {
        context.subDebtDataStore.edit {
            it[Keys.ONBOARDING_DONE] = done
            if (goal != null) {
                it[Keys.ONBOARDING_GOAL] = goal.key
            }
        }
    }

    override suspend fun setTelegramHomeDismissed(dismissed: Boolean) {
        context.subDebtDataStore.edit { it[Keys.TELEGRAM_DISMISSED] = dismissed }
    }

    override suspend fun setTelegramOpenedOnce(opened: Boolean) {
        context.subDebtDataStore.edit { it[Keys.TELEGRAM_OPENED] = opened }
    }
}
