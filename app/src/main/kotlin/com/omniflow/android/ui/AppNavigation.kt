package com.omniflow.android.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSerializable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.serialization.NavKeySerializer
import androidx.savedstate.compose.serialization.serializers.MutableStateSerializer
import com.omniflow.core.domain.model.DateRange
import com.omniflow.core.domain.model.LedgerScope
import com.omniflow.core.domain.model.TransactionDetailQuery
import com.omniflow.core.domain.model.TransactionType
import kotlinx.datetime.Instant
import kotlinx.serialization.Serializable

@Serializable
sealed interface OmniRoute : NavKey {
    @Serializable
    data object Home : OmniRoute

    @Serializable
    data object Analytics : OmniRoute

    @Serializable
    data object Search : OmniRoute

    @Serializable
    data object More : OmniRoute

    @Serializable
    data class TransactionDetail(val id: String) : OmniRoute

    @Serializable
    data class RangeDetail(
        val startInclusive: Instant,
        val endExclusive: Instant,
        val ledgerId: String?,
        val type: TransactionType?,
        val primaryCategoryName: String? = null,
        val secondaryCategoryName: String? = null,
        val directPrimaryOnly: Boolean = false,
    ) : OmniRoute {
        constructor(query: TransactionDetailQuery) : this(
            query.date.startInclusive,
            query.date.endExclusive,
            (query.scope as? LedgerScope.Single)?.ledgerId,
            query.type,
            query.primaryCategoryName,
            query.secondaryCategoryName,
            query.directPrimaryOnly,
        )

        val query: TransactionDetailQuery
            get() = TransactionDetailQuery(
                scope = ledgerId?.let(LedgerScope::Single) ?: LedgerScope.All,
                date = DateRange(startInclusive, endExclusive),
                type = type,
                primaryCategoryName = primaryCategoryName,
                secondaryCategoryName = secondaryCategoryName,
                directPrimaryOnly = directPrimaryOnly,
            )
    }

    @Serializable data object MoreSettings : OmniRoute
    @Serializable data object MoreData : OmniRoute
    @Serializable data object MoreAi : OmniRoute
    @Serializable data object MoreImport : OmniRoute
    @Serializable data object MoreExport : OmniRoute
    @Serializable data object MoreRules : OmniRoute
    @Serializable data object MoreReminders : OmniRoute
    @Serializable data object MoreBudgets : OmniRoute
    @Serializable data object MoreLedgers : OmniRoute
    @Serializable data object MoreAccounts : OmniRoute
    @Serializable data object MoreAssets : OmniRoute
    @Serializable data object MoreReconciliation : OmniRoute
    @Serializable data object MoreCategories : OmniRoute
    @Serializable data object MoreTags : OmniRoute
    @Serializable data object MoreAbout : OmniRoute

    @Serializable data class LedgerDetail(val id: String) : OmniRoute
    @Serializable data class AccountDetail(val id: String) : OmniRoute
    @Serializable data class CategoryDetail(val id: String) : OmniRoute
}

internal val TopLevelRoutes = setOf<NavKey>(
    OmniRoute.Home,
    OmniRoute.Analytics,
    OmniRoute.Search,
    OmniRoute.More,
)

@Composable
internal fun rememberOmniNavigationState(): OmniNavigationState {
    val topLevelRoute = rememberSerializable(
        serializer = MutableStateSerializer(NavKeySerializer()),
    ) {
        mutableStateOf<NavKey>(OmniRoute.Home)
    }
    val backStacks = TopLevelRoutes.associateWith { route -> rememberNavBackStack(route) }
    return remember(topLevelRoute, backStacks) {
        OmniNavigationState(topLevelRoute, backStacks)
    }
}

internal class OmniNavigationState(
    topLevelRoute: MutableState<NavKey>,
    val backStacks: Map<NavKey, NavBackStack<NavKey>>,
) {
    var topLevelRoute: NavKey by topLevelRoute

    val currentBackStack: NavBackStack<NavKey>
        get() = backStacks.getValue(topLevelRoute)

    val currentRoute: NavKey
        get() = currentBackStack.last()

    fun navigate(route: NavKey) {
        if (route in backStacks) {
            topLevelRoute = route
        } else if (currentBackStack.lastOrNull() != route) {
            currentBackStack.add(route)
        }
    }

    fun goBack(): Boolean {
        if (currentBackStack.size > 1) {
            currentBackStack.removeLastOrNull()
            return true
        }
        if (topLevelRoute != OmniRoute.Home) {
            topLevelRoute = OmniRoute.Home
            return true
        }
        return false
    }
}

internal fun Modifier.readableContentWidth(maxWidth: Dp = 1040.dp): Modifier =
    widthIn(max = maxWidth).fillMaxWidth().wrapContentWidth(Alignment.CenterHorizontally)

internal fun MorePage.toRoute(): OmniRoute = when (this) {
    MorePage.HOME -> OmniRoute.More
    MorePage.SETTINGS -> OmniRoute.MoreSettings
    MorePage.DATA -> OmniRoute.MoreData
    MorePage.AI -> OmniRoute.MoreAi
    MorePage.IMPORT -> OmniRoute.MoreImport
    MorePage.EXPORT -> OmniRoute.MoreExport
    MorePage.RULES -> OmniRoute.MoreRules
    MorePage.REMINDERS -> OmniRoute.MoreReminders
    MorePage.BUDGETS -> OmniRoute.MoreBudgets
    MorePage.LEDGERS -> OmniRoute.MoreLedgers
    MorePage.ACCOUNTS -> OmniRoute.MoreAccounts
    MorePage.ASSETS -> OmniRoute.MoreAssets
    MorePage.RECONCILIATION -> OmniRoute.MoreReconciliation
    MorePage.CATEGORIES -> OmniRoute.MoreCategories
    MorePage.TAGS -> OmniRoute.MoreTags
    MorePage.ABOUT -> OmniRoute.MoreAbout
}

internal fun OmniRoute.morePage(): MorePage? = when (this) {
    OmniRoute.More -> MorePage.HOME
    OmniRoute.MoreSettings -> MorePage.SETTINGS
    OmniRoute.MoreData -> MorePage.DATA
    OmniRoute.MoreAi -> MorePage.AI
    OmniRoute.MoreImport -> MorePage.IMPORT
    OmniRoute.MoreExport -> MorePage.EXPORT
    OmniRoute.MoreRules -> MorePage.RULES
    OmniRoute.MoreReminders -> MorePage.REMINDERS
    OmniRoute.MoreBudgets -> MorePage.BUDGETS
    OmniRoute.MoreLedgers -> MorePage.LEDGERS
    OmniRoute.MoreAccounts -> MorePage.ACCOUNTS
    OmniRoute.MoreAssets -> MorePage.ASSETS
    OmniRoute.MoreReconciliation -> MorePage.RECONCILIATION
    OmniRoute.MoreCategories -> MorePage.CATEGORIES
    OmniRoute.MoreTags -> MorePage.TAGS
    OmniRoute.MoreAbout -> MorePage.ABOUT
    else -> null
}
