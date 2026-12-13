package org.gephi.filters;

import org.gephi.filters.api.Range;
import org.gephi.filters.plugin.attribute.AttributeRangeBuilder.AttributeRangeFilter;
import org.gephi.graph.GraphGenerator;
import org.gephi.graph.api.Column;
import org.gephi.graph.api.Graph;
import org.gephi.graph.api.GraphModel;
import org.gephi.graph.api.Node;
import org.junit.Assert;
import org.junit.Test;

public class FilterProcessorTest {

    @Test
    public void testInitRangeFilterWithIncompatiblePreviousRangeType() {
        GraphModel graphModel = GraphGenerator.build().generateTinyGraph().addIntNodeColumn().getGraph().getModel();
        Column column = graphModel.getNodeTable().getColumn(GraphGenerator.INT_COLUMN);
        Graph graph = graphModel.getGraph();
        AttributeRangeFilter.Node filter = new AttributeRangeFilter.Node(column);

        //Simulate a range restored from a project file whose bound type (Long) no longer
        //matches the live column type (Integer), e.g. a file saved by an older Gephi version
        filter.getRangeProperty().setValue(new Range(0L, 100L));

        new FilterProcessor().init(filter, graph);
    }

    @Test
    public void testNaNValueIsNotTheRangeMaximum() {
        GraphModel graphModel = GraphModel.Factory.newInstance();
        Column column = graphModel.getNodeTable().addColumn("ratio", Double.class);
        Graph graph = graphModel.getGraph();
        Node one = addNode(graph, "one", column, 1.0);
        Node nan = addNode(graph, "nan", column, Double.NaN);
        Node three = addNode(graph, "three", column, 3.0);
        AttributeRangeFilter.Node filter = new AttributeRangeFilter.Node(column);

        new FilterProcessor().init(filter, graph);

        Range range = filter.getRange();
        Assert.assertEquals(1.0, range.getMinimum());
        Assert.assertEquals(3.0, range.getMaximum());
        Assert.assertEquals(3.0, range.getUpperBound());
        Assert.assertTrue(filter.evaluate(graph, one));
        Assert.assertTrue(filter.evaluate(graph, three));
        Assert.assertFalse(filter.evaluate(graph, nan));
    }

    @Test
    public void testFloatNaNValueIsNotTheRangeMaximum() {
        GraphModel graphModel = GraphModel.Factory.newInstance();
        Column column = graphModel.getNodeTable().addColumn("ratio", Float.class);
        Graph graph = graphModel.getGraph();
        addNode(graph, "nan", column, Float.NaN);
        addNode(graph, "one", column, 1f);
        addNode(graph, "three", column, 3f);
        AttributeRangeFilter.Node filter = new AttributeRangeFilter.Node(column);

        new FilterProcessor().init(filter, graph);

        Assert.assertEquals(1f, filter.getRange().getMinimum());
        Assert.assertEquals(3f, filter.getRange().getMaximum());
    }

    @Test
    public void testColumnOfOnlyNaNStillGetsARange() {
        GraphModel graphModel = GraphModel.Factory.newInstance();
        Column column = graphModel.getNodeTable().addColumn("ratio", Double.class);
        Graph graph = graphModel.getGraph();
        Node nan = addNode(graph, "nan", column, Double.NaN);
        AttributeRangeFilter.Node filter = new AttributeRangeFilter.Node(column);

        new FilterProcessor().init(filter, graph);

        Assert.assertNotNull(filter.getRange());
        Assert.assertTrue(filter.evaluate(graph, nan));
    }

    private static Node addNode(Graph graph, String id, Column column, Object value) {
        Node node = graph.getModel().factory().newNode(id);
        node.setAttribute(column, value);
        graph.addNode(node);
        return node;
    }
}
