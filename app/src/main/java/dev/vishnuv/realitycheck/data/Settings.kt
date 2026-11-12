package dev.vishnuv.realitycheck.data

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.vishnuv.realitycheck.market.isCreatorId
import dev.vishnuv.realitycheck.scene.SceneRef
import dev.vishnuv.realitycheck.scene.VictimSize
import dev.vishnuv.realitycheck.scene.VictimSpot
import java.io.IOException
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import dev.vishnuv.realitycheck.stats.Stats

// A corrupt file would throw on every read, forever (the service included): start again from the defaults
private val Context.settings by preferencesDataStore(
    "settings",
    corruptionHandler = ReplaceFileCorruptionHandler { e ->
        Stats.error("settings file corrupt", e)
        emptyPreferences()
    },
)

// The picked scene and how many of its frames show ("Frames shown", saved per scene; null: all of them).
// edition: goes up when an installed scene gets new files, which leaves its ref the same.
data class PickedScene(val ref: SceneRef, val framesShown: Int?, val edition: Int)

// Onboarding's own keys. done: onboarding ended (one way). checked: the one-time check for returning users ran.
// firstDay: the ISO date onboarding ended, for the review prompt. touched: the store holds any other key.
data class FirstLaunchPrefs(val done: Boolean, val checked: Boolean, val firstDay: String?, val touched: Boolean)

@Singleton
class SettingsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val limitDays: LimitDayDao,
) {
    val dailyLimit: Flow<Int> = context.settings.data.map { it[DAILY_LIMIT] ?: DEFAULT_LIMIT }

    // keepOldDefault runs before the first read, so no reader ever sees the baby where the cat was meant
    // (a failed write is tried again at the next read)
    private val sceneData = context.settings.data.onStart {
        try {
            keepOldDefault()
        } catch (e: IOException) {
            Stats.error("keepOldDefault failed", e)
        }
    }

    val scene: Flow<SceneRef> = sceneData.map { SceneRef.decode(it[SCENE]) }

    val picked: Flow<PickedScene> = sceneData.map {
        val ref = SceneRef.decode(it[SCENE])
        PickedScene(ref, it[framesShownKey(ref)], it[SCENE_EDITION] ?: 0)
    }

    // An installed scene has new files. A whole remake has different frames, so its "Frames shown" no longer applies.
    suspend fun sceneReplaced(ref: SceneRef, clearFramesShown: Boolean) {
        context.settings.edit {
            it[SCENE_EDITION] = (it[SCENE_EDITION] ?: 0) + 1
            if (clearFramesShown) it.remove(framesShownKey(ref))
        }
    }

    suspend fun framesShown(ref: SceneRef): Int? = context.settings.data.first()[framesShownKey(ref)]

    suspend fun setFramesShown(ref: SceneRef, frames: Int?) {
        context.settings.edit { if (frames == null) it.remove(framesShownKey(ref)) else it[framesShownKey(ref)] = frames }
    }

    // Living scenes keep moving all the time (about 2 fps), not only for 10 s after each reel
    val livingAlwaysOn: Flow<Boolean> = context.settings.data.map { it[LIVING_ALWAYS_ON] ?: false }

    suspend fun setLivingAlwaysOn(on: Boolean) {
        context.settings.edit { it[LIVING_ALWAYS_ON] = on }
    }

    // Market creators this phone doesn't show (their opaque ids; hiding is per phone)
    val hiddenCreators: Flow<Set<String>> = context.settings.data.map { it[HIDDEN_CREATORS] ?: emptySet() }

    suspend fun hideCreator(creator: String) {
        if (!isCreatorId(creator)) return
        context.settings.edit { it[HIDDEN_CREATORS] = (it[HIDDEN_CREATORS] ?: emptySet()) + creator }
    }

    suspend fun clearHiddenCreators() {
        context.settings.edit { it.remove(HIDDEN_CREATORS) }
    }

    // Where the user dragged the victim over reel apps, for every scene
    val victimSpot: Flow<VictimSpot> = context.settings.data.map { VictimSpot.decode(it[VICTIM_SIDE], it[VICTIM_Y]) }

    suspend fun setVictimSpot(spot: VictimSpot) {
        context.settings.edit {
            it[VICTIM_SIDE] = spot.side.name
            it[VICTIM_Y] = spot.y
        }
    }

    val victimSize: Flow<Int> = context.settings.data.map {
        VictimSize.decode(it[VICTIM_SIZE], it[OLD_VICTIM_SIZE], it[VICTIM_BIG] ?: false)
    }

    suspend fun setVictimSize(percent: Int) {
        context.settings.edit {
            it[VICTIM_SIZE] = VictimSize.clamp(percent)
            it.remove(OLD_VICTIM_SIZE)
        }
    }

    // Keep the existing double-tap shortcut, using the same preference as the home sheet.
    suspend fun toggleVictimBig() {
        context.settings.edit {
            it[VICTIM_SIZE] = VictimSize.toggled(VictimSize.decode(it[VICTIM_SIZE], it[OLD_VICTIM_SIZE], it[VICTIM_BIG] ?: false))
            it.remove(OLD_VICTIM_SIZE)
        }
    }

    val themeMode: Flow<ThemeMode> = context.settings.data.map { ThemeMode.decode(it[THEME_MODE]) }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.settings.edit { it[THEME_MODE] = mode.name }
    }

    suspend fun setScene(ref: SceneRef) {
        context.settings.edit { it[SCENE] = ref.encode() }
    }

    suspend fun setDailyLimit(value: Int) {
        var old = DEFAULT_LIMIT
        val new = value.coerceIn(MIN_LIMIT, MAX_LIMIT)
        context.settings.edit {
            old = it[DAILY_LIMIT] ?: DEFAULT_LIMIT
            it[DAILY_LIMIT] = new
        }
        // The record judges each day by the limit it had, so a change is kept with its date
        if (new != old) {
            try {
                limitDays.recordChange(LocalDate.now().toString(), old, new)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The setting is saved; a missing history row only makes the record use the setting
                Stats.error("limit history not saved", e)
            }
        }
    }

    val firstLaunch: Flow<FirstLaunchPrefs> = context.settings.data.map { prefs ->
        FirstLaunchPrefs(
            done = prefs[ONBOARDING_DONE] ?: false,
            checked = prefs[ONBOARDING_CHECKED] ?: false,
            firstDay = prefs[FIRST_DAY],
            touched = prefs.asMap().keys.any { it !in ONBOARDING_KEYS },
        )
    }

    // Done and checked in one edit, so no crash can leave one without the other. The first day is kept from the first finish.
    suspend fun finishOnboarding(today: String) {
        context.settings.edit {
            it[ONBOARDING_DONE] = true
            it[ONBOARDING_CHECKED] = true
            if (it[FIRST_DAY] == null) it[FIRST_DAY] = today
        }
    }

    suspend fun markChecked() {
        context.settings.edit { it[ONBOARDING_CHECKED] = true }
    }

    // Read and written in one edit, so two moments at once can't both pass the rule
    suspend fun claimReviewAsk(today: String, due: (asks: Int, lastDay: String?) -> Boolean): Boolean {
        var claimed = false
        context.settings.edit {
            // Builds before the count asked once at most and kept only that they had, not the day
            val asks = it[REVIEW_ASKS] ?: if (it[REVIEW_ASKED] == true) 1 else 0
            if (!due(asks, it[REVIEW_LAST_DAY])) return@edit
            it[REVIEW_ASKS] = asks + 1
            it[REVIEW_LAST_DAY] = today
            claimed = true
        }
        return claimed
    }

    // What reviewDue judges by, read without claiming an ask (Home's widget card waits for a review ask that is due)
    suspend fun reviewAsks(): Pair<Int, String?> {
        val prefs = context.settings.data.first()
        return (prefs[REVIEW_ASKS] ?: if (prefs[REVIEW_ASKED] == true) 1 else 0) to prefs[REVIEW_LAST_DAY]
    }

    // The pet's "Made it through yesterday." on Home (goodMorningDue): read and written in one edit, so it shows once a day
    suspend fun claimGoodMorning(today: String, due: (lastDay: String?) -> Boolean): Boolean {
        var claimed = false
        context.settings.edit {
            if (!due(it[GOOD_MORNING_DAY])) return@edit
            it[GOOD_MORNING_DAY] = today
            claimed = true
        }
        return claimed
    }

    // The pet's market question on a scene's page (marketAskDue): read and written in one edit, so two pages opened
    // the same day can't both ask
    suspend fun claimMarketAsk(today: String, due: (lastDay: String?) -> Boolean): Boolean {
        var claimed = false
        context.settings.edit {
            if (!due(it[MARKET_ASK_DAY])) return@edit
            it[MARKET_ASK_DAY] = today
            claimed = true
        }
        return claimed
    }

    // The Share button's market tip (marketTipDue), once ever: true the one time it may show
    suspend fun claimMarketTip(due: (shown: Boolean) -> Boolean): Boolean {
        var claimed = false
        context.settings.edit {
            if (!due(it[MARKET_TIP_SHOWN] == true)) return@edit
            it[MARKET_TIP_SHOWN] = true
            claimed = true
        }
        return claimed
    }

    // Once per install, at the first process start of a build with the baby as the default: a user who finished
    // onboarding and never saved a scene was on the cat by default, so the cat is saved for them. A fresh install
    // isn't onboarded yet at that moment, so it keeps the baby.
    suspend fun keepOldDefault() {
        context.settings.edit {
            if (it[DEFAULT_KEPT] == true) return@edit
            it[DEFAULT_KEPT] = true
            if (it[ONBOARDING_DONE] == true && SCENE !in it) it[SCENE] = OLD_DEFAULT
        }
    }

    // The first release's pet, limit and theme, each only where this store has nothing of its own yet
    suspend fun importLegacy(i: LegacyImport) {
        context.settings.edit {
            if (i.limit != null && DAILY_LIMIT !in it) it[DAILY_LIMIT] = i.limit.coerceIn(MIN_LIMIT, MAX_LIMIT)
            if (i.scene != null && SCENE !in it) it[SCENE] = i.scene.encode()
            if (i.theme != null && THEME_MODE !in it) it[THEME_MODE] = i.theme.name
        }
    }

    companion object {
        const val DEFAULT_LIMIT = 30
        const val MIN_LIMIT = 1
        const val MAX_LIMIT = 500
        private val DAILY_LIMIT = intPreferencesKey("daily_limit")
        private val SCENE = stringPreferencesKey("scene")
        private val SCENE_EDITION = intPreferencesKey("scene_edition")
        private val THEME_MODE = stringPreferencesKey("theme_mode")
        private val LIVING_ALWAYS_ON = booleanPreferencesKey("living_always_on")
        private val HIDDEN_CREATORS = stringSetPreferencesKey("hidden_creators")
        private val VICTIM_SIDE = stringPreferencesKey("victim_side")
        private val VICTIM_Y = floatPreferencesKey("victim_y")
        // A percent of 68 dp; victim_size_percent was a percent of 80 dp (builds of 2026-11-09 only)
        private val VICTIM_SIZE = intPreferencesKey("pet_size_percent")
        private val OLD_VICTIM_SIZE = intPreferencesKey("victim_size_percent")
        private val VICTIM_BIG = booleanPreferencesKey("victim_big")
        private val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        private val ONBOARDING_CHECKED = booleanPreferencesKey("onboarding_checked")
        private val FIRST_DAY = stringPreferencesKey("first_day")
        private val REVIEW_ASKED = booleanPreferencesKey("review_asked")
        private val REVIEW_ASKS = intPreferencesKey("review_asks")
        private val REVIEW_LAST_DAY = stringPreferencesKey("review_last_day")
        private val DEFAULT_KEPT = booleanPreferencesKey("default_kept")
        private val MARKET_ASK_DAY = stringPreferencesKey("market_ask_day")
        private val GOOD_MORNING_DAY = stringPreferencesKey("good_morning_day")
        private val MARKET_TIP_SHOWN = booleanPreferencesKey("market_tip_shown")
        // The default scene before the baby
        private const val OLD_DEFAULT = "CAT"
        // DEFAULT_KEPT is written at every first start, so it mustn't make a fresh install look like a tester
        private val ONBOARDING_KEYS = setOf(ONBOARDING_DONE, ONBOARDING_CHECKED, FIRST_DAY, REVIEW_ASKED, REVIEW_ASKS, REVIEW_LAST_DAY, DEFAULT_KEPT)
        private fun framesShownKey(ref: SceneRef) = intPreferencesKey("frames_shown:${ref.encode()}")
    }
}
