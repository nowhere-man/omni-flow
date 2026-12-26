package com.omniflow.android.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.automirrored.filled.Rule
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Wallet
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.viewmodel.compose.viewModel
import com.omniflow.android.ui.feature.account.AccountListScreen
import com.omniflow.android.ui.feature.account.AccountViewModel
import com.omniflow.android.ui.feature.account.AccountViewModelFactory
import com.omniflow.android.ui.feature.asset.AssetScreen
import com.omniflow.android.ui.feature.asset.AssetViewModel
import com.omniflow.android.ui.feature.asset.AssetViewModelFactory
import com.omniflow.android.ui.feature.category.CategoryScreen
import com.omniflow.android.ui.feature.ledger.LedgerListScreen
import com.omniflow.android.ui.feature.ledger.LedgerViewModel
import com.omniflow.android.ui.feature.ledger.LedgerViewModelFactory
import com.omniflow.android.ui.feature.more.AboutPage
import com.omniflow.android.ui.feature.more.AiSettingsPage
import com.omniflow.android.ui.feature.more.DataManagementPage
import com.omniflow.android.ui.feature.more.ExportPage
import com.omniflow.android.ui.feature.more.ImportPage
import com.omniflow.android.ui.feature.more.MoreHomeScreen
import com.omniflow.android.ui.feature.more.SettingsPage
import com.omniflow.android.ui.feature.reconciliation.ReconciliationScreen
import com.omniflow.android.ui.feature.reconciliation.ReconciliationViewModel
import com.omniflow.android.ui.feature.reconciliation.ReconciliationViewModelFactory
import com.omniflow.android.ui.feature.reminder.ReminderScreen
import com.omniflow.android.ui.feature.rule.RuleScreen
import com.omniflow.android.ui.feature.tag.TagScreen

enum class MorePage(val label: String, val icon: ImageVector) {
    HOME("更多", Icons.Default.Settings),
    SETTINGS("通用设置", Icons.Default.Settings),
    DATA("数据与同步", Icons.Default.CloudSync),
    LEDGERS("账本管理", Icons.Default.AccountBalance),
    ACCOUNTS("账户管理", Icons.Default.Wallet),
    ASSETS("家庭资产", Icons.Default.Savings),
    RECONCILIATION("对账中心", Icons.Default.Assessment),
    IMPORT("导入账单", Icons.Default.FileUpload),
    AI("智能分类", Icons.Default.AutoAwesome),
    RULES("规则管理", Icons.AutoMirrored.Filled.Rule),
    EXPORT("导出账单", Icons.Default.FileDownload),
    CATEGORIES("分类管理", Icons.Default.Category),
    TAGS("标签管理", Icons.AutoMirrored.Filled.Label),
    REMINDERS("提醒", Icons.Default.Notifications),
    BUDGETS("预算管理", Icons.Default.Savings),
    ABOUT("关于", Icons.Default.Info),
}

@Composable
internal fun MoreScreen(
    state: MoreUiState,
    viewModel: OmniFlowViewModel,
    page: MorePage,
    onPage: (MorePage) -> Unit,
    onBack: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onOpenLedger: (String) -> Unit,
    onOpenAccount: (String) -> Unit,
    onOpenCategory: (String) -> Unit,
    accountViewModel: AccountViewModel = viewModel(factory = AccountViewModelFactory(viewModel.sharedApp)),
    ledgerViewModel: LedgerViewModel = viewModel(factory = LedgerViewModelFactory(viewModel.sharedApp)),
    reconciliationViewModel: ReconciliationViewModel = viewModel(factory = ReconciliationViewModelFactory(viewModel.sharedApp)),
    assetViewModel: AssetViewModel = viewModel(factory = AssetViewModelFactory(viewModel.sharedApp)),
    modifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxSize()) {
        when (page) {
            MorePage.HOME -> MoreHomeScreen(
                state = state,
                onPage = onPage,
                onSaveName = { viewModel.setUserName(it) },
            )
            MorePage.ABOUT -> AboutPage(onBack = onBack)
            MorePage.SETTINGS -> SettingsPage(state, viewModel, onBack = onBack)
            MorePage.DATA -> DataManagementPage(state, viewModel, onBack = onBack)
            MorePage.AI -> AiSettingsPage(onBack = onBack)
            MorePage.BUDGETS -> BudgetPage(state, viewModel, onBack = onBack)
            MorePage.IMPORT -> ImportPage(
                state = state,
                viewModel = viewModel,
                onBack = onBack,
                onNavigateToAccounts = { onPage(MorePage.ACCOUNTS) },
            )
            MorePage.EXPORT -> ExportPage(state, viewModel, onBack = onBack)
            MorePage.LEDGERS -> LedgerListScreen(ledgerViewModel, onOpenLedger = onOpenLedger, onBack = onBack)
            MorePage.ACCOUNTS -> AccountListScreen(accountViewModel, onOpenAccount = onOpenAccount, onBack = onBack)
            MorePage.ASSETS -> AssetScreen(
                viewModel = assetViewModel,
                onBack = onBack,
                onPage = onPage,
                onOpenAccount = onOpenAccount,
            )
            MorePage.RECONCILIATION -> ReconciliationScreen(
                viewModel = reconciliationViewModel,
                onBack = onBack,
                onOpenAccounts = { onPage(MorePage.ACCOUNTS) },
            )
            MorePage.CATEGORIES -> CategoryScreen(state, viewModel, onBack = onBack, onOpenCategory = onOpenCategory)
            MorePage.TAGS -> TagScreen(state, viewModel, onBack = onBack)
            MorePage.REMINDERS -> ReminderScreen(
                state = state,
                viewModel = viewModel,
                onRequestNotificationPermission = onRequestNotificationPermission,
                onBack = onBack,
            )
            MorePage.RULES -> RuleScreen(state, viewModel, onBack = onBack)
        }
    }
}

@Composable
internal fun <T> ValueMenu(label: String, values: List<T>, valueLabel: (T) -> String, onSelected: (T) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) { Text(label) }
        DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            values.forEach { value ->
                DropdownMenuItem(text = { Text(valueLabel(value)) }, onClick = { expanded = false; onSelected(value) })
            }
        }
    }
}

@Composable
internal fun <T> NullableValueMenu(
    label: String,
    allLabel: String,
    values: List<T>,
    valueLabel: (T) -> String,
    onAll: () -> Unit,
    onSelected: (T) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) { Text(label) }
        DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(text = { Text(allLabel) }, onClick = { expanded = false; onAll() })
            values.forEach { value ->
                DropdownMenuItem(text = { Text(valueLabel(value)) }, onClick = { expanded = false; onSelected(value) })
            }
        }
    }
}
