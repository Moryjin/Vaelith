package com.moryjin.moriyumi

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong

/**
 * Session-isolated sequential queue for external document imports (`ACTION_VIEW`):
 * - Survives Compose recomposition and screen rotation (runs on `viewModelScope`).
 * - Strictly enforces Vault Lock & Decoy Vault boundaries: calling [invalidateSession]
 *   increments the monotonic epoch, cancels any in-flight import job immediately,
 *   and drains both pending request and buffered UI event channels so zero data,
 *   toasts, titles, or routes can ever cross into a locked or Decoy Vault session.
 */
internal class ExternalImportSessionCoordinator<T>(
    private val scope: CoroutineScope,
    private val isSessionAllowed: () -> Boolean,
    private val performImport: suspend (item: T, canCommit: () -> Boolean) -> Result<Pair<String, String>>,
    private val defaultErrorMessage: () -> String,
) {
    private val sessionEpoch = AtomicLong(0L)
    private val requestQueue = Channel<Pair<Long, T>>(Channel.UNLIMITED)
    private val _events = Channel<MoriyumiViewModel.ExternalDocumentImportEvent>(Channel.UNLIMITED)
    val events: Flow<MoriyumiViewModel.ExternalDocumentImportEvent> = _events.receiveAsFlow()

    private val jobLock = Any()
    private var activeImportJob: Job? = null

    init {
        scope.launch {
            for ((itemEpoch, item) in requestQueue) {
                if (!isEpochActive(itemEpoch)) continue
                _events.trySend(MoriyumiViewModel.ExternalDocumentImportEvent.Started)
                val job = scope.launch(start = CoroutineStart.LAZY) {
                    val result = try {
                        performImport(item) { isEpochActive(itemEpoch) }
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (t: Throwable) {
                        Result.failure(t)
                    }
                    if (!isEpochActive(itemEpoch)) return@launch
                    result.onSuccess { (noteId, title) ->
                        if (isEpochActive(itemEpoch)) {
                            _events.trySend(MoriyumiViewModel.ExternalDocumentImportEvent.Succeeded(noteId, title))
                        }
                    }.onFailure { err ->
                        if (err is CancellationException) return@onFailure
                        if (isEpochActive(itemEpoch)) {
                            _events.trySend(
                                MoriyumiViewModel.ExternalDocumentImportEvent.Failed(
                                    err.message ?: defaultErrorMessage(),
                                ),
                            )
                        }
                    }
                }
                val shouldStart = synchronized(jobLock) {
                    if (!isEpochActive(itemEpoch)) {
                        false
                    } else {
                        activeImportJob = job
                        true
                    }
                }
                if (!shouldStart) {
                    job.cancel()
                    continue
                }
                job.start()
                job.join()
                synchronized(jobLock) {
                    if (activeImportJob === job) {
                        activeImportJob = null
                    }
                }
            }
        }
    }

    private fun isEpochActive(expectedEpoch: Long): Boolean =
        sessionEpoch.get() == expectedEpoch && isSessionAllowed()

    fun enqueue(item: T): Boolean {
        if (!isSessionAllowed()) return false
        val epoch = sessionEpoch.get()
        return requestQueue.trySend(epoch to item).isSuccess
    }

    fun invalidateSession() {
        sessionEpoch.incrementAndGet()
        val jobToCancel = synchronized(jobLock) {
            val current = activeImportJob
            activeImportJob = null
            current
        }
        jobToCancel?.cancel()
        while (requestQueue.tryReceive().isSuccess) {
            // Drain stale queued requests from the previous session
        }
        while (_events.tryReceive().isSuccess) {
            // Drain buffered UI events so no title/toast/navigation crosses into Lock or Decoy
        }
    }
}
