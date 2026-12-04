package com.ramitsuri.podcasts.utils

import com.ramitsuri.podcasts.repositories.EpisodesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.consumeEach
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class QueueRearrangementHelper(
    scope: CoroutineScope,
    repo: EpisodesRepository,
) {
    private val _queuePositions = MutableStateFlow<Map<String, Int>>(mapOf())
    val queuePositions = _queuePositions.asStateFlow()

    private val queueRearrangementChannel = Channel<QueueAction>()

    suspend fun updateQueuePositions(
        id1: String,
        position1: Int,
        id2: String,
        position2: Int,
    ) {
        _queuePositions.update {
            it.toMutableMap().apply {
                put(id1, position1)
                put(id2, position2)
            }
        }
        queueRearrangementChannel.send(QueueAction.Swap(id1, position1, id2, position2))
    }

    suspend fun updateQueueOrder(episodeIds: List<String>) {
        queueRearrangementChannel.send(QueueAction.Reorder(episodeIds))
    }

    init {
        scope.launch {
            queueRearrangementChannel.consumeEach { action ->
                when (action) {
                    is QueueAction.Swap -> {
                        repo.updateQueuePositions(action.id1, action.position1, action.id2, action.position2)
                    }

                    is QueueAction.Reorder -> {
                        // Clear drag overrides after any queued swaps have persisted so SQLite order takes over
                        _queuePositions.value = emptyMap()
                        repo.updateQueueOrder(action.episodeIds)
                    }
                }
            }
        }
    }

    private sealed interface QueueAction {
        data class Swap(
            val id1: String,
            val position1: Int,
            val id2: String,
            val position2: Int,
        ) : QueueAction

        data class Reorder(
            val episodeIds: List<String>,
        ) : QueueAction
    }
}
