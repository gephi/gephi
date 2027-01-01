package org.gephi.viz.engine.util.structure;

import java.util.Arrays;
import org.gephi.graph.api.Configuration;
import org.gephi.graph.api.Edge;
import org.gephi.graph.api.Graph;
import org.gephi.graph.api.GraphFactory;
import org.gephi.graph.api.GraphModel;
import org.gephi.graph.api.Node;
import org.gephi.viz.engine.status.GraphRenderingOptionsImpl;
import org.gephi.viz.engine.status.GraphSelectionImpl;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

public class EdgesCallbackParallelEdgesTest {

    private static final float EPS = 1e-5f;

    private GraphModel graphModel;
    private GraphFactory factory;
    private Node low;
    private Node high;
    private EdgesCallback callback;

    @Before
    public void setUp() {
        graphModel = GraphModel.Factory.newInstance(Configuration.builder().enableParallelEdgesSameType(true).build());
        factory = graphModel.factory();
        low = factory.newNode("low");
        high = factory.newNode("high");
        graphModel.getGraph().addNode(low);
        graphModel.getGraph().addNode(high);
        Assert.assertTrue(low.getStoreId() < high.getStoreId());
        callback = new EdgesCallback();
    }

    private Edge[] addEdges(Node source, Node target, boolean directed, int count) {
        return addEdges(source, target, directed, count, 1.0);
    }

    private Edge[] addEdges(Node source, Node target, boolean directed, int count, double weight) {
        return addEdges(source, target, directed, count, weight, 0);
    }

    private Edge[] addEdges(Node source, Node target, boolean directed, int count, double weight, int type) {
        Edge[] edges = new Edge[count];
        for (int i = 0; i < count; i++) {
            edges[i] = factory.newEdge(source, target, type, weight, directed);
            graphModel.getGraph().addEdge(edges[i]);
        }
        return edges;
    }

    private void run(Graph graph) {
        callback.start(graph, new GraphRenderingOptionsImpl(), new GraphSelectionImpl());
        for (Edge edge : graph.getEdges()) {
            callback.accept(edge);
        }
        callback.end(graph);
    }

    // Positions seen in the low to high direction, sorted
    private float[] lowToHighPositions(Edge... edges) {
        float[] positions = new float[edges.length];
        for (int i = 0; i < edges.length; i++) {
            float position = callback.getEdgeParallelPositionsArray()[edges[i].getStoreId()];
            positions[i] = edges[i].getSource().getStoreId() < edges[i].getTarget().getStoreId() ? position : -position;
        }
        Arrays.sort(positions);
        return positions;
    }

    private static Edge[] concat(Edge[]... groups) {
        return Arrays.stream(groups).flatMap(Arrays::stream).toArray(Edge[]::new);
    }

    @Test
    public void testSameDirectionEdgesInDirectedGraph() {
        Edge[] edges = addEdges(low, high, true, 3);
        run(graphModel.getDirectedGraphVisible());
        Assert.assertArrayEquals(new float[] {-1f, 0f, 1f}, lowToHighPositions(edges), EPS);
    }

    @Test
    public void testMutualEdgesInDirectedGraphDontOverlap() {
        Edge[] edges = concat(addEdges(low, high, true, 1), addEdges(high, low, true, 1));
        run(graphModel.getDirectedGraphVisible());
        Assert.assertArrayEquals(new float[] {-0.5f, 0.5f}, lowToHighPositions(edges), EPS);
    }

    @Test
    public void testMixedDirectionsInDirectedGraphShareOneRow() {
        Edge[] lowHigh = addEdges(low, high, true, 3);
        Edge[] highLow = addEdges(high, low, true, 2);
        run(graphModel.getDirectedGraphVisible());

        Assert.assertArrayEquals(new float[] {-2f, -1f, 0f, 1f, 2f},
            lowToHighPositions(concat(lowHigh, highLow)), EPS);
        // Each direction keeps its edges together
        Assert.assertArrayEquals(new float[] {-2f, -1f, 0f}, lowToHighPositions(lowHigh), EPS);
        Assert.assertArrayEquals(new float[] {1f, 2f}, lowToHighPositions(highLow), EPS);
    }

    @Test
    public void testMixedGraphWithUndirectedAndDirectedEdges() {
        // An undirected edge can't share its type with directed edges between the same nodes
        final int undirectedType = graphModel.addEdgeType("undirected");
        Edge[] edges = concat(addEdges(low, high, false, 1, 1.0, undirectedType), addEdges(low, high, true, 1),
            addEdges(high, low, true, 2));
        run(graphModel.getGraphVisible());
        Assert.assertArrayEquals(new float[] {-1.5f, -0.5f, 0.5f, 1.5f}, lowToHighPositions(edges), EPS);
    }

    @Test
    public void testBothDirectionsInUndirectedGraph() {
        Edge[] edges = concat(addEdges(low, high, false, 2), addEdges(high, low, false, 2));
        run(graphModel.getUndirectedGraphVisible());
        Assert.assertArrayEquals(new float[] {-1.5f, -0.5f, 0.5f, 1.5f}, lowToHighPositions(edges), EPS);
    }

    @Test
    public void testSingleEdgesAndOtherPairsAreNotMoved() {
        Node other = factory.newNode("other");
        graphModel.getGraph().addNode(other);
        Edge single = addEdges(low, other, true, 1)[0];
        Edge[] pair = concat(addEdges(low, high, true, 1), addEdges(high, low, true, 1));
        run(graphModel.getDirectedGraphVisible());

        Assert.assertEquals(0f, callback.getEdgeParallelPositionsArray()[single.getStoreId()], EPS);
        Assert.assertArrayEquals(new float[] {-0.5f, 0.5f}, lowToHighPositions(pair), EPS);
    }

    @Test
    public void testSelfLoopsAreNotMoved() {
        Edge[] loops = addEdges(low, low, true, 2);
        run(graphModel.getDirectedGraphVisible());
        for (Edge loop : loops) {
            Assert.assertEquals(0f, callback.getEdgeParallelPositionsArray()[loop.getStoreId()], EPS);
        }
    }

    @Test
    public void testThicknessWeightIsMaxOfBothDirections() {
        Edge[] lowHigh = addEdges(low, high, true, 1, 2.0);
        Edge[] highLow = addEdges(high, low, true, 1, 7.0);
        run(graphModel.getDirectedGraphVisible());

        Assert.assertEquals(7f, callback.getEdgeParallelMaxWeightsArray()[lowHigh[0].getStoreId()], EPS);
        Assert.assertEquals(7f, callback.getEdgeParallelMaxWeightsArray()[highLow[0].getStoreId()], EPS);
    }

    @Test
    public void testPositionsAreStableAcrossRuns() {
        Edge[] edges = concat(addEdges(low, high, true, 2), addEdges(high, low, true, 2));
        run(graphModel.getDirectedGraphVisible());
        float[] first = new float[edges.length];
        for (int i = 0; i < edges.length; i++) {
            first[i] = callback.getEdgeParallelPositionsArray()[edges[i].getStoreId()];
        }
        run(graphModel.getDirectedGraphVisible());
        for (int i = 0; i < edges.length; i++) {
            Assert.assertEquals(first[i], callback.getEdgeParallelPositionsArray()[edges[i].getStoreId()], EPS);
        }
    }

    @Test
    public void testRemovingEdgeResetsPositions() {
        Edge[] edges = concat(addEdges(low, high, true, 1), addEdges(high, low, true, 1));
        run(graphModel.getDirectedGraphVisible());
        graphModel.getGraph().removeEdge(edges[1]);
        run(graphModel.getDirectedGraphVisible());
        Assert.assertEquals(0f, callback.getEdgeParallelPositionsArray()[edges[0].getStoreId()], EPS);
    }
}
