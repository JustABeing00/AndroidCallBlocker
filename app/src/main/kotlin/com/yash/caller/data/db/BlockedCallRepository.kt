package com.yash.caller.data.db

import com.yash.caller.core.model.BlockReason
import com.yash.caller.core.model.BlockedCall
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Local store of calls that Caller blocked. */
class BlockedCallRepository(private val dao: BlockedCallDao) {

    fun observeRecent(limit: Int): Flow<List<BlockedCall>> =
        dao.observeRecent(limit).map { rows -> rows.map { it.toModel() } }

    fun observeAll(): Flow<List<BlockedCall>> =
        dao.observeAll().map { rows -> rows.map { it.toModel() } }

    suspend fun record(timestamp: Long, number: String?, reason: BlockReason) {
        dao.insert(
            BlockedCallEntity(
                timestamp = timestamp,
                number = number?.trim()?.takeIf { it.isNotEmpty() },
                reason = reason.name,
            ),
        )
    }

    suspend fun clear() = dao.clear()

    private fun BlockedCallEntity.toModel(): BlockedCall = BlockedCall(
        id = id,
        timestamp = timestamp,
        number = number,
        reason = runCatching { BlockReason.valueOf(reason) }.getOrDefault(BlockReason.NOT_IN_CONTACTS),
    )
}
