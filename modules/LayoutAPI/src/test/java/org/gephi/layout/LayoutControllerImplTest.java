package org.gephi.layout;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.gephi.graph.api.GraphModel;
import org.gephi.layout.api.LayoutController;
import org.gephi.layout.api.LayoutModel;
import org.gephi.layout.spi.Layout;
import org.gephi.layout.spi.LayoutBuilder;
import org.gephi.layout.spi.LayoutProperty;
import org.gephi.layout.utils.MockLayoutBuilder;
import org.gephi.project.api.ProjectController;
import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;
import org.openide.util.Lookup;

public class LayoutControllerImplTest {

    private final ProjectController projectController = Lookup.getDefault().lookup(ProjectController.class);
    private final LayoutController layoutController = Lookup.getDefault().lookup(LayoutController.class);

    @Before
    public void setUp() {
        projectController.newProject();
    }

    @After
    public void tearDown() {
        projectController.closeCurrentProject();
    }

    @Test
    public void testRunningFromExecuteUntilFinished() throws InterruptedException {
        BlockingLayout layout = new BlockingLayout();
        layoutController.setLayout(layout);
        LayoutModel model = layoutController.getModel();
        List<Object> runningEvents = new CopyOnWriteArrayList<>();
        CountDownLatch finished = new CountDownLatch(1);
        model.addPropertyChangeListener(evt -> {
            if (LayoutModel.RUNNING.equals(evt.getPropertyName())) {
                runningEvents.add(evt.getNewValue());
                if (Boolean.FALSE.equals(evt.getNewValue())) {
                    finished.countDown();
                }
            }
        });

        layoutController.executeLayout(1);
        // Whether or not the layout thread has started yet
        Assert.assertTrue(model.isRunning());
        Assert.assertTrue(layoutController.canStop());
        Assert.assertFalse(layoutController.canExecute());

        layout.release.countDown();
        Assert.assertTrue(finished.await(30, TimeUnit.SECONDS));
        Assert.assertFalse(model.isRunning());
        Assert.assertEquals(List.of(true, false), runningEvents);
    }

    @Test
    public void testNotRunningOnceLayoutFails() throws InterruptedException {
        BlockingLayout layout = new BlockingLayout() {
            @Override
            public void goAlgo() {
                throw new IllegalStateException("Layout failure");
            }
        };
        layoutController.setLayout(layout);
        LayoutModel model = layoutController.getModel();
        CountDownLatch finished = new CountDownLatch(1);
        model.addPropertyChangeListener(evt -> {
            if (LayoutModel.RUNNING.equals(evt.getPropertyName()) && Boolean.FALSE.equals(evt.getNewValue())) {
                finished.countDown();
            }
        });

        layoutController.executeLayout(1);
        Assert.assertTrue("running=false is fired when the layout fails", finished.await(30, TimeUnit.SECONDS));
        Assert.assertFalse(model.isRunning());
    }

    @Test
    public void testNotRunningOnceAllQueuedLayoutsFinished() throws InterruptedException {
        BlockingLayout layout = new BlockingLayout();
        layoutController.setLayout(layout);
        LayoutModel model = layoutController.getModel();
        List<Object> runningEvents = new CopyOnWriteArrayList<>();
        CountDownLatch finished = new CountDownLatch(1);
        model.addPropertyChangeListener(evt -> {
            if (LayoutModel.RUNNING.equals(evt.getPropertyName())) {
                runningEvents.add(evt.getNewValue());
                if (Boolean.FALSE.equals(evt.getNewValue())) {
                    finished.countDown();
                }
            }
        });

        // The second run is queued behind the first one, which waits for the release
        layoutController.executeLayout(1);
        layoutController.executeLayout(1);
        layout.release.countDown();
        Assert.assertTrue(finished.await(30, TimeUnit.SECONDS));

        Assert.assertFalse(model.isRunning());
        Assert.assertEquals("running=false is only fired once both runs completed", List.of(true, true, false),
            runningEvents);
    }

    @Test(timeout = 60000)
    public void testStopLayoutStopsQueuedRun() {
        EndlessLayout layout = new EndlessLayout();
        layoutController.setLayout(layout);
        LayoutModel model = layoutController.getModel();
        try {
            layoutController.executeLayout();
            awaitIterations(layout);
            // A second run submitted while the first iterates, as a plugin or script can
            layoutController.executeLayout();
            layoutController.stopLayout();

            boolean stopped = awaitNotRunning(model);
            Assert.assertTrue("a layout run still iterates after stopLayout(), runs started: " + layout.inits.get(),
                stopped);
        } finally {
            layout.stopAll = true;
        }
    }

    @Test(timeout = 60000)
    public void testClosingProjectStopsQueuedRun() {
        EndlessLayout layout = new EndlessLayout();
        layoutController.setLayout(layout);
        LayoutModel model = layoutController.getModel();
        try {
            layoutController.executeLayout();
            awaitIterations(layout);
            layoutController.executeLayout();
            projectController.closeCurrentProject();

            boolean stopped = awaitNotRunning(model);
            Assert.assertTrue("a layout run still iterates on the closed workspace, runs started: "
                + layout.inits.get(), stopped);
        } finally {
            layout.stopAll = true;
            projectController.newProject();
        }
    }

    private static void awaitIterations(EndlessLayout layout) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (layout.iterations.get() == 0 && System.nanoTime() < deadline) {
            Thread.yield();
        }
        Assert.assertTrue("the layout never iterated", layout.iterations.get() > 0);
    }

    private static boolean awaitNotRunning(LayoutModel model) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (model.isRunning() && System.nanoTime() < deadline) {
            Thread.yield();
        }
        return !model.isRunning();
    }

    /**
     * Each iteration waits until the test releases it.
     */
    private static class BlockingLayout implements Layout {

        final CountDownLatch release = new CountDownLatch(1);
        private final LayoutBuilder builder = new MockLayoutBuilder();

        @Override
        public void initAlgo() {
        }

        @Override
        public void setGraphModel(GraphModel graphModel) {
        }

        @Override
        public void goAlgo() {
            try {
                release.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }

        @Override
        public boolean canAlgo() {
            return true;
        }

        @Override
        public void endAlgo() {
        }

        @Override
        public LayoutProperty[] getProperties() {
            return new LayoutProperty[0];
        }

        @Override
        public void resetPropertiesValues() {
        }

        @Override
        public LayoutBuilder getBuilder() {
            return builder;
        }
    }

    /**
     * Its canAlgo() stays true, as ForceAtlas2's does: a run ends only when it is stopped.
     */
    private static class EndlessLayout implements Layout {

        final AtomicInteger inits = new AtomicInteger();
        final AtomicInteger iterations = new AtomicInteger();
        volatile boolean stopAll;
        private final LayoutBuilder builder = new MockLayoutBuilder();

        @Override
        public void initAlgo() {
            inits.incrementAndGet();
        }

        @Override
        public void setGraphModel(GraphModel graphModel) {
        }

        @Override
        public void goAlgo() {
            iterations.incrementAndGet();
            Thread.yield();
        }

        @Override
        public boolean canAlgo() {
            return !stopAll;
        }

        @Override
        public void endAlgo() {
        }

        @Override
        public LayoutProperty[] getProperties() {
            return new LayoutProperty[0];
        }

        @Override
        public void resetPropertiesValues() {
        }

        @Override
        public LayoutBuilder getBuilder() {
            return builder;
        }
    }
}
