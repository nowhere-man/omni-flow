package com.omniflow.core.data.repository

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.omniflow.core.db.OmniFlowDatabase
import com.omniflow.core.domain.model.AccountRole
import com.omniflow.core.domain.model.RoleId
import com.omniflow.core.domain.repository.AccountRoleRepository
import com.omniflow.core.domain.util.UuidGenerator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant

class SqlDelightAccountRoleRepository(
    private val database: OmniFlowDatabase,
    private val ids: UuidGenerator = UuidGenerator(),
    private val now: () -> Instant = { Clock.System.now() },
) : AccountRoleRepository {

    override suspend fun activeRoles(): List<AccountRole> {
        val rows = database.accountRoleQueries.activeRoles().executeAsList()
        return if (rows.isEmpty()) AccountRole.DefaultRoles else rows.map {
            AccountRole(id = it.id, name = it.name, sortOrder = it.sort_order.toInt())
        }
    }

    override fun observeActiveRoles(): Flow<List<AccountRole>> =
        database.accountRoleQueries.activeRoles()
            .asFlow()
            .mapToList(Dispatchers.Default)
            .map { rows ->
                if (rows.isEmpty()) AccountRole.DefaultRoles else rows.map {
                    AccountRole(id = it.id, name = it.name, sortOrder = it.sort_order.toInt())
                }
            }

    override suspend fun create(name: String): AccountRole {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "角色名称不能为空" }
        val existing = ensureSeededAndList()
        require(existing.none { it.name == trimmed }) { "角色「$trimmed」已存在" }
        val timestamp = now().toEpochMilliseconds()
        val sortOrder = (existing.maxOfOrNull { it.sortOrder } ?: -1) + 1
        val id = ids.next()
        database.accountRoleQueries.insertRole(
            id = id,
            name = trimmed,
            sort_order = sortOrder.toLong(),
            created_at = timestamp,
            updated_at = timestamp,
        )
        return AccountRole(id = id, name = trimmed, sortOrder = sortOrder)
    }

    override suspend fun rename(roleId: RoleId, newName: String) {
        val trimmed = newName.trim()
        require(trimmed.isNotEmpty()) { "角色名称不能为空" }
        val existing = ensureSeededAndList()
        require(existing.any { it.id == roleId }) { "角色不存在或已删除" }
        require(existing.none { it.id != roleId && it.name == trimmed }) { "角色「$trimmed」已存在" }
        val timestamp = now().toEpochMilliseconds()
        database.accountRoleQueries.updateRoleName(
            name = trimmed,
            updated_at = timestamp,
            id = roleId,
        )
    }

    override suspend fun delete(roleId: RoleId, fallbackRoleId: RoleId) {
        val existing = ensureSeededAndList()
        require(existing.size > 1) { "至少需要保留一个归属角色" }
        require(roleId != fallbackRoleId) { "目标转移角色不能与待删除角色相同" }
        require(existing.any { it.id == roleId }) { "角色不存在或已删除" }
        require(existing.any { it.id == fallbackRoleId }) { "目标转移角色不存在" }
        val timestamp = now().toEpochMilliseconds()
        database.transaction {
            database.accountRoleQueries.reassignAccountsRole(
                target_role_id = fallbackRoleId,
                updated_at = timestamp,
                from_role_id = roleId,
            )
            database.accountRoleQueries.reassignReconciliationEntriesRole(
                target_role_id = fallbackRoleId,
                from_role_id = roleId,
            )
            database.accountRoleQueries.archiveRole(
                deleted_at = timestamp,
                id = roleId,
            )
        }
    }

    private fun ensureSeededAndList(): List<AccountRole> {
        val rows = database.accountRoleQueries.activeRoles().executeAsList()
        if (rows.isNotEmpty()) {
            return rows.map { AccountRole(id = it.id, name = it.name, sortOrder = it.sort_order.toInt()) }
        }
        val timestamp = now().toEpochMilliseconds()
        database.transaction {
            AccountRole.DefaultRoles.forEach { role ->
                database.accountRoleQueries.insertRoleIgnore(
                    id = role.id,
                    name = role.name,
                    sort_order = role.sortOrder.toLong(),
                    created_at = timestamp,
                    updated_at = timestamp,
                )
            }
        }
        return database.accountRoleQueries.activeRoles().executeAsList().map {
            AccountRole(id = it.id, name = it.name, sortOrder = it.sort_order.toInt())
        }
    }
}
