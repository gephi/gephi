package org.gephi.filters;

import static org.awaitility.Awaitility.await;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.gephi.filters.api.Query;
import org.gephi.graph.GraphGenerator;
import org.gephi.graph.api.GraphModel;
import org.gephi.project.impl.WorkspaceImpl;
import org.junit.Assert;
import org.junit.Test;

public class FilterAutoRefreshorTest {

    @Test
    public void testConcurrentSetEnableDoesNotThrow() throws Exception {
        FilterModelImpl filterModel = Utils.newFilterModelWithGraph();
        FilterAutoRefreshor autoRefreshor = filterModel.getAutoRefreshor();

        //Simulate the caller thread and a background FilterThread both toggling
        //auto-refresh around the same time, as happens when a filter/select operation
        //completes right as the model's current result is set/cleared elsewhere
        int threadCount = 16;
        int iterationsPerThread = 200;
        CountDownLatch startLatch = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        List<Thread> threads = new ArrayList<>();
        for (int i = 0; i < threadCount; i++) {
            Thread t = new Thread(() -> {
                try {
                    startLatch.await();
                    for (int j = 0; j < iterationsPerThread; j++) {
                        autoRefreshor.setEnable(true);
                        autoRefreshor.setEnable(false);
                    }
                } catch (Throwable ex) {
                    failure.compareAndSet(null, ex);
                }
            });
            threads.add(t);
            t.start();
        }
        startLatch.countDown();
        for (Thread t : threads) {
            t.join();
        }
        autoRefreshor.setRunning(false);

        if (failure.get() != null) {
            throw new AssertionError("Concurrent setEnable() calls threw", failure.get());
        }
    }

    @Test(timeout = 60_000)
    public void testFilterClearedDuringRefreshDoesNotStopAutoRefresh() throws Exception {
        WorkspaceImpl workspace = new WorkspaceImpl(null, 0);
        GraphModel graphModel = GraphGenerator.build(workspace).generateTinyGraph().getGraphModel();
        PausingFilterModel filterModel = new PausingFilterModel(workspace);
        FilterAutoRefreshor autoRefreshor = filterModel.getAutoRefreshor();
        AtomicReference<Throwable> uncaught = new AtomicReference<>();
        autoRefreshor.setUncaughtExceptionHandler((thread, ex) -> uncaught.set(ex));
        try {
            FilterQueryImpl query = new FilterQueryImpl(null, new BlockingFilter());
            filterModel.setFilterState(true, false, query);
            filterModel.setFilterThread(new FilterThread(filterModel, query));
            autoRefreshor.setEnable(true);

            //A graph change makes the refreshor call manualRefresh(), which stops in getCurrentQuery()
            filterModel.pauseNextRefresh.set(true);
            graphModel.getGraph().addNode(graphModel.factory().newNode("added"));
            Assert.assertTrue(filterModel.refreshPaused.await(20, TimeUnit.SECONDS));

            //Meanwhile the filter is cleared, as filterVisible(null) does
            filterModel.setFilterThread(null);
            filterModel.resumeRefresh.countDown();

            await().atMost(20, TimeUnit.SECONDS)
                .until(() -> !autoRefreshor.isAlive() || autoRefreshor.getState() == Thread.State.TIMED_WAITING);
            Assert.assertNull("Auto-refresh thread failed", uncaught.get());
            Assert.assertTrue(autoRefreshor.isAlive());
        } finally {
            filterModel.resumeRefresh.countDown();
            filterModel.destroy();
        }
    }

    private static class PausingFilterModel extends FilterModelImpl {

        final AtomicBoolean pauseNextRefresh = new AtomicBoolean();
        final CountDownLatch refreshPaused = new CountDownLatch(1);
        final CountDownLatch resumeRefresh = new CountDownLatch(1);

        PausingFilterModel(WorkspaceImpl workspace) {
            super(workspace);
        }

        @Override
        public Query getCurrentQuery() {
            Query query = super.getCurrentQuery();
            if (Thread.currentThread() == getAutoRefreshor() && pauseNextRefresh.compareAndSet(true, false)) {
                refreshPaused.countDown();
                try {
                    resumeRefresh.await(30, TimeUnit.SECONDS);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                }
            }
            return query;
        }
    }
}
