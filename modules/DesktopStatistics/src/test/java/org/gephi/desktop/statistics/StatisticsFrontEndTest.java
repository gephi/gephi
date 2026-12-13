package org.gephi.desktop.statistics;

import java.lang.reflect.Field;
import javax.swing.JButton;
import javax.swing.SwingUtilities;
import org.gephi.graph.api.GraphModel;
import org.gephi.statistics.spi.Statistics;
import org.gephi.statistics.spi.StatisticsUI;
import org.gephi.utils.longtask.spi.LongTask;
import org.gephi.utils.progress.ProgressTicket;
import org.junit.Assert;
import org.junit.Test;

/**
 * The panel of a statistic is one StatisticsFrontEnd shared by every workspace, refreshed with the model of the
 * workspace being shown.
 */
public class StatisticsFrontEndTest {

    /**
     * The same statistic runs in workspace 2, then in workspace 1. Back on workspace 1, Cancel cancels workspace 1's
     * run and leaves workspace 2's alone.
     */
    @Test(timeout = 30000)
    public void testCancelReachesTheShownWorkspacesRun() throws Exception {
        StatisticsUI ui = new StatisticsModelUIImplTest.StubStatisticsUI(CancellableStatistics.class);
        CancellableStatistics run1 = new CancellableStatistics();
        CancellableStatistics run2 = new CancellableStatistics();
        StatisticsModelUIImpl workspace1 = new StatisticsModelUIImpl(null);
        StatisticsModelUIImpl workspace2 = new StatisticsModelUIImpl(null);
        workspace1.setRunning(run1, true);
        workspace2.setRunning(run2, true);

        SwingUtilities.invokeAndWait(() -> {
            StatisticsFrontEnd frontEnd = new StatisticsFrontEnd(ui);
            frontEnd.refreshModel(workspace2);
            frontEnd.refreshModel(workspace1);
            runButton(frontEnd).doClick();
        });

        Assert.assertFalse("Cancel on workspace 1 cancelled workspace 2's run", run2.cancelled);
        Assert.assertTrue("Cancel on workspace 1 did not cancel workspace 1's run", run1.cancelled);
    }

    private static JButton runButton(StatisticsFrontEnd frontEnd) {
        try {
            Field field = StatisticsFrontEnd.class.getDeclaredField("runButton");
            field.setAccessible(true);
            return (JButton) field.get(frontEnd);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    public static class CancellableStatistics implements Statistics, LongTask {

        volatile boolean cancelled;

        @Override
        public void execute(GraphModel graphModel) {
        }

        @Override
        public String getReport() {
            return null;
        }

        @Override
        public boolean cancel() {
            cancelled = true;
            return true;
        }

        @Override
        public void setProgressTicket(ProgressTicket progressTicket) {
        }
    }
}
