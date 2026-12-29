package com.omniflow.core.data

import com.omniflow.core.data.facade.SqlDelightManagementFacade
import com.omniflow.core.data.facade.SqlDelightReconciliationFacade
import com.omniflow.core.data.local.createJvmDatabase
import com.omniflow.core.data.repository.SqlDelightAccountRepository
import com.omniflow.core.data.repository.SqlDelightReconciliationRepository
import com.omniflow.core.domain.model.AccountRole
import com.omniflow.core.domain.model.AccountType
import com.omniflow.core.domain.model.Money
import com.omniflow.core.domain.model.MonthlyReconciliationMeta
import com.omniflow.core.domain.model.ReconciliationEntry
import com.omniflow.core.domain.model.RoleId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class SqlDelightReconciliationFacadeTest {

    private fun setupTestEnvironment(): Triple<SqlDelightReconciliationFacade, SqlDelightReconciliationRepository, SqlDelightAccountRepository> {
        val database = createJvmDatabase()
        val accountRepo = SqlDelightAccountRepository(database) { Instant.fromEpochMilliseconds(1_000) }
        val reconciliationRepo = SqlDelightReconciliationRepository(database) { Instant.fromEpochMilliseconds(1_000) }
        val facade = SqlDelightReconciliationFacade(reconciliationRepo, accountRepo, database, SqlDelightManagementFacade(database))
        return Triple(facade, reconciliationRepo, accountRepo)
    }

    private suspend fun createTestAccount(
        repo: SqlDelightAccountRepository,
        name: String,
        type: AccountType,
        balance: Money = Money.Zero,
        creditLimit: Money = Money.Zero,
        availableLimit: Money? = null,
        ownerRole: RoleId = AccountRole.DEFAULT_HUSBAND_ID,
        id: String = "acc-" + name.hashCode(),
    ): com.omniflow.core.domain.model.Account {
        val acc = com.omniflow.core.domain.model.Account(
            id = id,
            name = name,
            type = type,
            iconKey = "card",
            note = null,
            balance = balance,
            creditLimit = creditLimit,
            availableLimit = availableLimit,
            profitLoss = Money.Zero,
            ownerRole = ownerRole,
            includeInTotalAssets = true,
        )
        repo.create(acc)
        return acc
    }

    @Test
    fun testAnnualReportComputationPreciseNumerics() = runBlocking {
        val (facade, reconciliationRepo, accountRepo) = setupTestEnvironment()

        val hCard = createTestAccount(
            repo = accountRepo,
            name = "丈夫卡",
            type = AccountType.BANK,
            creditLimit = Money(100_000_00),
            availableLimit = Money(80_000_00),
            ownerRole = AccountRole.DEFAULT_HUSBAND_ID,
        )

        for (month in 1..12) {
            val period = "2025-%02d".format(month)
            reconciliationRepo.upsertMeta(
                MonthlyReconciliationMeta(
                    period = period,
                    roleIncomes = mapOf(
                        AccountRole.DEFAULT_HUSBAND_ID to Money(20_000_00),
                        AccountRole.DEFAULT_WIFE_ID to Money(15_000_00),
                    ),
                    notes = "测试备忘",
                    updatedAt = Instant.fromEpochMilliseconds(1_000),
                ),
            )
            reconciliationRepo.recordEntry(
                ReconciliationEntry(
                    id = "entry-$month",
                    accountId = hCard.id,
                    period = period,
                    date = Instant.fromEpochMilliseconds(month * 1000L),
                    creditLimit = Money(100_000_00),
                    availableLimit = Money(80_000_00),
                    debt = Money(20_000_00),
                    deposit = Money(50_000_00),
                    investment = Money.Zero,
                    profitLoss = Money.Zero,
                    ownerRole = AccountRole.DEFAULT_HUSBAND_ID,
                    createdAt = Instant.fromEpochMilliseconds(month * 1000L),
                ),
            )
        }

        val reportResult = facade.observeHistory(null).first()
        assertTrue(reportResult.isSuccess)

        val report = reportResult.getOrThrow().annualReport(2025)
        assertEquals(2025, report.year)
        assertEquals(12, report.monthlySnapshots.size)

        // Exact numerical assertions: (20k + 15k) * 12 = 420,000.00
        assertEquals(Money(420_000_00), report.totalAnnualIncome)
        assertEquals(Money(240_000_00), report.roleAnnualIncomes[AccountRole.DEFAULT_HUSBAND_ID])
        assertEquals(Money(180_000_00), report.roleAnnualIncomes[AccountRole.DEFAULT_WIFE_ID])
        // Total credit limit = 100,000.00
        assertEquals(Money(100_000_00), report.totalCreditLimit)
        // Year end net assets = 50,000 - 20,000 = 30,000.00
        assertEquals(Money(30_000_00), report.yearEndNetAssets)

        // Role filtering: Husband annual income = 20k * 12 = 240k
        val husbandReport = facade.observeHistory(AccountRole.DEFAULT_HUSBAND_ID).first().getOrThrow().annualReport(2025)
        assertEquals(Money(240_000_00), husbandReport.totalAnnualIncome)

        // Wife annual income = 15k * 12 = 180k
        val wifeReport = facade.observeHistory(AccountRole.DEFAULT_WIFE_ID).first().getOrThrow().annualReport(2025)
        assertEquals(Money(180_000_00), wifeReport.totalAnnualIncome)
    }

    @Test
    fun testReconciliationDeduplicationSameAccountSameMonth() = runBlocking {
        // A1: Deduplication test: multiple updates for the same account in the same month
        val (facade, reconciliationRepo, accountRepo) = setupTestEnvironment()

        val acc = createTestAccount(
            repo = accountRepo,
            name = "储蓄账户",
            type = AccountType.BANK,
            balance = Money(10_000_00),
            ownerRole = AccountRole.DEFAULT_HUSBAND_ID,
        )

        // Record update 1: deposit = 10k at t=1000
        reconciliationRepo.recordEntry(
            ReconciliationEntry(
                id = "up-1",
                accountId = acc.id,
                period = "2026-03",
                date = Instant.fromEpochMilliseconds(1_000),
                creditLimit = Money.Zero,
                availableLimit = null,
                debt = Money.Zero,
                deposit = Money(10_000_00),
                investment = Money.Zero,
                profitLoss = Money.Zero,
                ownerRole = AccountRole.DEFAULT_HUSBAND_ID,
                createdAt = Instant.fromEpochMilliseconds(1_000),
            ),
        )

        // Record update 2: deposit = 20k at t=2000
        reconciliationRepo.recordEntry(
            ReconciliationEntry(
                id = "up-2",
                accountId = acc.id,
                period = "2026-03",
                date = Instant.fromEpochMilliseconds(2_000),
                creditLimit = Money.Zero,
                availableLimit = null,
                debt = Money.Zero,
                deposit = Money(20_000_00),
                investment = Money.Zero,
                profitLoss = Money.Zero,
                ownerRole = AccountRole.DEFAULT_HUSBAND_ID,
                createdAt = Instant.fromEpochMilliseconds(2_000),
            ),
        )

        // Record update 3: deposit = 30k at t=3000 (the latest)
        reconciliationRepo.recordEntry(
            ReconciliationEntry(
                id = "up-3",
                accountId = acc.id,
                period = "2026-03",
                date = Instant.fromEpochMilliseconds(3_000),
                creditLimit = Money.Zero,
                availableLimit = null,
                debt = Money.Zero,
                deposit = Money(30_000_00),
                investment = Money.Zero,
                profitLoss = Money.Zero,
                ownerRole = AccountRole.DEFAULT_HUSBAND_ID,
                createdAt = Instant.fromEpochMilliseconds(3_000),
            ),
        )

        // Overwrite semantics: only the latest entry for the same account & period is stored
        assertEquals(1, reconciliationRepo.entriesForPeriod("2026-03").size)

        // In period snapshot: should ONLY count the latest entry (30,000.00), NOT 10k + 20k + 30k = 60k
        val snapshot = facade.observeHistory(null).first().getOrThrow().period("2026-03")
        assertNotNull(snapshot)
        assertEquals(Money(30_000_00), snapshot.totalAssets)
        assertEquals(Money(30_000_00), snapshot.netAssets)
        assertEquals(1, snapshot.accountEntries.size)
        assertEquals("up-3", snapshot.accountEntries[0].id)

        // In annual report: should also only count the latest 30,000.00
        val annual = facade.observeHistory(null).first().getOrThrow().annualReport(2026)
        val marchSnapshot = annual.monthlySnapshots[2] // March is index 2
        assertEquals(Money(30_000_00), marchSnapshot.totalAssets)
        assertEquals(Money(30_000_00), marchSnapshot.netAssets)
    }

    @Test
    fun testObservePeriodSnapshotDerivedMetrics() = runBlocking {
        // A2: Real derived savings, derived expense, and savings rate percent
        val (facade, reconciliationRepo, accountRepo) = setupTestEnvironment()

        val acc = createTestAccount(
            repo = accountRepo,
            name = "储蓄卡",
            type = AccountType.BANK,
            balance = Money(50_000_00),
            ownerRole = AccountRole.DEFAULT_HUSBAND_ID,
        )

        // Period 1: 2026-01 -> Net Assets = 100,000.00; Income = 20,000.00
        reconciliationRepo.upsertMeta(
            MonthlyReconciliationMeta(
                period = "2026-01",
                roleIncomes = mapOf(AccountRole.DEFAULT_HUSBAND_ID to Money(20_000_00)),
                notes = "",
                updatedAt = Instant.fromEpochMilliseconds(1_000),
            ),
        )
        reconciliationRepo.recordEntry(
            ReconciliationEntry(
                id = "e-jan",
                accountId = acc.id,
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
        )

        // Period 2: 2026-02 -> Net Assets = 112,000.00; Income = 20,000.00
        // netSavings = 112,000 - 100,000 = 12,000.00
        // derivedExpense = 20,000 - 12,000 = 8,000.00
        // savingsRatePercent = (12,000 / 20,000) * 100 = 60.0%
        reconciliationRepo.upsertMeta(
            MonthlyReconciliationMeta(
                period = "2026-02",
                roleIncomes = mapOf(AccountRole.DEFAULT_HUSBAND_ID to Money(20_000_00)),
                notes = "",
                updatedAt = Instant.fromEpochMilliseconds(2_000),
            ),
        )
        reconciliationRepo.recordEntry(
            ReconciliationEntry(
                id = "e-feb",
                accountId = acc.id,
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

        val febSnapshot = facade.observeHistory(null).first().getOrThrow().period("2026-02")
        assertNotNull(febSnapshot)
        assertEquals(Money(112_000_00), febSnapshot.netAssets)
        assertEquals(Money(12_000_00), febSnapshot.netSavings)
        assertEquals(Money(8_000_00), febSnapshot.derivedExpense)
        assertEquals(60.0, febSnapshot.savingsRatePercent, 0.001)
    }

    @Test
    fun testFamilyRoleExplicitHandling() = runBlocking {
        // A4: AccountRole.FAMILY is handled explicitly and not mixed into HUSBAND
        val (facade, reconciliationRepo, accountRepo) = setupTestEnvironment()

        val hAcc = createTestAccount(
            repo = accountRepo,
            name = "丈夫个人账户",
            type = AccountType.BANK,
            ownerRole = AccountRole.DEFAULT_HUSBAND_ID,
        )
        val wAcc = createTestAccount(
            repo = accountRepo,
            name = "妻子个人账户",
            type = AccountType.BANK,
            ownerRole = AccountRole.DEFAULT_WIFE_ID,
        )
        val fAcc = createTestAccount(
            repo = accountRepo,
            name = "家庭公用账户",
            type = AccountType.BANK,
            ownerRole = AccountRole.DEFAULT_FAMILY_ID,
        )

        reconciliationRepo.recordEntry(
            ReconciliationEntry(
                id = "h-entry",
                accountId = hAcc.id,
                period = "2026-06",
                date = Instant.fromEpochMilliseconds(1_000),
                creditLimit = Money.Zero,
                availableLimit = null,
                debt = Money(5_000_00),
                deposit = Money(50_000_00),
                investment = Money.Zero,
                profitLoss = Money.Zero,
                ownerRole = AccountRole.DEFAULT_HUSBAND_ID,
                createdAt = Instant.fromEpochMilliseconds(1_000),
            ),
        )
        reconciliationRepo.recordEntry(
            ReconciliationEntry(
                id = "w-entry",
                accountId = wAcc.id,
                period = "2026-06",
                date = Instant.fromEpochMilliseconds(1_000),
                creditLimit = Money.Zero,
                availableLimit = null,
                debt = Money(2_000_00),
                deposit = Money(80_000_00),
                investment = Money.Zero,
                profitLoss = Money.Zero,
                ownerRole = AccountRole.DEFAULT_WIFE_ID,
                createdAt = Instant.fromEpochMilliseconds(1_000),
            ),
        )
        reconciliationRepo.recordEntry(
            ReconciliationEntry(
                id = "f-entry",
                accountId = fAcc.id,
                period = "2026-06",
                date = Instant.fromEpochMilliseconds(1_000),
                creditLimit = Money.Zero,
                availableLimit = null,
                debt = Money.Zero,
                deposit = Money(200_000_00),
                investment = Money.Zero,
                profitLoss = Money.Zero,
                ownerRole = AccountRole.DEFAULT_FAMILY_ID,
                createdAt = Instant.fromEpochMilliseconds(1_000),
            ),
        )

        val fullSnapshot = facade.observeHistory(null).first().getOrThrow().period("2026-06")
        assertNotNull(fullSnapshot)
        // Husband: assets = 50k, liab = 5k, net = 45k
        val hSum = fullSnapshot.summaryFor(AccountRole.DEFAULT_HUSBAND_ID)!!
        assertEquals(Money(50_000_00), hSum.totalAssets)
        assertEquals(Money(5_000_00), hSum.totalLiabilities)
        assertEquals(Money(45_000_00), hSum.netAssets)

        // Wife: assets = 80k, liab = 2k, net = 78k
        val wSum = fullSnapshot.summaryFor(AccountRole.DEFAULT_WIFE_ID)!!
        assertEquals(Money(80_000_00), wSum.totalAssets)
        assertEquals(Money(2_000_00), wSum.totalLiabilities)
        assertEquals(Money(78_000_00), wSum.netAssets)

        // Family: assets = 200k, liab = 0, net = 200k
        val fSum = fullSnapshot.summaryFor(AccountRole.DEFAULT_FAMILY_ID)!!
        assertEquals(Money(200_000_00), fSum.totalAssets)
        assertEquals(Money.Zero, fSum.totalLiabilities)
        assertEquals(Money(200_000_00), fSum.netAssets)

        // Combined: assets = 330k, liab = 7k, net = 323k
        assertEquals(Money(330_000_00), fullSnapshot.totalAssets)
        assertEquals(Money(7_000_00), fullSnapshot.totalLiabilities)
        assertEquals(Money(323_000_00), fullSnapshot.netAssets)

        // Filtered Husband view: only 50k / 5k, FAMILY is NOT mixed into HUSBAND
        val husbandSnapshot = facade.observeHistory(AccountRole.DEFAULT_HUSBAND_ID).first().getOrThrow().period("2026-06")
        assertNotNull(husbandSnapshot)
        assertEquals(Money(50_000_00), husbandSnapshot.totalAssets)
        assertEquals(Money(5_000_00), husbandSnapshot.totalLiabilities)
        assertEquals(Money(45_000_00), husbandSnapshot.netAssets)
        assertEquals(1, husbandSnapshot.accountEntries.size)
    }

    @Test
    fun testNegativeNetAssetsYearEndSelection() = runBlocking {
        // A5: When all recorded months have negative net assets, latestRecordedSnapshot is still valid
        val (facade, reconciliationRepo, accountRepo) = setupTestEnvironment()

        val acc = createTestAccount(
            repo = accountRepo,
            name = "负债账户",
            type = AccountType.BANK,
            creditLimit = Money(100_000_00),
            availableLimit = Money(10_000_00),
            ownerRole = AccountRole.DEFAULT_HUSBAND_ID,
        )

        // Record Jan: assets = 10k, debt = 90k => netAssets = -80k
        reconciliationRepo.recordEntry(
            ReconciliationEntry(
                id = "jan-neg",
                accountId = acc.id,
                period = "2026-01",
                date = Instant.fromEpochMilliseconds(1_000),
                creditLimit = Money(100_000_00),
                availableLimit = Money(10_000_00),
                debt = Money(90_000_00),
                deposit = Money(10_000_00),
                investment = Money.Zero,
                profitLoss = Money.Zero,
                ownerRole = AccountRole.DEFAULT_HUSBAND_ID,
                createdAt = Instant.fromEpochMilliseconds(1_000),
            ),
        )

        // Record Feb: assets = 10k, debt = 60k => netAssets = -50k
        reconciliationRepo.recordEntry(
            ReconciliationEntry(
                id = "feb-neg",
                accountId = acc.id,
                period = "2026-02",
                date = Instant.fromEpochMilliseconds(2_000),
                creditLimit = Money(100_000_00),
                availableLimit = Money(40_000_00),
                debt = Money(60_000_00),
                deposit = Money(10_000_00),
                investment = Money.Zero,
                profitLoss = Money.Zero,
                ownerRole = AccountRole.DEFAULT_HUSBAND_ID,
                createdAt = Instant.fromEpochMilliseconds(2_000),
            ),
        )

        val report = facade.observeHistory(null).first().getOrThrow().annualReport(2026)
        // Year end net assets should be from February (-50,000.00), NOT fallback to 0
        assertEquals(Money(-50_000_00), report.yearEndNetAssets)
    }

    @Test
    fun testObserveAllPeriods() = runBlocking {
        val (facade, reconciliationRepo, accountRepo) = setupTestEnvironment()
        val acc = accountRepo.activeAccounts().firstOrNull() ?: createTestAccount(
            repo = accountRepo,
            name = "测试卡",
            type = AccountType.BANK,
        )

        reconciliationRepo.recordEntry(
            ReconciliationEntry(
                id = "p1",
                accountId = acc.id,
                period = "2025-10",
                date = Instant.fromEpochMilliseconds(1_000),
                creditLimit = Money.Zero,
                availableLimit = null,
                debt = Money.Zero,
                deposit = Money.Zero,
                investment = Money.Zero,
                profitLoss = Money.Zero,
                ownerRole = AccountRole.DEFAULT_HUSBAND_ID,
                createdAt = Instant.fromEpochMilliseconds(1_000),
            ),
        )
        reconciliationRepo.recordEntry(
            ReconciliationEntry(
                id = "p2",
                accountId = acc.id,
                period = "2025-12",
                date = Instant.fromEpochMilliseconds(2_000),
                creditLimit = Money.Zero,
                availableLimit = null,
                debt = Money.Zero,
                deposit = Money.Zero,
                investment = Money.Zero,
                profitLoss = Money.Zero,
                ownerRole = AccountRole.DEFAULT_HUSBAND_ID,
                createdAt = Instant.fromEpochMilliseconds(2_000),
            ),
        )

        val periods = facade.observeHistory(null).first().getOrThrow().recordedPeriods
        assertEquals(listOf("2025-12", "2025-10"), periods)
    }

    @Test
    fun testQuickUpdateFinanceRecordsAuditEntry() = runBlocking {
        val (facade, reconciliationRepo, accountRepo) = setupTestEnvironment()

        val acc = createTestAccount(
            repo = accountRepo,
            name = "活期测试",
            type = AccountType.BANK,
            balance = Money(1_000_00),
        )

        val result = facade.recordAccountUpdate(
            accountId = acc.id,
            period = "2026-11",
            balance = Money(500000),
            availableLimit = null,
            profitLoss = Money.Zero,
        )
        assertTrue(result.isSuccess)

        val entries = reconciliationRepo.entriesForPeriod("2026-11")
        assertEquals(1, entries.size)
        assertEquals(acc.id, entries[0].accountId)
        assertEquals(Money(500000), entries[0].deposit)
        assertEquals(Money.Zero, entries[0].debt)
    }

    @Test
    fun historicalSnapshotKeepsItsOwnCreditTerms() = runBlocking {
        for (hadCredit in listOf(true, false)) {
            val (facade, repo, accounts) = setupTestEnvironment()
            val original = createTestAccount(accounts, "测试", AccountType.BANK,
                if (hadCredit) Money.Zero else Money(-5000),
                if (hadCredit) Money(10000) else Money.Zero,
                if (hadCredit) Money(5000) else null)
            val period = "2025-11"
            facade.recordAccountUpdate(original.id, period, original.balance, original.availableLimit, Money.Zero, false).getOrThrow()
            val live = original.copy(balance = Money(1234), creditLimit = if (hadCredit) Money.Zero else Money(10000),
                availableLimit = if (hadCredit) null else Money(10000))
            accounts.update(live)
            val entry = repo.entriesForPeriod(period).single()
            val form = entry.restoreAccount(live).balance
            assertEquals(original.balance, form)
            facade.recordAccountUpdate(original.id, period, form, entry.availableLimit, Money.Zero, true).getOrThrow()
            val saved = repo.entriesForPeriod(period).single()
            assertEquals(entry.creditLimit, saved.creditLimit)
            assertEquals(entry.availableLimit, saved.availableLimit)
            assertEquals(entry.netValue, saved.netValue)
            assertEquals(live.balance, accounts.account(live.id)!!.balance)
            facade.recordAccountUpdate(original.id, "2025-12", form, entry.availableLimit, Money.Zero,
                syncToLiveAccount = false, expectedOwner = original.ownerRole).getOrThrow()
            assertEquals(entry.netValue, repo.entriesForPeriod("2025-12").single().netValue)
        }
    }

    @Test
    fun historicalAuditUsesSnapshotOwnerAndCreditEvenAfterAccountTransfer() = runBlocking {
        val (facade, repo, accounts) = setupTestEnvironment()
        val old = createTestAccount(accounts, "示例", AccountType.BANK, Money(5000))
        val period = "2025-11"
        facade.recordAccountUpdate(old.id, period, old.balance, null, Money.Zero, false).getOrThrow()
        val live = old.copy(ownerRole = "WIFE", balance = Money.Zero, creditLimit = Money(28000), availableLimit = Money(28000))
        accounts.update(live)
        val previous = facade.observeHistory(old.ownerRole).first().getOrThrow()
        val next = facade.observeHistory(live.ownerRole).first().getOrThrow()
        val all = accounts.activeAccounts()
        for (month in listOf(period, "2025-12")) {
            assertTrue(next.auditAccounts(month, all, current = false).isEmpty())
            assertTrue(next.auditAccounts(month, all, current = true).single().isCreditOnly)
            val draft = previous.auditAccounts(month, all, current = false).single()
            assertEquals(old.balance, draft.balance)
            assertEquals(old.ownerRole, draft.ownerRole)
            assertTrue(!draft.hasCredit)
            assertTrue(facade.recordAccountUpdate(old.id, month, Money(28000), null, Money.Zero,
                syncToLiveAccount = false, expectedOwner = live.ownerRole).isFailure)
        }
        assertEquals(old.balance, repo.entriesForPeriod(period).single().netValue)
        assertTrue(repo.entriesForPeriod("2025-12").isEmpty())
    }

    @Test
    fun restoredBalancePreservesNegativeNonCreditBalance() {
        val entry = ReconciliationEntry(
            id = "neg-1",
            accountId = "acc-neg",
            period = "2026-12",
            date = Instant.fromEpochMilliseconds(1_000),
            creditLimit = Money.Zero,
            availableLimit = null,
            debt = Money(5_000),
            deposit = Money.Zero,
            investment = Money.Zero,
            profitLoss = Money.Zero,
            ownerRole = AccountRole.DEFAULT_HUSBAND_ID,
            createdAt = Instant.fromEpochMilliseconds(1_000),
        )
        assertEquals(Money(-5_000), entry.restoredBalance)
        assertEquals(Money.Zero, entry.copy(creditLimit = Money(10_000)).restoredBalance)
    }
}
