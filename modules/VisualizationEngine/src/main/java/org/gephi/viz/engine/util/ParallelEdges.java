package org.gephi.viz.engine.util;

import org.gephi.graph.api.Edge;

/**
 * Geometry used to draw the parallel edges between two nodes side by side instead of on top of each other.
 * <p>
 * The parallel edges of a node pair are centered on the line between the two nodes and spaced evenly: the distance
 * between two neighbor edges is always {@link #SPACING_RATIO} times the thickness of the pair's thickest edge, however
 * many edges there are, so they never overlap.
 */
public final class ParallelEdges {

    /**
     * Distance between the center lines of two neighbor parallel edges, as a multiple of the edge thickness. Values
     * above 1 leave a gap between the edges; 1 makes them touch.
     */
    public static final float SPACING_RATIO = 2f;

    private ParallelEdges() {
    }

    /**
     * Gets the edge's position among its parallel edges, centered on 0 and one apart: -1, 0 and 1 for three edges,
     * -0.5 and 0.5 for two. An edge without parallel edges is at 0.
     * <p>
     * The index is in the frame of the edge from the node with the lower store id to the other node, so the position
     * is mirrored for edges that go from the node with the higher store id: edges in either direction between the
     * same nodes then share one row without overlapping. A positive position is on the left of the edge's own source
     * to target direction.
     *
     * @param edge  the edge
     * @param index the edge's rank among the edges between its two nodes, in either direction, ordered as seen from
     *              the node with the lower store id
     * @param count the number of edges between the two nodes, in either direction
     * @return the position
     */
    public static float position(final Edge edge, final int index, final int count) {
        if (count <= 1) {
            return 0f;
        }
        final float position = index - (count - 1) * 0.5f;
        return edge.getSource().getStoreId() > edge.getTarget().getStoreId() ? -position : position;
    }

    /**
     * Gets a key identifying the node pair of an edge, the same for both directions.
     *
     * @param edge the edge
     * @return the node pair key
     */
    public static long nodePairKey(final Edge edge) {
        final int source = edge.getSource().getStoreId();
        final int target = edge.getTarget().getStoreId();
        final int low = Math.min(source, target);
        final int high = Math.max(source, target);
        return ((long) low << 32) | (high & 0xFFFFFFFFL);
    }

    /**
     * Gets the distance from the edge to the line between its nodes centers, in world units.
     *
     * @param position  the edge's position, see {@link #position(Edge, int, int)}
     * @param thickness the thickness of the thickest edge between the two nodes, in world units
     * @return the signed distance, positive on the left of the source to target direction
     */
    public static float offset(final float position, final float thickness) {
        return position * SPACING_RATIO * thickness;
    }

    /**
     * Gets how far along the edge, from a node center, the node border is when the edge is moved away from the
     * center, so the edge can be trimmed to end on the border. An edge further away than the node size misses the
     * node and isn't trimmed.
     *
     * @param size   the node's size (radius)
     * @param offset the edge's distance to the node center, in the same units as {@code size}
     * @return the trimmed size, from 0 to {@code size}
     */
    public static float trimmedSize(final float size, final float offset) {
        return (float) Math.sqrt(Math.max(0f, size * size - offset * offset));
    }

    /**
     * Gets the thickness the edge shaders draw an edge with, in world units.
     *
     * @param edgeScale      the edge scale rendering option
     * @param edgeRescaleMin the minimum rescaled weight, or 1 when weights aren't rescaled
     * @param edgeRescaleMax the maximum rescaled weight, or 1 when weights aren't rescaled
     * @param weight         the edge's weight, or 1 when weights aren't used
     * @param minWeight      the minimum edge weight, or 0 when weights aren't used
     * @param maxWeight      the maximum edge weight, or 1 when weights aren't used
     * @return the thickness
     */
    public static float edgeThickness(final float edgeScale, final float edgeRescaleMin, final float edgeRescaleMax,
                                      final float weight, final float minWeight, final float maxWeight) {
        if (NumberUtils.equalsEpsilon(minWeight, maxWeight, 1e-3f)) {
            return weight * edgeScale;
        }
        final float edgeScaleMin = edgeRescaleMin * edgeScale;
        final float edgeScaleMax = edgeRescaleMax * edgeScale;
        if (edgeScaleMin == edgeScaleMax) {
            return weight * edgeScaleMin;
        }
        final float t = (weight - minWeight) / (maxWeight - minWeight);
        return edgeScaleMin + (edgeScaleMax - edgeScaleMin) * t;
    }
}
