package org.gephi.io.importer.plugin.file;

import java.time.ZoneId;
import java.time.ZoneOffset;
import org.gephi.graph.api.AttributeUtils;
import org.gephi.graph.api.types.TimestampDoubleMap;
import org.gephi.graph.api.types.TimestampIntegerMap;
import org.gephi.io.importer.api.Container;
import org.gephi.io.importer.api.EdgeDraft;
import org.gephi.io.importer.api.MetadataDraft;
import org.gephi.io.importer.api.NodeDraft;
import org.gephi.io.importer.impl.ImportContainerImpl;
import org.junit.Assert;
import org.junit.Test;

public class GEXFTest {

    @Test
    public void testBasicGraph() {
        ImporterGEXF importer = new ImporterGEXF();
        importer.setReader(Utils.getReader("gexf/basic.gexf"));

        Container container = new ImportContainerImpl();
        importer.execute(container.getLoader());

        Assert.assertTrue(container.verify());

        NodeDraft[] nodes = Utils.toNodesArray(container);
        EdgeDraft[] edges = Utils.toEdgesArray(container);

        Utils.assertSameIds(nodes, "0", "1");
        Utils.assertSameIds(edges, "0");
    }

    @Test
    public void testDoubleInfinity() {
        ImporterGEXF importer = new ImporterGEXF();
        importer.setReader(Utils.getReader("gexf/infinity.gexf"));

        Container container = new ImportContainerImpl();
        importer.execute(container.getLoader());

        NodeDraft node = Utils.getNode(container, "0");
        Assert.assertEquals(Double.POSITIVE_INFINITY, node.getValue("0"));
        Assert.assertEquals(Double.NEGATIVE_INFINITY, node.getValue("1"));
    }

    @Test
    public void testZeroWeight() {
        ImporterGEXF importer = new ImporterGEXF();
        importer.setReader(Utils.getReader("gexf/zeroweight.gexf"));

        Container container = new ImportContainerImpl();
        importer.execute(container.getLoader());

        Assert.assertTrue(container.verify());
    }

    @Test
    public void testTimezone() {
        ImporterGEXF importer = new ImporterGEXF();
        importer.setReader(Utils.getReader("gexf/timezone.gexf"));

        Container container = new ImportContainerImpl();
        importer.execute(container.getLoader());

        ZoneId timeZone = container.getUnloader().getTimeZone();
        Assert.assertEquals(ZoneId.of("America/Los_Angeles"), timeZone);

        double expected = AttributeUtils.parseDateTime("2012-01-12T15:00:00", timeZone);
        Assert.assertTrue(Utils.getNode(container, "0").getTimeSet().contains(expected));
        Assert.assertTrue(Utils.getNode(container, "2").getTimeSet().contains(expected));
        Assert.assertTrue(Utils.getNode(container, "1").getTimeSet()
            .contains(AttributeUtils.parseDateTime("2012-01-12T15:00:00", ZoneOffset.ofHours(3))));
    }

    @Test
    public void testMeta() {
        ImporterGEXF importer = new ImporterGEXF();
        importer.setReader(Utils.getReader("gexf/meta.gexf"));

        Container container = new ImportContainerImpl();
        importer.execute(container.getLoader());

        MetadataDraft meta = container.getUnloader().getMetadata();
        Assert.assertEquals("TITLE", meta.getTitle());
        Assert.assertEquals("DESCRIPTION", meta.getDescription());
    }

    @Test
    public void testDynamicWeight() {
        ImporterGEXF importer = new ImporterGEXF();
        importer.setReader(Utils.getReader("gexf/dynamicedgeweight.gexf"));

        Container container = new ImportContainerImpl();
        importer.execute(container.getLoader());

        EdgeDraft edge = Utils.getEdge(container, "0");
        Assert.assertEquals(new TimestampDoubleMap(new double[] {2004, 2005}, new double[] {1, 2}),
            edge.getValue("weight"));
    }

    @Test
    public void testSlice() {
        ImporterGEXF importer = new ImporterGEXF();
        importer.setReader(Utils.getReader("gexf/slice.gexf"));

        Container container = new ImportContainerImpl();
        importer.execute(container.getLoader());

        Assert.assertEquals(2007, container.getUnloader().getTimestamp(), 0.0);
        Assert.assertTrue(container.getUnloader().getNodeColumn("price").isDynamic());
        Assert.assertTrue(container.getUnloader().getEdgeColumn("weight").isDynamic());

        NodeDraft node = Utils.getNode(container, "1");
        Assert.assertEquals(new TimestampIntegerMap(new double[] {2007}, new int[] {12}), node.getValue("price"));

        EdgeDraft edge = Utils.getEdge(container, "0");
        Assert.assertEquals(new TimestampDoubleMap(new double[] {2007}, new double[] {2}),
            edge.getValue("weight"));
    }

    @Test
    public void testEmptyEdgeEndpoint() {
        ImporterGEXF importer = new ImporterGEXF();
        importer.setReader(Utils.getReader("gexf/emptyedgeendpoint.gexf"));

        Container container = new ImportContainerImpl();
        importer.execute(container.getLoader());

        Utils.assertSameEdges(Utils.toEdgesArray(container), "n0 -> n1");
    }
}
