package org.gephi.viz.engine.util;

import java.util.Arrays;
import org.gephi.graph.api.Configuration;
import org.gephi.graph.api.Edge;
import org.gephi.graph.api.Graph;
import org.gephi.graph.api.GraphFactory;
import org.gephi.graph.api.GraphModel;
import org.gephi.graph.api.Node;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

public class ParallelEdgesTest {

    private static final float EPS = 1e-5f;

    private GraphModel graphModel;
    private GraphFactory factory;
    private Node low;
    private Node high;

    @Before
    public void setUp() {
        graphModel = GraphModel.Factory.newInstance(Configuration.builder().enableParallelEdgesSameType(true).build());
        factory = graphModel.factory();
        low = factory.newNode("low");
        high = factory.newNode("high");
        graphModel.getDirectedGraph().addNode(low);
        graphModel.getDirectedGraph().addNode(high);
        Assert.assertTrue(low.getStoreId() < high.getStoreId());
    }

    private Edge[] addEdges(Node source, Node target, boolean directed, int count) {
        Edge[] edges = new Edge[count];
        for (int i = 0; i < count; i++) {
            edges[i] = factory.newEdge(source, target, 0, 1.0, directed);
            graphModel.getGraph().addEdge(edges[i]);
        }
        return edges;
    }

    private static float position(Graph graph, Edge edge) {
        return ParallelEdges.position(edge, graph.getParallelEdgeIndex(edge), graph.getParallelEdgeCount(edge));
    }

    // Positions seen in the low to high direction, sorted
    private float[] lowToHighPositions(Graph graph, Edge... edges) {
        float[] positions = new float[edges.length];
        for (int i = 0; i < edges.length; i++) {
            float position = position(graph, edges[i]);
            positions[i] = edges[i].getSource() == low ? position : -position;
        }
        Arrays.sort(positions);
        return positions;
    }

    @Test
    public void testSingleEdgeIsNotMoved() {
        Edge edge = addEdges(low, high, true, 1)[0];
        Assert.assertEquals(0f, position(graphModel.getDirectedGraph(), edge), EPS);
    }

    @Test
    public void testSelfLoopIsNotMoved() {
        Edge loop = addEdges(low, low, true, 1)[0];
        Assert.assertEquals(0f, ParallelEdges.position(loop, 0, 1), EPS);
    }

    @Test
    public void testPositionsAreCenteredAndOneApart() {
        Graph graph = graphModel.getDirectedGraph();
        Edge[] edges = addEdges(low, high, true, 3);
        Assert.assertArrayEquals(new float[] {-1f, 0f, 1f}, lowToHighPositions(graph, edges), EPS);
    }

    @Test
    public void testNeighborEdgesAreAlwaysOneStepApart() {
        final float thickness = 2.5f;
        final float step = ParallelEdges.SPACING_RATIO * thickness;
        for (int count : new int[] {2, 3, 6, 10}) {
            setUp();
            Graph graph = graphModel.getDirectedGraph();
            float[] positions = lowToHighPositions(graph, addEdges(low, high, true, count));

            float sum = 0f;
            for (int i = 0; i < positions.length; i++) {
                sum += positions[i];
                if (i > 0) {
                    float gap = ParallelEdges.offset(positions[i], thickness)
                        - ParallelEdges.offset(positions[i - 1], thickness);
                    Assert.assertEquals("count " + count, step, gap, EPS);
                    // Edges don't overlap when the step is at least one thickness
                    Assert.assertTrue(gap >= thickness);
                }
            }
            Assert.assertEquals("centered, count " + count, 0f, sum, EPS);
        }
    }

    @Test
    public void testPositionsAreMirroredFromHigherStoreIdSource() {
        Graph graph = graphModel.getDirectedGraph();
        Edge[] edges = addEdges(high, low, true, 2);
        Assert.assertEquals(0.5f, position(graph, edges[0]), EPS);
        Assert.assertEquals(-0.5f, position(graph, edges[1]), EPS);
    }

    @Test
    public void testEdgesInBothDirectionsShareOneRowInUndirectedGraph() {
        Edge[] lowHigh = addEdges(low, high, false, 2);
        Edge[] highLow = addEdges(high, low, false, 2);
        Graph graph = graphModel.getUndirectedGraph();

        Assert.assertArrayEquals(new float[] {-1.5f, -0.5f, 0.5f, 1.5f},
            lowToHighPositions(graph, lowHigh[0], lowHigh[1], highLow[0], highLow[1]), EPS);
    }

    @Test
    public void testNodePairKeyIgnoresDirection() {
        Edge lowHigh = addEdges(low, high, true, 1)[0];
        Edge highLow = addEdges(high, low, true, 1)[0];
        Assert.assertEquals(ParallelEdges.nodePairKey(lowHigh), ParallelEdges.nodePairKey(highLow));

        Node other = factory.newNode("other");
        graphModel.getGraph().addNode(other);
        Edge lowOther = factory.newEdge(low, other, 0, 1.0, true);
        graphModel.getGraph().addEdge(lowOther);
        Assert.assertNotEquals(ParallelEdges.nodePairKey(lowHigh), ParallelEdges.nodePairKey(lowOther));
    }

    @Test
    public void testOffsetIsIndependentOfCount() {
        // The outermost edge of 3 and of 5 edges isn't at the same place, but neighbors are one step apart in both
        Assert.assertEquals(ParallelEdges.SPACING_RATIO * 2f, ParallelEdges.offset(1f, 2f), EPS);
        Assert.assertEquals(ParallelEdges.SPACING_RATIO * 4f, ParallelEdges.offset(2f, 2f), EPS);
        Assert.assertEquals(0f, ParallelEdges.offset(0f, 2f), EPS);
    }

    @Test
    public void testEdgeThicknessMatchesShader() {
        // Equal min and max weights: weight times scale
        Assert.assertEquals(6f, ParallelEdges.edgeThickness(2f, 1f, 1f, 3f, 5f, 5f), EPS);
        // No rescaling: min and max scales are equal
        Assert.assertEquals(6f, ParallelEdges.edgeThickness(2f, 1f, 1f, 3f, 0f, 10f), EPS);
        // Rescaling: halfway between the rescaled min and max
        Assert.assertEquals(2f * 1.5f, ParallelEdges.edgeThickness(2f, 1f, 2f, 5f, 0f, 10f), EPS);
    }

    @Test
    public void testTrimmedSizeEndsOnNodeBorder() {
        Assert.assertEquals(5f, ParallelEdges.trimmedSize(5f, 0f), EPS);
        // 3-4-5 triangle: an edge 3 away from the center crosses a radius 5 border 4 along the edge
        Assert.assertEquals(4f, ParallelEdges.trimmedSize(5f, 3f), EPS);
        Assert.assertEquals(4f, ParallelEdges.trimmedSize(5f, -3f), EPS);
        Assert.assertEquals(0f, ParallelEdges.trimmedSize(5f, 6f), EPS);
    }
}
