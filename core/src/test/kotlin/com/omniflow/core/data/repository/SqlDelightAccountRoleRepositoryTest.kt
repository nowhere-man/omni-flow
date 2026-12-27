package com.omniflow.core.data.repository

import com.omniflow.core.data.local.createJvmDatabase
import com.omniflow.core.domain.model.Account
import com.omniflow.core.domain.model.AccountRole
import com.omniflow.core.domain.model.AccountType
import com.omniflow.core.domain.model.Money
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class SqlDelightAccountRoleRepositoryTest {

    @Test
    fun createRenameAndDeleteReassignsAccounts() = runBlocking {
        val db = createJvmDatabase()
        val roleRepo = SqlDelightAccountRoleRepository(db) { Instant.fromEpochMilliseconds(1_000) }
        val accountRepo = SqlDelightAccountRepository(db) { Instant.fromEpochMilliseconds(1_000) }

        val custom = roleRepo.create("父母")
        assertEquals("父母", custom.name)
        assertTrue(roleRepo.activeRoles().any { it.id == custom.id && it.name == "父母" })

        roleRepo.rename(custom.id, "长辈")
        assertTrue(roleRepo.activeRoles().any { it.id == custom.id && it.name == "长辈" })

        accountRepo.create(
            Account(
                id = "acc-parent",
                name = "长辈储蓄卡",
                type = AccountType.DEBIT_CARD,
                iconKey = "banknote",
                balance = Money(5_000_00),
                ownerRole = custom.id,
                includeInTotalAssets = true,
            ),
        )

        val incomes = mapOf(custom.id to Money(20), AccountRole.DEFAULT_FAMILY_ID to Money(30))
        db.reconciliationQueries.upsertMeta("2026-02", encodeRoleIncomes(incomes), "note", 1, 1)
        roleRepo.delete(custom.id, fallbackRoleId = AccountRole.DEFAULT_FAMILY_ID)
        val meta = db.reconciliationQueries.allMetas().executeAsOne()
        assertEquals("note", meta.notes)
        assertEquals(mapOf(AccountRole.DEFAULT_FAMILY_ID to Money(50)), decodeRoleIncomes(meta.role_incomes_json))
        assertTrue(roleRepo.activeRoles().none { it.id == custom.id })
        val reassigned = accountRepo.activeAccounts().first { it.id == "acc-parent" }
        assertEquals(AccountRole.DEFAULT_FAMILY_ID, reassigned.ownerRole)
    }

    @Test
    fun cannotDeleteLastRemainingRole(): Unit = runBlocking {
        val db = createJvmDatabase()
        val roleRepo = SqlDelightAccountRoleRepository(db) { Instant.fromEpochMilliseconds(1_000) }

        roleRepo.delete(AccountRole.DEFAULT_WIFE_ID, AccountRole.DEFAULT_HUSBAND_ID)
        roleRepo.delete(AccountRole.DEFAULT_FAMILY_ID, AccountRole.DEFAULT_HUSBAND_ID)
        assertEquals(1, roleRepo.activeRoles().size)

        assertFailsWith<IllegalArgumentException> {
            roleRepo.delete(AccountRole.DEFAULT_HUSBAND_ID, AccountRole.DEFAULT_HUSBAND_ID)
        }
        Unit
    }
}
