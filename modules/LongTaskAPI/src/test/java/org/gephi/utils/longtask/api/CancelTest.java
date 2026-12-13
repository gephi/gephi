package org.gephi.utils.longtask.api;

import java.lang.management.ManagementFactory;
import java.lang.management.ThreadInfo;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.gephi.utils.longtask.spi.LongTask;
import org.gephi.utils.progress.ProgressTicket;
import org.gephi.utils.progress.ProgressTicketProvider;
import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;
import org.netbeans.junit.MockServices;
import org.openide.util.Cancellable;

/**
 * Cancellation of tasks that ignore {@link LongTask#cancel()}, which is what every layout that is not itself a
 * {@link LongTask} does. Threads are ordered with latches and with hooks in the progress tickets, which the
 * executor calls at fixed points: a ticket's <code>finish()</code> runs on the worker after the task completed, and
 * on the cancel timer's thread when the timer completes the task.
 */
public class CancelTest {

    private static final long WAIT = 10;

    @Before
    public void setUp() {
        HookedTickets.HOOKS.clear();
        HookedTickets.CANCELLABLES.clear();
        MockServices.setServices(HookedTickets.class);
    }

    @After
    public void tearDown() {
        HookedTickets.HOOKS.clear();
        HookedTickets.CANCELLABLES.clear();
        MockServices.setServices();
    }

    /**
     * Clicking Stop twice schedules two cancel timers. Only the second was cancelled when the task completed, so the
     * first one's non-daemon thread stayed alive until its delay expired.
     */
    @Test(timeout = 60000)
    public void testSecondCancelLeavesNoTimerThreadBehind() throws Exception {
        String name = "secondCancel";
        // 30 s: the first timer cannot have fired while the test looks for its thread
        LongTaskExecutor executor = new LongTaskExecutor(true, name, 30);
        CountDownLatch finished = new CountDownLatch(1);
        executor.setLongTaskListener(task -> finished.countDown());
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);

        executor.execute(new IgnoringTask(), () -> {
            started.countDown();
            awaitQuietly(release, WAIT);
        });
        Assert.assertTrue(started.await(WAIT, TimeUnit.SECONDS));
        executor.cancel();
        executor.cancel();
        release.countDown();
        Assert.assertTrue(finished.await(WAIT, TimeUnit.SECONDS));
        Assert.assertFalse(executor.isRunning());

        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(WAIT);
        while (countThreads(name + "_cancelTimer") > 0 && System.nanoTime() < deadline) {
            Thread.yield();
        }
        Assert.assertEquals("cancel timer threads alive after the task completed", 0,
            countThreads(name + "_cancelTimer"));
    }

    /**
     * Task A's cancel timer completes A late, after a second cancel() has scheduled a timer for the next task B.
     * Completing A must not cancel B's timer, otherwise B, which ignores cancel(), is never interrupted nor reported
     * finished.
     */
    @Test(timeout = 90000)
    public void testLateCompletionOfOneTaskKeepsNextTasksTimer() throws Exception {
        LongTaskExecutor executor = new LongTaskExecutor(true, "nextTimer", 1);
        LongTask taskA = new IgnoringTask();
        LongTask taskB = new IgnoringTask();
        CountDownLatch bReported = new CountDownLatch(1);
        executor.setLongTaskListener(task -> {
            if (task == taskB) {
                bReported.countDown();
            }
        });

        // Z occupies the worker: its ticket's finish(), after Z completed, waits for zTail
        CountDownLatch zInTail = new CountDownLatch(1);
        CountDownLatch zTail = new CountDownLatch(1);
        HookedTickets.HOOKS.put("Z", onWorker -> {
            if (onWorker) {
                zInTail.countDown();
                awaitQuietly(zTail, 3 * WAIT);
            }
        });
        // A's timer stops in A's ticket's finish(), after claiming A and before completing it
        CountDownLatch aTimerInFinish = new CountDownLatch(1);
        CountDownLatch aGate = new CountDownLatch(1);
        HookedTickets.HOOKS.put("A", onWorker -> {
            if (!onWorker) {
                aTimerInFinish.countDown();
                awaitQuietly(aGate, 3 * WAIT);
            }
        });
        CountDownLatch releaseB = new CountDownLatch(1);

        executor.execute(new IgnoringTask(), () -> {
        }, "Z", null);
        Assert.assertTrue(zInTail.await(WAIT, TimeUnit.SECONDS));
        executor.execute(taskA, () -> {
        }, "A", null);
        executor.execute(taskB, () -> awaitQuietly(releaseB, 30), "B", null);
        try {
            executor.cancel();   // no current task: targets A, the first pending task
            Assert.assertTrue(aTimerInFinish.await(WAIT, TimeUnit.SECONDS));
            executor.cancel();   // A's future is cancelled: targets B
            aGate.countDown();   // A's timer now completes A
            zTail.countDown();   // the worker moves on to B
            Assert.assertTrue("B ignored cancel() and was never interrupted nor reported finished",
                bReported.await(WAIT, TimeUnit.SECONDS));
        } finally {
            aGate.countDown();
            zTail.countDown();
            releaseB.countDown();
        }
    }

    /**
     * A cancel timer that fires as its task completes, after the task's thread claimed the completion, must leave
     * the completed task alone: its future keeps the result and its thread is not interrupted. The test holds the
     * executor's monitor so the worker, having claimed the completion, waits to complete the task while the timer
     * fires.
     */
    @Test(timeout = 60000)
    public void testTimerFiringAsTaskCompletesLeavesTaskAlone() throws Exception {
        String name = "lateTimer";
        LongTaskExecutor executor = new LongTaskExecutor(true, name, 1);
        CountDownLatch finished = new CountDownLatch(1);
        executor.setLongTaskListener(task -> finished.countDown());
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);

        Future<Integer> future = executor.execute(new IgnoringTask(), () -> {
            started.countDown();
            awaitQuietly(release, WAIT);
            return 42;
        }, "T", null);
        Assert.assertTrue(started.await(WAIT, TimeUnit.SECONDS));
        boolean cancelledByTimer;
        synchronized (executor) {
            executor.cancel();
            release.countDown();
            // The body returned and the worker claimed the completion; it now waits for the monitor
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(WAIT);
            while (!isBlocked(name) && System.nanoTime() < deadline) {
                Thread.yield();
            }
            Assert.assertTrue("the worker did not reach the completion", isBlocked(name));
            // The timer is due 1 s after cancel(); give it 3 s to act on the future
            deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
            while (!future.isCancelled() && System.nanoTime() < deadline) {
                Thread.yield();
            }
            cancelledByTimer = future.isCancelled();
        }
        Assert.assertTrue(finished.await(WAIT, TimeUnit.SECONDS));
        Assert.assertFalse("the future of a task that completed with 42 was cancelled by its cancel timer",
            cancelledByTimer);
        Assert.assertEquals(42, future.get(WAIT, TimeUnit.SECONDS).intValue());
    }

    /**
     * Cancel on a task's progress bar cancels that task only. The worker finishes a task's progress after
     * completing it, so the bar is still on screen while the next task starts.
     */
    @Test(timeout = 60000)
    public void testCancelOnFinishingTasksProgressDoesNotCancelNextTask() throws Exception {
        LongTaskExecutor executor = new LongTaskExecutor(true, "progressCancel");
        RecordingTask taskA = new RecordingTask();
        RecordingTask taskB = new RecordingTask();
        CountDownLatch bothFinished = new CountDownLatch(2);
        executor.setLongTaskListener(task -> bothFinished.countDown());
        CountDownLatch bSubmitted = new CountDownLatch(1);
        // Cancel is clicked on A's progress bar while A's progress finishes
        HookedTickets.HOOKS.put("A", onWorker -> {
            if (onWorker) {
                HookedTickets.CANCELLABLES.get("A").cancel();
            }
        });

        executor.execute(taskA, () -> awaitQuietly(bSubmitted, WAIT), "A", null);
        executor.execute(taskB, () -> {
        }, "B", null);
        bSubmitted.countDown();
        Assert.assertTrue(bothFinished.await(WAIT, TimeUnit.SECONDS));

        Assert.assertFalse("Cancel on A's progress bar cancelled B", taskB.cancelled.get());
    }

    /**
     * On a synchronous executor, a task that ignores cancel() is interrupted after the delay, as the constructor
     * documents. The thread to interrupt is the one running the task, not the cancel timer's own thread.
     */
    @Test(timeout = 60000)
    public void testSynchronousCancelInterruptsTaskThread() throws Exception {
        LongTaskExecutor executor = new LongTaskExecutor(false, "syncInterrupt", 1);
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch interrupted = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        Thread caller = new Thread(() -> executor.execute(new IgnoringTask(), () -> {
            started.countDown();
            try {
                release.await(3 * WAIT, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                interrupted.countDown();
            }
        }), "syncInterrupt-caller");
        caller.start();
        try {
            Assert.assertTrue(started.await(WAIT, TimeUnit.SECONDS));
            executor.cancel();
            Assert.assertTrue("the task thread was never interrupted", interrupted.await(WAIT, TimeUnit.SECONDS));
        } finally {
            release.countDown();
            caller.join(TimeUnit.SECONDS.toMillis(WAIT));
        }
    }

    /**
     * Two threads calling execute() on one synchronous executor. While either task body runs, the executor reports
     * itself running.
     */
    @Test(timeout = 60000)
    public void testSynchronousExecutorRunningWhileAnyBodyRuns() throws Exception {
        LongTaskExecutor executor = new LongTaskExecutor(false, "syncTwoCallers");
        CountDownLatch aStarted = new CountDownLatch(1);
        CountDownLatch releaseA = new CountDownLatch(1);
        Thread callerA = new Thread(() -> executor.execute(null, () -> {
            aStarted.countDown();
            awaitQuietly(releaseA, 3 * WAIT);
        }), "syncTwoCallers-a");
        callerA.start();
        Thread callerB = null;
        try {
            Assert.assertTrue(aStarted.await(WAIT, TimeUnit.SECONDS));
            CountDownLatch bReturned = new CountDownLatch(1);
            callerB = new Thread(() -> {
                try {
                    executor.execute(null, () -> {
                    });
                } catch (IllegalStateException documented) {
                    // "if a task is still executing at this time"
                } finally {
                    bReturned.countDown();
                }
            }, "syncTwoCallers-b");
            callerB.start();
            // Either B waits for A, or B runs and returns; give it the time to return
            bReturned.await(2, TimeUnit.SECONDS);
            Assert.assertTrue("A's body is running but isRunning() is false", executor.isRunning());
        } finally {
            releaseA.countDown();
            callerA.join(TimeUnit.SECONDS.toMillis(WAIT));
            if (callerB != null) {
                callerB.join(TimeUnit.SECONDS.toMillis(WAIT));
            }
        }
        Assert.assertFalse(executor.isRunning());
    }

    private static int countThreads(String name) {
        int n = 0;
        for (ThreadInfo info : ManagementFactory.getThreadMXBean().dumpAllThreads(false, false)) {
            if (name.equals(info.getThreadName())) {
                n++;
            }
        }
        return n;
    }

    private static boolean isBlocked(String threadName) {
        for (ThreadInfo info : ManagementFactory.getThreadMXBean().dumpAllThreads(false, false)) {
            if (threadName.equals(info.getThreadName()) && info.getThreadState() == Thread.State.BLOCKED) {
                return true;
            }
        }
        return false;
    }

    private static void awaitQuietly(CountDownLatch latch, long seconds) {
        try {
            latch.await(seconds, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /**
     * A task that does not respond to cancel(), like the layout run of a layout that is not a LongTask.
     */
    private static class IgnoringTask implements LongTask {

        @Override
        public boolean cancel() {
            return false;
        }

        @Override
        public void setProgressTicket(ProgressTicket progressTicket) {
        }
    }

    private static class RecordingTask implements LongTask {

        final AtomicBoolean cancelled = new AtomicBoolean();

        @Override
        public boolean cancel() {
            cancelled.set(true);
            return true;
        }

        @Override
        public void setProgressTicket(ProgressTicket progressTicket) {
        }
    }

    /**
     * Called from a ticket's finish(): true on the executor's worker or calling thread, false on a cancel timer's
     * thread.
     */
    interface FinishHook {

        void onFinish(boolean onWorker);
    }

    /**
     * Progress tickets keyed by task name. finish() calls the hook registered for the name, and the Cancellable the
     * executor gives each ticket is kept so a test can click Cancel.
     */
    public static class HookedTickets implements ProgressTicketProvider {

        static final Map<String, FinishHook> HOOKS = new ConcurrentHashMap<>();
        static final Map<String, Cancellable> CANCELLABLES = new ConcurrentHashMap<>();

        @Override
        public ProgressTicket createTicket(String taskName, Cancellable cancellable) {
            CANCELLABLES.put(taskName, cancellable);
            return new ProgressTicket() {
                @Override
                public void finish() {
                    FinishHook hook = HOOKS.get(taskName);
                    if (hook != null) {
                        hook.onFinish(!Thread.currentThread().getName().endsWith("_cancelTimer"));
                    }
                }

                @Override
                public void finish(String finishMessage) {
                    finish();
                }

                @Override
                public void progress() {
                }

                @Override
                public void progress(int workunit) {
                }

                @Override
                public void progress(String message) {
                }

                @Override
                public void progress(String message, int workunit) {
                }

                @Override
                public String getDisplayName() {
                    return taskName;
                }

                @Override
                public void setDisplayName(String newDisplayName) {
                }

                @Override
                public void start() {
                }

                @Override
                public void start(int workunits) {
                }

                @Override
                public void switchToDeterminate(int workunits) {
                }

                @Override
                public void switchToIndeterminate() {
                }
            };
        }
    }
}
