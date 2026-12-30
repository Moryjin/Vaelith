package com.moryjin.moriyumi

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

@OptIn(ExperimentalCoroutinesApi::class)
class ExternalImportSessionCoordinatorTest {

    @Test
    fun lockingMidImportAndUnlockingDecoyVaultLeaksZeroDataAndZeroEvents() = runTest {
        val isLocked = AtomicBoolean(false)
        val isDecoy = AtomicBoolean(false)
        val docAStarted = CompletableDeferred<Unit>()
        val committedDocs = mutableListOf<String>()
        val startedDocs = mutableListOf<String>()
        val cancelledCount = AtomicInteger(0)

        val workerScope = CoroutineScope(StandardTestDispatcher(testScheduler) + SupervisorJob())
        try {
            val coordinator = ExternalImportSessionCoordinator<String>(
                scope = workerScope,
                isSessionAllowed = { !isLocked.get() && !isDecoy.get() },
                performImport = { item, canCommit ->
                    startedDocs += item
                    if (item == "doc-A-secret") {
                        docAStarted.complete(Unit)
                        try {
                            awaitCancellation()
                        } catch (ce: kotlinx.coroutines.CancellationException) {
                            cancelledCount.incrementAndGet()
                            throw ce
                        }
                    }
                    if (!canCommit()) {
                        return@ExternalImportSessionCoordinator Result.failure(IllegalStateException("cancelled"))
                    }
                    committedDocs += item
                    Result.success("note-$item" to "Title $item")
                },
                defaultErrorMessage = { "failed" },
            )

            // 1. Real vault session: enqueue slow doc-A and queued doc-B
            assertTrue(coordinator.enqueue("doc-A-secret"))
            assertTrue(coordinator.enqueue("doc-B-queued"))
            docAStarted.await()

            // 2. Lock app mid-import (screen off / auto-lock)
            isLocked.set(true)
            coordinator.invalidateSession()
            advanceUntilIdle()

            assertEquals("In-flight import must be cancelled on lock", 1, cancelledCount.get())
            assertTrue("Zero docs may commit after lock", committedDocs.isEmpty())
            assertEquals("Queued doc-B must never even start after lock", listOf("doc-A-secret"), startedDocs)

            // 3. Unlock into Decoy Vault -> collect events; ZERO events or titles from doc-A/doc-B may appear!
            isDecoy.set(true)
            isLocked.set(false)
            val decoyEvents = mutableListOf<MoriyumiViewModel.ExternalDocumentImportEvent>()
            val decoyCollector = launch(UnconfinedTestDispatcher(testScheduler)) {
                coordinator.events.collect { decoyEvents += it }
            }
            advanceUntilIdle()
            assertTrue("Decoy session must receive zero events from locked real session", decoyEvents.isEmpty())
            assertFalse("Decoy session must reject new external document imports", coordinator.enqueue("doc-C-in-decoy"))
            advanceUntilIdle()
            assertTrue("Decoy session must remain completely silent", decoyEvents.isEmpty())
            decoyCollector.cancel()

            // 4. Lock again and unlock into Real Vault -> brand-new doc-D succeeds cleanly with zero stale events
            isLocked.set(true)
            coordinator.invalidateSession()
            isDecoy.set(false)
            isLocked.set(false)

            val realEvents = mutableListOf<MoriyumiViewModel.ExternalDocumentImportEvent>()
            val realCollector = launch(UnconfinedTestDispatcher(testScheduler)) {
                coordinator.events.collect { realEvents += it }
            }
            assertTrue(coordinator.enqueue("doc-D-fresh"))
            advanceUntilIdle()

            assertEquals(listOf("doc-D-fresh"), committedDocs)
            assertEquals(
                listOf(
                    MoriyumiViewModel.ExternalDocumentImportEvent.Started,
                    MoriyumiViewModel.ExternalDocumentImportEvent.Succeeded("note-doc-D-fresh", "Title doc-D-fresh"),
                ),
                realEvents,
            )
            realCollector.cancel()
        } finally {
            workerScope.cancel()
        }
    }

    @Test
    fun completedEventBufferedBeforeLockIsDrainedAndNeverDeliveredToDecoyVault() = runTest {
        val isLocked = AtomicBoolean(false)
        val isDecoy = AtomicBoolean(false)
        val committedDocs = mutableListOf<String>()

        val workerScope = CoroutineScope(StandardTestDispatcher(testScheduler) + SupervisorJob())
        try {
            val coordinator = ExternalImportSessionCoordinator<String>(
                scope = workerScope,
                isSessionAllowed = { !isLocked.get() && !isDecoy.get() },
                performImport = { item, canCommit ->
                    if (!canCommit()) {
                        Result.failure(IllegalStateException("cancelled"))
                    } else {
                        committedDocs += item
                        Result.success("note-$item" to "Secret Title $item")
                    }
                },
                defaultErrorMessage = { "failed" },
            )

            // Import completes while UI collector is paused/unmounted (e.g., rapid lock right as import finishes)
            assertTrue(coordinator.enqueue("doc-finished-just-before-lock"))
            advanceUntilIdle()
            assertEquals(listOf("doc-finished-just-before-lock"), committedDocs)

            // Lock app & switch to Decoy Vault before UI collects buffered Succeeded event
            isLocked.set(true)
            coordinator.invalidateSession()
            isDecoy.set(true)
            isLocked.set(false)

            val decoyEvents = mutableListOf<MoriyumiViewModel.ExternalDocumentImportEvent>()
            val decoyCollector = launch(UnconfinedTestDispatcher(testScheduler)) {
                coordinator.events.collect { decoyEvents += it }
            }
            advanceUntilIdle()
            assertTrue(
                "Buffered Succeeded(noteId, Secret Title) from real session must be drained on lock and NEVER leak to Decoy Vault",
                decoyEvents.isEmpty(),
            )
            decoyCollector.cancel()
        } finally {
            workerScope.cancel()
        }
    }
}
