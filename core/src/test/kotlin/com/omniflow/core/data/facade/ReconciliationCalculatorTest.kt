package com.omniflow.core.data.facade

import com.omniflow.core.domain.model.ReconciliationCalculator

import com.omniflow.core.data.local.createJvmDatabase
import com.omniflow.core.data.repository.SqlDelightAccountRepository
import com.omniflow.core.data.repository.SqlDelightReconciliationRepository
import com.omniflow.core.domain.model.Account
import com.omniflow.core.domain.model.AccountRole
import com.omniflow.core.domain.model.AccountType
import com.omniflow.core.domain.model.Money
import com.omniflow.core.domain.model.MonthlyReconciliationMeta
import com.omniflow.core.domain.model.ReconciliationEntry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ReconciliationCalculatorTest {

    private val now = { Instant.fromEpochMilliseconds(1_000) }

    @Test
    fun isRecordedSnapshot_strictCriteria_notesOnlyDoesNotCount() {
        val empty = ReconciliationCalculator.emptySnapshot("2026-12", now)
        assertFalse(ReconciliationCalculator.isRecordedSnapshot(empty))

        // Month with only notes, 0 income and no account entries
        val notesOnly = empty.copy(
            meta = MonthlyReconciliationMeta(
                period = "2026-12",
                roleIncomes = emptyMap(),
                notes = "12月备忘：准备过年开销",
                updatedAt = now(),
            ),
        )
        assertFalse(ReconciliationCalculator.isRecordedSnapshot(notesOnly))

        // With husband income > 0
        val husbandIncomeOnly = empty.copy(
            meta = MonthlyReconciliationMeta(
                period = "2026-12",
                roleIncomes = mapOf(AccountRole.DEFAULT_HUSBAND_ID to Money(10_000_00)),
                notes = "",
                updatedAt = now(),
            ),
        )
        assertTrue(ReconciliationCalculator.isRecordedSnapshot(husbandIncomeOnly))

        // With wife income > 0
        val wifeIncomeOnly = empty.copy(
            meta = MonthlyReconciliationMeta(
                period = "2026-12",
                roleIncomes = mapOf(AccountRole.DEFAULT_WIFE_ID to Money(8_000_00)),
                notes = "",
                updatedAt = now(),
            ),
        )
        assertTrue(ReconciliationCalculator.isRecordedSnapshot(wifeIncomeOnly))

        // With account entries
        val withEntry = empty.copy(
            accountItems = listOf(
                com.omniflow.core.domain.model.AccountSnapshotItem(
                    entry = ReconciliationEntry(
                        id = "e1",
                        period = "2026-12",
                        accountId = "acc-1",
                        ownerRole = AccountRole.DEFAULT_HUSBAND_ID,
                        date = now(),
                        deposit = Money(50_000_00),
                        debt = Money.Zero,
                        investment = Money.Zero,
                        profitLoss = Money.Zero,
                        creditLimit = Money.Zero,
                        availableLimit = null,
                        createdAt = now(),
                    ),
                    isCarriedForward = false,
                    previousNetValue = null,
                    deltaFromPrevious = null,
                ),
            ),
            isRecorded = true,
        )
        assertTrue(ReconciliationCalculator.isRecordedSnapshot(withEntry))
    }

    @Test
    fun partialMonthReconciliation_carriesForwardUnchangedAccountsAndComputesDelta() {
        val entries = listOf(
            // Month 1: 2 accounts (deposit 100k + investment 50k = 150k)
            ReconciliationEntry(
                id = "m1-a1",
                accountId = "acc-deposit",
                period = "2026-01",
                date = Instant.fromEpochMilliseconds(1_000),
                creditLimit = Money.Zero,
                availableLimit = null,
                debt = Money.Zero,
                deposit = Money(100_000_00),
                investment = Money.Zero,
                profitLoss = Money.Zero,
                ownerRole = AccountRole.DEFAULT_HUSBAND_ID,
                createdAt = Instant.fromEpochMilliseconds(1_000),
            ),
            ReconciliationEntry(
                id = "m1-a2",
                accountId = "acc-invest",
                period = "2026-01",
                date = Instant.fromEpochMilliseconds(1_000),
                creditLimit = Money.Zero,
                availableLimit = null,
                debt = Money.Zero,
                deposit = Money.Zero,
                investment = Money(50_000_00),
                profitLoss = Money(2_000_00),
                ownerRole = AccountRole.DEFAULT_WIFE_ID,
                createdAt = Instant.fromEpochMilliseconds(1_000),
            ),
            // Month 2: Only acc-deposit updated to 112k; acc-invest not updated -> should carry forward 50k
            ReconciliationEntry(
                id = "m2-a1",
                accountId = "acc-deposit",
                period = "2026-02",
                date = Instant.fromEpochMilliseconds(2_000),
                creditLimit = Money.Zero,
                availableLimit = null,
                debt = Money.Zero,
                deposit = Money(112_000_00),
                investment = Money.Zero,
                profitLoss = Money.Zero,
                ownerRole = AccountRole.DEFAULT_HUSBAND_ID,
                createdAt = Instant.fromEpochMilliseconds(2_000),
            ),
        )
        val metas = mapOf(
            "2026-02" to MonthlyReconciliationMeta(
                period = "2026-02",
                roleIncomes = mapOf(
                    AccountRole.DEFAULT_HUSBAND_ID to Money(20_000_00),
                    AccountRole.DEFAULT_WIFE_ID to Money(10_000_00),
                ),
                notes = "",
                updatedAt = now(),
            ),
        )

        val allSnapshots = ReconciliationCalculator.computeChronologicalSnapshots(entries, metas, null, now)
        val feb = allSnapshots.getValue("2026-02")

        // Carry-forward prevents cliff: 112k + 50k = 162k, netSavings = +12k, derivedExpense = 30k - 12k = 18k
        assertEquals(Money(112_000_00), feb.depositAssets)
        assertEquals(Money(50_000_00), feb.investmentValue)
        assertEquals(Money(162_000_00), feb.netAssets)
        assertEquals(Money(150_000_00), feb.previousNetAssets)
        assertEquals(Money(12_000_00), feb.netSavings)
        assertEquals(Money(18_000_00), feb.derivedExpense)
        assertEquals(1, feb.confirmedAccountCount)
        assertEquals(1, feb.carriedForwardAccountCount)

        val depositItem = feb.accountItems.first { it.accountId == "acc-deposit" }
        assertFalse(depositItem.isCarriedForward)
        assertEquals(Money(12_000_00), depositItem.deltaFromPrevious)

        val investItem = feb.accountItems.first { it.accountId == "acc-invest" }
        assertTrue(investItem.isCarriedForward)
        assertEquals(Money.Zero, investItem.deltaFromPrevious)

        // Role-scoped effectiveIncome: WIFE sees 10k, not combined 30k
        val wifeSnapshots = ReconciliationCalculator.computeChronologicalSnapshots(entries, metas, AccountRole.DEFAULT_WIFE_ID, now)
        val wifeFeb = wifeSnapshots.getValue("2026-02")
        assertEquals(Money(10_000_00), wifeFeb.effectiveIncome)
        assertEquals(Money(50_000_00), wifeFeb.investmentValue)
        assertEquals(Money.Zero, wifeFeb.depositAssets)
    }

    @Test
    fun backfillHistoryPeriod_doesNotOverwriteLiveAccountAndSnapshotAllWorks() = runBlocking {
        val database = createJvmDatabase()
        val accountRepo = SqlDelightAccountRepository(database = database, now = now)
        val reconciliationRepo = SqlDelightReconciliationRepository(database, now)
        val facade = SqlDelightReconciliationFacade(reconciliationRepo, accountRepo, database, SqlDelightManagementFacade(database), now = now)

        val acc = Account(
            id = "acc-live",
            name = "主力储蓄卡",
            type = AccountType.DEBIT_CARD,
            iconKey = "card",
            cardNumber = null,
            note = null,
            balance = Money(80_000_00),
            creditLimit = Money.Zero,
            availableLimit = null,
            profitLoss = Money.Zero,
            ownerRole = AccountRole.DEFAULT_HUSBAND_ID,
            includeInTotalAssets = true,
        )
        accountRepo.create(acc)

        // Backfill past month without touching live balance
        facade.recordAccountUpdate(
            accountId = acc.id,
            period = "2026-01",
            balance = Money(60_000_00),
            availableLimit = null,
            profitLoss = Money.Zero,
            syncToLiveAccount = false,
        ).getOrThrow()

        assertEquals(Money(80_000_00), accountRepo.activeAccounts().first().balance)

        // Record current month audit into 2026-02
        facade.recordAccountUpdate(
            accountId = acc.id,
            period = "2026-02",
            balance = Money(80_000_00),
            availableLimit = null,
            profitLoss = Money.Zero,
            syncToLiveAccount = true,
        ).getOrThrow()

        val feb = facade.observeHistory(null).first().getOrThrow().period("2026-02")
        assertEquals(Money(80_000_00), feb.netAssets)
        assertEquals(Money(20_000_00), feb.netSavings)
    }

    @Test
    fun yearEndNetAssets_whenDecemberHasOnlyNotes_takesPreviousMonthRealSnapshot() = runBlocking {
        val database = createJvmDatabase()
        val accountRepo = SqlDelightAccountRepository(database = database, now = now)
        val reconciliationRepo = SqlDelightReconciliationRepository(database, now)
        val facade = SqlDelightReconciliationFacade(reconciliationRepo, accountRepo, database, SqlDelightManagementFacade(database))

        val acc = Account(
            id = "acc-test-1",
            name = "招行储蓄卡",
            type = AccountType.DEBIT_CARD,
            iconKey = "card",
            cardNumber = null,
            note = null,
            balance = Money(100_000_00),
            creditLimit = Money.Zero,
            availableLimit = null,
            profitLoss = Money.Zero,
            ownerRole = AccountRole.DEFAULT_HUSBAND_ID,
            includeInTotalAssets = true,
        )
        accountRepo.create(acc)

        // 2026-11: Real reconciliation snapshot with 100,000.00 net assets
        reconciliationRepo.recordEntry(
            ReconciliationEntry(
                id = "entry-nov",
                period = "2026-11",
                accountId = acc.id,
                ownerRole = acc.ownerRole,
                date = now(),
                deposit = Money(100_000_00),
                debt = Money.Zero,
                investment = Money.Zero,
                profitLoss = Money.Zero,
                creditLimit = Money.Zero,
                availableLimit = null,
                createdAt = now(),
            ),
        )

        // 2026-12: Only meta added, no account entries and no income
        facade.updateMonthlyMeta("2026-12", emptyMap(), "")

        val report = facade.observeHistory(null).first().getOrThrow().annualReport(2026)

        // 11月有真实对账，其净资产为 100,000.00
        assertEquals(Money(100_000_00), report.monthlySnapshots[10].netAssets)

        // 12月无条目无收入，其月度快照净资产为 0
        assertEquals(Money.Zero, report.monthlySnapshots[11].netAssets)

        // 年末净资产不应取到 12 月的 0，而必须取到 11 月真实快照的 100,000.00
        assertEquals(Money(100_000_00), report.yearEndNetAssets)
    }
}
