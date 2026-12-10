package com.vicariousvision.chattocalendar.data.share

import com.vicariousvision.chattocalendar.domain.repository.PendingShareRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class InMemoryPendingShareRepository @Inject constructor() : PendingShareRepository {
    private val state = MutableStateFlow<String?>(null)
    override val pending: StateFlow<String?> = state.asStateFlow()

    override fun offer(text: String) {
        if (text.isNotBlank()) state.value = text
    }

    override fun consume(): String? = state.getAndUpdate { null }
}
