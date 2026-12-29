package com.omniflow.core.domain

import com.omniflow.core.domain.model.Money
import com.omniflow.core.domain.model.TransactionType
import com.omniflow.core.domain.usecase.CreateImportPreviewUseCase
import com.omniflow.core.parser.ImportFormat
import com.omniflow.core.parser.RawTransaction
import kotlinx.datetime.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class CreateImportPreviewUseCaseTest {
    @Test
    fun requiresMissingTypeAndCategoryBeforeCommit() {
        val state = CreateImportPreviewUseCase().fromRaw(
            sessionId = "session-1",
            ledgerId = "ledger-1",
            format = ImportFormat.ALIPAY,
            transactions = listOf(
                RawTransaction(
                    format = ImportFormat.ALIPAY,
                    occurredAt = Instant.fromEpochMilliseconds(1),
                    amount = Money(100),
                    type = null,
                    isExcluded = false,
                    accountName = "余额",
                    note = null,
                    externalId = "order",
                    sourceCategory = null,
                ),
            ),
        )

        assertFalse(state.isReadyToCommit)
        assertEquals(1, state.pendingCount)
        assertEquals(1, state.missingAccountCount)
        assertEquals(0, state.readyCount)
        assertEquals(Money.Zero, state.expenseTotal)
        assertEquals(Money.Zero, state.incomeTotal)
    }

    @Test
    fun tracksReadyAndMissingAccountCountsSeparately() {
        val state = CreateImportPreviewUseCase().fromRaw(
            sessionId = "session-2",
            ledgerId = "ledger-1",
            format = ImportFormat.ALIPAY,
            transactions = listOf(
                RawTransaction(
                    format = ImportFormat.ALIPAY,
                    occurredAt = Instant.fromEpochMilliseconds(1),
                    amount = Money(500),
                    type = TransactionType.EXPENSE,
                    isExcluded = false,
                    accountName = "余额",
                    note = "午餐",
                    externalId = "o1",
                    sourceCategory = "餐饮",
                ),
                RawTransaction(
                    format = ImportFormat.ALIPAY,
                    occurredAt = Instant.fromEpochMilliseconds(2),
                    amount = Money(800),
                    type = TransactionType.EXPENSE,
                    isExcluded = false,
                    accountName = "余额",
                    note = "打车",
                    externalId = "o2",
                    sourceCategory = "交通",
                ),
            ),
        )
        val updated = state.copy(
            items = listOf(
                state.items[0].copy(categoryId = "cat-food", accountId = "acc-1"),
                state.items[1].copy(categoryId = "cat-taxi", accountId = null),
            ),
        )

        assertEquals(0, updated.pendingCount)
        assertEquals(1, updated.missingAccountCount)
        assertEquals(1, updated.readyCount)
        assertFalse(updated.isReadyToCommit)
    }
}
