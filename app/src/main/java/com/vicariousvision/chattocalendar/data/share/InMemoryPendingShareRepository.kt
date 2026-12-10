package com.vicariousvision.chattocalendar.data.share

import com.vicariousvision.chattocalendar.domain.model.SharedContent
import com.vicariousvision.chattocalendar.domain.repository.PendingShareRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class InMemoryPendingShareRepository @Inject constructor() : PendingShareRepository {
    private val state = MutableStateFlow<SharedContent?>(null)
    override val pending: StateFlow<SharedContent?> = state.asStateFlow()

    override fun offer(content: SharedContent) {
        if (content is SharedContent.Text && content.text.isBlank()) return
        state.value = content
    }

    override fun consume(): SharedContent? = state.getAndUpdate { null }
}
