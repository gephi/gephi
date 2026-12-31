package org.gephi.viz.engine.util.structure;

import static org.gephi.viz.engine.util.ArrayUtils.getNextPowerOf2;

import it.unimi.dsi.fastutil.ints.IntArrays;
import java.util.Arrays;
import java.util.BitSet;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.gephi.graph.api.Column;
import org.gephi.graph.api.ColumnIndex;
import org.gephi.graph.api.Edge;
import org.gephi.graph.api.Graph;
import org.gephi.graph.api.GraphView;
import org.gephi.graph.api.Rect2D;
import org.gephi.viz.engine.VizEngine;
import org.gephi.viz.engine.spi.ElementsCallback;
import org.gephi.viz.engine.status.GraphRenderingOptions;
import org.gephi.viz.engine.status.GraphSelection;
import org.gephi.viz.engine.status.GraphSelectionImpl;
import org.gephi.viz.engine.structure.GraphIndex;
import org.gephi.viz.engine.util.ParallelEdges;
import org.gephi.viz.engine.util.text.TextLabelBuilder;

/**
 *
 * @author Eduardo Ramos
 */
public class EdgesCallback implements ElementsCallback<Edge> {

    private int edgeWeightVersion = -1;
    private float minWeight = 0f;
    private float maxWeight = 1f;
    private Edge[] edgesArray = new Edge[0];
    private float[] edgeWeightsArray = new float[0];
    private float[] edgeParallelPositionsArray = new float[0];
    private float[] edgeParallelMaxWeightsArray = new float[0];
    // Edges that may have parallel edges and their parallel edge index, by store id, while computing positions
    private int[] parallelCandidates = new int[0];
    private int[] parallelIndexArray = new int[0];
    private GraphView graphView;
    private Column[] edgeLabelColumns;
    private String[] edgeLabelsArray = new String[0];
    private boolean hasSelection = false;
    private BitSet selectedBitSet = new BitSet();
    private boolean hasLabels = false;
    private boolean hideNonSelectedLabels = false;
    private int maxIndex = 0;
    private int edgeCount = 0;
    private boolean directed = false;
    private boolean undirected = false;
    private boolean hasSelfLoop = false;

    @Override
    public boolean run(GraphIndex graphIndex, GraphRenderingOptions renderingOptions, Rect2D viewBoundaries) {
        if (!renderingOptions.isShowEdges()) {
            return true;
        }
        return graphIndex.getVisibleEdges(this, renderingOptions, viewBoundaries);
    }

    @Override
    public void start(Graph graph, GraphRenderingOptions graphRenderingOptions, GraphSelection graphSelection) {
        directed = graph.isDirected();
        undirected = graph.isUndirected();
        Arrays.fill(edgesArray, null);
        edgesArray = ensureEdgesArraySize(edgesArray, graph.getModel().getMaxEdgeStoreId() + 1);
        edgeWeightsArray = ensureEdgeWeightArraySize(edgeWeightsArray, graph.getModel().getMaxEdgeStoreId() + 1);
        edgeParallelPositionsArray =
            ensureEdgeWeightArraySize(edgeParallelPositionsArray, graph.getModel().getMaxEdgeStoreId() + 1);
        edgeParallelMaxWeightsArray =
            ensureEdgeWeightArraySize(edgeParallelMaxWeightsArray, graph.getModel().getMaxEdgeStoreId() + 1);
        parallelCandidates = ensureIntArraySize(parallelCandidates, graph.getModel().getMaxEdgeStoreId() + 1);
        parallelIndexArray = ensureIntArraySize(parallelIndexArray, graph.getModel().getMaxEdgeStoreId() + 1);
        maxIndex = 0;
        edgeCount = 0;
        hasSelfLoop = false;

        hasSelection = graphSelection.someNodesOrEdgesSelection();
        if (hasSelection) {
            BitSet sourceBitSet = ((GraphSelectionImpl) graphSelection).getEdges();
            selectedBitSet.clear();
            selectedBitSet.or(sourceBitSet);
        }

        hideNonSelectedLabels = graphRenderingOptions.isHideNonSelectedEdgeLabels();
        hasLabels = graphRenderingOptions.isShowEdgeLabels() && !(hideNonSelectedLabels && !hasSelection);
        if (hasLabels) {
            edgeLabelsArray = ensureEdgesLabelsArraySize(edgeLabelsArray, graph.getModel().getMaxEdgeStoreId() + 1);
            graphView = graph.getView();
            edgeLabelColumns = graphRenderingOptions.getEdgeLabelColumns();
        }
    }

    @Override
    public void accept(Edge edge) {
        int storeId = edge.getStoreId();
        if (storeId > maxIndex) {
            maxIndex = storeId;
        }
        edgesArray[storeId] = edge;

        if (!hasSelfLoop && edge.isSelfLoop()) {
            hasSelfLoop = true;
        }

        if (hasLabels && edge.getTextProperties().isVisible() && (!hideNonSelectedLabels || isSelected(storeId))) {
            edgeLabelsArray[storeId] = TextLabelBuilder.buildText(edge, graphView, edgeLabelColumns);
        } else if (hasLabels) {
            edgeLabelsArray[storeId] = null;
        }
    }

    @Override
    public void end(Graph graph) {
        // Refresh min/max edge weight (if needed)
        Column weightCol = graph.getModel().getEdgeTable().getColumn(3); //Weight column
        ColumnIndex edgeWeightIndex = graph.getModel().getEdgeIndex().getColumnIndex(weightCol);
        if (edgeWeightIndex.getVersion() != edgeWeightVersion) {
            edgeWeightVersion = edgeWeightIndex.getVersion();
            Number minValue = edgeWeightIndex.getMinValue();
            Number maxValue = edgeWeightIndex.getMaxValue();
            minWeight = minValue != null ? minValue.floatValue() : 0f;
            maxWeight = maxValue != null ? maxValue.floatValue() : 1f;
        }

        // Get actual edge weights and parallel edge candidates
        // And count non-null edges
        // In an undirected graph, the parallel edges of a node pair go both ways. In a directed or mixed graph, they
        // only go one way, so edges going the other way are added to put both directions in one row
        final boolean undirectedGraph = graph.isUndirected();
        int candidateCount = 0;
        for (int i = 0; i <= maxIndex; i++) {
            Edge edge = edgesArray[i];
            if (edge != null) {
                edgeCount++;
                edgeWeightsArray[i] = (float) edge.getWeight(graph.getView());
                edgeParallelPositionsArray[i] = 0f;

                if (!edge.isSelfLoop() && (graph.getParallelEdgeCount(edge) > 1
                    || (!undirectedGraph && graph.isAdjacent(edge.getTarget(), edge.getSource())))) {
                    parallelIndexArray[i] = graph.getParallelEdgeIndex(edge);
                    parallelCandidates[candidateCount++] = i;
                }
            }
        }

        if (candidateCount > 1) {
            computeParallelPositions(candidateCount, undirectedGraph);
        }
    }

    /**
     * Spreads the parallel edges of each node pair evenly in one row, whatever their direction, and spaces them by
     * the pair's thickest edge, so edges of different weights can't overlap.
     */
    private void computeParallelPositions(final int candidateCount, final boolean undirectedGraph) {
        // Group by node pair. In an undirected graph the parallel edge index already orders both directions.
        // Otherwise, edges from the node with the lower store id come first, each direction by its index
        IntArrays.quickSort(parallelCandidates, 0, candidateCount, (a, b) -> {
            final Edge edgeA = edgesArray[a];
            final Edge edgeB = edgesArray[b];
            int cmp = Long.compare(ParallelEdges.nodePairKey(edgeA), ParallelEdges.nodePairKey(edgeB));
            if (cmp == 0 && !undirectedGraph) {
                cmp = Boolean.compare(isFromHigherStoreId(edgeA), isFromHigherStoreId(edgeB));
            }
            if (cmp == 0) {
                cmp = Integer.compare(parallelIndexArray[a], parallelIndexArray[b]);
            }
            return cmp != 0 ? cmp : Integer.compare(a, b);
        });

        int runStart = 0;
        while (runStart < candidateCount) {
            final long key = ParallelEdges.nodePairKey(edgesArray[parallelCandidates[runStart]]);
            float runMaxWeight = edgeWeightsArray[parallelCandidates[runStart]];
            int runEnd = runStart + 1;
            while (runEnd < candidateCount && ParallelEdges.nodePairKey(edgesArray[parallelCandidates[runEnd]]) == key) {
                runMaxWeight = Math.max(runMaxWeight, edgeWeightsArray[parallelCandidates[runEnd]]);
                runEnd++;
            }

            final int runCount = runEnd - runStart;
            if (runCount > 1) {
                for (int r = 0; r < runCount; r++) {
                    final int storeId = parallelCandidates[runStart + r];
                    edgeParallelPositionsArray[storeId] = ParallelEdges.position(edgesArray[storeId], r, runCount);
                    edgeParallelMaxWeightsArray[storeId] = runMaxWeight;
                }
            }
            runStart = runEnd;
        }
    }

    private static boolean isFromHigherStoreId(final Edge edge) {
        return edge.getSource().getStoreId() > edge.getTarget().getStoreId();
    }

    @Override
    public void reset() {
        edgesArray = new Edge[0];
        edgeWeightsArray = new float[0];
        edgeParallelPositionsArray = new float[0];
        edgeParallelMaxWeightsArray = new float[0];
        parallelCandidates = new int[0];
        parallelIndexArray = new int[0];
        maxIndex = 0;
        edgeCount = 0;
        directed = false;
        undirected = false;
        hasSelfLoop = false;
        hasSelection = false;
        hideNonSelectedLabels = false;
        selectedBitSet = new BitSet();
        edgeLabelColumns = null;
        edgeLabelsArray = new String[0];
        hasLabels = false;
    }

    public Edge[] getEdgesArray() {
        return edgesArray;
    }

    public float[] getEdgeWeightsArray() {
        return edgeWeightsArray;
    }

    /**
     * Gets the position of each edge among its parallel edges, by edge store id, or 0 when the edge has no parallel
     * edge.
     *
     * @return the parallel edge positions
     * @see ParallelEdges#position(Edge, int, int)
     */
    public float[] getEdgeParallelPositionsArray() {
        return edgeParallelPositionsArray;
    }

    /**
     * Gets the largest weight among the parallel edges of each edge's node pair, by edge store id. Only set for
     * edges with parallel edges.
     *
     * @return the parallel edges maximum weights
     */
    public float[] getEdgeParallelMaxWeightsArray() {
        return edgeParallelMaxWeightsArray;
    }

    public String[] getEdgeLabelsArray() {
        return edgeLabelsArray;
    }

    public int getMaxIndex() {
        return maxIndex;
    }

    public int getCount() {
        return edgeCount;
    }

    public float getMinWeight() {
        return minWeight;
    }

    public float getMaxWeight() {
        return maxWeight;
    }

    public boolean isDirected() {
        return directed;
    }

    public boolean isUndirected() {
        return undirected;
    }

    public boolean hasSelfLoop() {
        return hasSelfLoop;
    }

    public boolean isSelected(int edgeStoreId) {
        return hasSelection && selectedBitSet.get(edgeStoreId);
    }

    public boolean hasSelection() {
        return hasSelection;
    }

    protected Edge[] ensureEdgesArraySize(Edge[] array, int size) {
        if (size > array.length) {
            int newSize = getNextPowerOf2(size);
            Logger.getLogger(VizEngine.class.getSimpleName()).log(
                Level.FINE, "Growing edge vector from " + array.length + " to " + newSize + " elements");

            final Edge[] newVector = new Edge[newSize];
            System.arraycopy(array, 0, newVector, 0, array.length);

            return newVector;
        } else {
            return array;
        }
    }

    protected int[] ensureIntArraySize(int[] array, int size) {
        if (size > array.length) {
            return new int[getNextPowerOf2(size)];
        }
        return array;
    }

    protected float[] ensureEdgeWeightArraySize(float[] array, int size) {
        if (size > array.length) {
            int newSize = getNextPowerOf2(size);

            final float[] newVector = new float[newSize];
            System.arraycopy(array, 0, newVector, 0, array.length);

            return newVector;
        } else {
            return array;
        }
    }

    protected String[] ensureEdgesLabelsArraySize(String[] array, int size) {
        if (size > array.length) {
            int newSize = getNextPowerOf2(size);

            final String[] newVector = new String[newSize];
            System.arraycopy(array, 0, newVector, 0, array.length);

            return newVector;
        } else {
            return array;
        }
    }
}
