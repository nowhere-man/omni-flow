package com.omniflow.core.domain.usecase

import com.omniflow.core.domain.model.Account
import com.omniflow.core.domain.model.AccountId
import com.omniflow.core.domain.model.Money
import com.omniflow.core.domain.repository.AccountRepository

class CreateAccountUseCase(
    private val accounts: AccountRepository,
) {
    suspend operator fun invoke(account: Account): Result<Unit> = runCatching {
        accounts.create(account)
    }
}

class UpdateAccountUseCase(
    private val accounts: AccountRepository,
) {
    suspend operator fun invoke(account: Account): Result<Unit> = runCatching {
        accounts.update(account)
    }
}

class CalibrateAccountUseCase(
    private val accounts: AccountRepository,
) {
    suspend operator fun invoke(accountId: AccountId, balance: Money): Result<Unit> = runCatching {
        accounts.calibrate(accountId, balance)
    }
}

class CalibrateAccountFinanceUseCase(
    private val accounts: AccountRepository,
) {
    suspend operator fun invoke(
        accountId: AccountId,
        balance: Money,
        availableLimit: Money?,
        profitLoss: Money,
    ): Result<Unit> = runCatching {
        accounts.quickUpdateFinance(accountId, balance, availableLimit, profitLoss)
    }
}

class ReorderAccountsUseCase(
    private val accounts: AccountRepository,
) {
    suspend operator fun invoke(orderedIds: List<AccountId>): Result<Unit> = runCatching {
        accounts.reorder(orderedIds)
    }
}

class DeleteAccountUseCase(
    private val accounts: AccountRepository,
) {
    suspend operator fun invoke(accountId: AccountId): Result<Unit> = runCatching {
        accounts.delete(accountId)
    }
}
