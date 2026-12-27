package com.omniflow.core.data.repository

import com.omniflow.core.db.OmniFlowDatabase
import com.omniflow.core.domain.model.Tag
import com.omniflow.core.domain.model.TagId
import com.omniflow.core.domain.repository.TagRepository
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant

class SqlDelightTagRepository(
    private val database: OmniFlowDatabase,
    private val now: () -> Instant = { Clock.System.now() },
) : TagRepository {
    override suspend fun create(tag: Tag) {
        validateTag(tag)
        val timestamp = now().toEpochMilliseconds()
        database.tagQueries.insertTag(tag.id, tag.ledgerId, tag.name.trim(), timestamp, timestamp)
    }

    override suspend fun update(tag: Tag) {
        validateTag(tag)
        val changed = database.tagQueries.updateTag(
            name = tag.name.trim(),
            updated_at = now().toEpochMilliseconds(),
            id = tag.id,
            ledger_id = tag.ledgerId,
        ).value
        require(changed == 1L) { "标签不存在或已删除" }
    }

    override suspend fun delete(tagId: TagId) {
        database.transaction {
            database.tagQueries.deleteTagLinks(tagId)
            require(database.tagQueries.deleteTag(tagId).value == 1L) { "标签不存在或已删除" }
        }
    }

    private fun validateTag(tag: Tag) {
        require(tag.name.isNotBlank()) { "标签名称不能为空" }
        require(database.ledgerQueries.activeLedgerId(tag.ledgerId).executeAsOneOrNull() != null) {
            "账本不存在或已删除"
        }
    }
}
