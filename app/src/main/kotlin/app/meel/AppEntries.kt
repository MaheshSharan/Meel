package app.meel

import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import app.meel.feature.account.AccountPageScreen
import app.meel.feature.account.AccountScreen
import app.meel.feature.activities.ActivityScreen
import app.meel.feature.activities.EditScreen
import app.meel.feature.activities.HeatmapScreen
import app.meel.feature.activities.LogScreen
import app.meel.feature.activities.RouteScreen
import app.meel.feature.activities.ShareScreen
import app.meel.feature.progress.ProgressScreen
import app.meel.feature.record.LiveScreen
import app.meel.feature.record.ReadyScreen
import app.meel.feature.today.HomeActions
import app.meel.feature.today.HomeScreen
import app.meel.feature.today.StepsScreen
import app.meel.feature.today.StreakScreen
import app.meel.feature.today.WeekScreen

/** Which screen every key opens, and where each one leads. */
internal fun appEntries(nav: TabNavigation, openReady: (isWalk: Boolean) -> Unit, onStarted: () -> Unit) = entryProvider<NavKey> {
    entry<HomeKey> {
        HomeScreen(
            HomeActions(
                openReady, { nav.open(StepsKey) }, { nav.open(WeekKey) }, { nav.open(StreakKey) },
                { nav.open(ActivityKey(it)) }, { nav.openTab(LogKey) },
                onImport = {
                    nav.isImportAsked = true
                    nav.openTab(LogKey)
                },
                onAdd = { nav.open(EditKey(null)) },
            ),
        )
    }
    entry<LogKey> {
        LogScreen({ nav.open(ActivityKey(it)) }, { nav.open(EditKey(null)) }, openReady, nav.isImportAsked, onImportAsked = { nav.isImportAsked = false })
    }
    entry<ProgressKey> { ProgressScreen({ nav.open(ActivityKey(it)) }, { nav.open(HeatmapKey) }) }
    entry<AccountKey> { AccountScreen({ nav.open(AccountPageKey(it)) }) }
    entry<ReadyKey> { key ->
        ReadyScreen(key.isWalk, nav::back, {
            onStarted()
            // It may sit on another tab's stack, which going home does not clear.
            nav.remove(key)
            nav.goHome()
            nav.open(LiveKey)
        })
    }
    entry<LiveKey> { LiveScreen(nav::back, { nav.remove(LiveKey) }) }
    entry<StepsKey> { StepsScreen(nav::back) }
    entry<WeekKey> { WeekScreen(nav::back, { nav.open(ActivityKey(it)) }, openReady) }
    entry<StreakKey> { StreakScreen(nav::back, { nav.open(ActivityKey(it)) }) }
    entry<HeatmapKey> { HeatmapScreen(nav::back) }
    entry<ActivityKey> { key ->
        ActivityScreen(
            key.id, key.isFresh, nav::back, { nav.open(EditKey(key.id)) }, { nav.open(ShareKey(key.id)) },
            { nav.open(RouteKey(key.id)) }, { nav.open(ActivityKey(it)) },
            {
                nav.remove(key)
                nav.open(ActivityKey(it))
            },
        )
    }
    entry<RouteKey> { key -> RouteScreen(key.id, nav::back) }
    entry<EditKey> { key -> EditScreen(key.id, nav::back) }
    entry<ShareKey> { key -> ShareScreen(key.id, nav::back) }
    entry<AccountPageKey> { key -> AccountPageScreen(key.page, nav::back, { nav.open(AccountPageKey(it)) }) }
}
