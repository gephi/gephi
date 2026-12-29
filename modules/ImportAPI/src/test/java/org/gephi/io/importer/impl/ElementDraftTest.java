package org.gephi.io.importer.impl;

import java.awt.Color;
import java.time.ZoneId;
import java.util.Iterator;
import org.gephi.graph.api.Interval;
import org.gephi.graph.api.TimeRepresentation;
import org.gephi.graph.api.types.IntervalSet;
import org.gephi.graph.api.types.IntervalStringMap;
import org.gephi.graph.api.types.TimestampSet;
import org.gephi.graph.api.types.TimestampStringMap;
import org.gephi.io.importer.api.Issue;
import org.gephi.io.importer.api.Report;
import org.junit.Assert;
import org.junit.Test;

public class ElementDraftTest {

    @Test
    public void testColor() {
        EdgeDraftImpl edge = new EdgeDraftImpl(new ImportContainerImpl(), "0");

        Assert.assertNull(edge.getColor());
        edge.setColor(Color.CYAN);
        Assert.assertEquals(Color.CYAN, edge.getColor());
        edge.setColor(255, 0, 0);
        Assert.assertEquals(Color.RED, edge.getColor());
        edge.setColor(0, 1f, 1f);
        Assert.assertEquals(Color.CYAN, edge.getColor());
        edge.setColor("red");
        Assert.assertEquals(Color.RED, edge.getColor());
        edge.setColor("#00FF00");
        Assert.assertEquals(Color.GREEN, edge.getColor());
        edge.setColor("0x0000FF");
        Assert.assertEquals(Color.BLUE, edge.getColor());
    }

    @Test
    public void testColorUnparsable() {
        EdgeDraftImpl edge = new EdgeDraftImpl(new ImportContainerImpl(), "0");
        edge.setColor("foo");
        Utils.assertContainerIssues(edge.container.getReport(), Issue.Level.WARNING, "foo");
    }

    @Test
    public void testSetValue() {
        EdgeDraftImpl edge = new EdgeDraftImpl(new ImportContainerImpl(), "0");
        Assert.assertNull(edge.getValue("foo"));
        edge.setValue("foo", "bar");
        Assert.assertEquals("bar", edge.getValue("foo"));
    }

    @Test
    public void testSetValueTimestampStringMap() {
        EdgeDraftImpl edge = new EdgeDraftImpl(new ImportContainerImpl(), "0");
        edge.setValue("foo", "bar", 1.0);

        TimestampStringMap t = new TimestampStringMap();
        t.put(1.0, "bar");
        Assert.assertEquals(t, edge.getValue("foo"));
    }

    @Test
    public void testSetValueIntervalStringMap() {
        EdgeDraftImpl edge = new EdgeDraftImpl(new ImportContainerImpl(), "0");
        edge.setValue("foo", "bar", 1.0, 2.0);

        IntervalStringMap i = new IntervalStringMap();
        i.put(new Interval(1.0, 2.0), "bar");
        Assert.assertEquals(i, edge.getValue("foo"));
    }

    @Test(expected = NullPointerException.class)
    public void testSetValueNull() {
        EdgeDraftImpl edge = new EdgeDraftImpl(new ImportContainerImpl(), "0");
        edge.setValue("foo", null);
    }

    @Test(expected = NullPointerException.class)
    public void testSetValueNullIntervalStringMap() {
        EdgeDraftImpl edge = new EdgeDraftImpl(new ImportContainerImpl(), "0");
        edge.setValue("foo", null, 1.0, 2.0);
    }

    @Test(expected = NullPointerException.class)
    public void testSetValueNullTimestampStringMap() {
        EdgeDraftImpl edge = new EdgeDraftImpl(new ImportContainerImpl(), "0");
        edge.setValue("foo", null, 1.0);
    }

    @Test
    public void testSetValueDuplicateInterval() {
        EdgeDraftImpl edge = new EdgeDraftImpl(new ImportContainerImpl(), "0");
        edge.setValue("foo", "bar", 1.0, 2.0);
        edge.setValue("foo", "hello", 1.0, 2.0);
        Utils.assertContainerIssues(edge.container.getReport(), Issue.Level.WARNING, "hello");
    }

    @Test
    public void testSetValueDuplicateTimestamp() {
        EdgeDraftImpl edge = new EdgeDraftImpl(new ImportContainerImpl(), "0");
        edge.setValue("foo", "bar", 1.0);
        edge.setValue("foo", "hello", 1.0);
        Utils.assertContainerIssues(edge.container.getReport(), Issue.Level.WARNING, "hello");
    }

    @Test
    public void testParseAndSetValue() {
        EdgeDraftImpl edge = new EdgeDraftImpl(new ImportContainerImpl(), "0");
        edge.container.addEdgeColumn("foo", String.class);
        edge.parseAndSetValue("foo", "bar");
        Assert.assertEquals("bar", edge.getValue("foo"));
    }

    @Test
    public void testParseAndSetValueEmpty() {
        EdgeDraftImpl edge = new EdgeDraftImpl(new ImportContainerImpl(), "0");
        edge.container.addEdgeColumn("foo", String.class);
        edge.parseAndSetValue("foo", "");
        Assert.assertNull(edge.getValue("foo"));
    }

    @Test
    public void testParseAndSetValueNull() {
        EdgeDraftImpl edge = new EdgeDraftImpl(new ImportContainerImpl(), "0");
        edge.container.addEdgeColumn("foo", String.class);
        edge.parseAndSetValue("foo", null);
        Assert.assertNull(edge.getValue("foo"));
    }

    // Bug fix: parseAndSetValue variants were calling getColumn(key) which returns
    // null for undeclared columns, then dereferencing it without a null check (NPE).
    @Test
    public void testParseAndSetValueMissingColumn() {
        EdgeDraftImpl edge = new EdgeDraftImpl(new ImportContainerImpl(), "0");
        // "unknown" column was never registered — must log SEVERE, not throw NPE
        edge.parseAndSetValue("unknown", "value");
        Utils.assertContainerIssues(edge.container.getReport(), Issue.Level.SEVERE, "unknown");
    }

    @Test
    public void testParseAndSetValueMissingColumnTimestamp() {
        EdgeDraftImpl edge = new EdgeDraftImpl(new ImportContainerImpl(), "0");
        edge.parseAndSetValue("unknown", "value", 1.0);
        Utils.assertContainerIssues(edge.container.getReport(), Issue.Level.SEVERE, "unknown");
    }

    @Test
    public void testParseAndSetValueMissingColumnInterval() {
        EdgeDraftImpl edge = new EdgeDraftImpl(new ImportContainerImpl(), "0");
        edge.parseAndSetValue("unknown", "value", 1.0, 2.0);
        Utils.assertContainerIssues(edge.container.getReport(), Issue.Level.SEVERE, "unknown");
    }

    private static final double NEW_YORK_2020_01_01 = 1577854800000.0;
    private static final double NEW_YORK_2020_01_02 = 1577941200000.0;

    @Test
    public void testAddIntervalsUsesContainerTimeZone() {
        ImportContainerImpl container = new ImportContainerImpl();
        container.setTimeRepresentation(TimeRepresentation.INTERVAL);
        container.setTimeZone(ZoneId.of("America/New_York"));
        EdgeDraftImpl edge = new EdgeDraftImpl(container, "0");
        edge.addIntervals("<[2020-01-01, 2020-01-02]>");
        Assert.assertEquals(new IntervalSet(new double[] {NEW_YORK_2020_01_01, NEW_YORK_2020_01_02}), edge.timeSet);
    }

    @Test
    public void testAddTimestampsUsesContainerTimeZone() {
        ImportContainerImpl container = new ImportContainerImpl();
        container.setTimeRepresentation(TimeRepresentation.TIMESTAMP);
        container.setTimeZone(ZoneId.of("America/New_York"));
        EdgeDraftImpl edge = new EdgeDraftImpl(container, "0");
        edge.addTimestamps("[2020-01-01]");
        TimestampSet expected = new TimestampSet();
        expected.add(NEW_YORK_2020_01_01);
        Assert.assertEquals(expected, edge.timeSet);
    }

    @Test
    public void testParseAndSetValueDateUsesContainerTimeZone() {
        ImportContainerImpl container = new ImportContainerImpl();
        container.setTimeZone(ZoneId.of("America/New_York"));
        EdgeDraftImpl edge = new EdgeDraftImpl(container, "0");
        container.addEdgeColumn("when", TimestampSet.class);
        edge.parseAndSetValue("when", "[2020-01-01]");
        TimestampSet expected = new TimestampSet();
        expected.add(NEW_YORK_2020_01_01);
        Assert.assertEquals(expected, edge.getValue("when"));
    }
}
