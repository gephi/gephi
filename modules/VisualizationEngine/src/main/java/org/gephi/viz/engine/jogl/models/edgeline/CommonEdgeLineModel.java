package org.gephi.viz.engine.jogl.models.edgeline;

import java.util.List;
import org.gephi.viz.engine.jogl.util.gl.VertexAttribute;
import org.gephi.viz.engine.util.gl.Constants;

public class CommonEdgeLineModel {

    public static final int POSITION_SOURCE_FLOATS = 2;
    public static final int POSITION_TARGET_FLOATS = 2;
    public static final int COLOR_FLOATS = 1;
    public static final int SOURCE_SIZE_FLOATS = 1;
    public static final int TARGET_SIZE_FLOATS = 1;
    public static final int SIZE_FLOATS = 1;

    public static final int TOTAL_ATTRIBUTES_FLOATS
        = POSITION_SOURCE_FLOATS
        + POSITION_TARGET_FLOATS
        + COLOR_FLOATS
        + SIZE_FLOATS
        + SOURCE_SIZE_FLOATS
        + TARGET_SIZE_FLOATS;

    /**
     * Per-edge attributes, in buffer order, shared by directed and undirected edges.
     * Stride is {@link #TOTAL_ATTRIBUTES_FLOATS} floats.
     */
    public static final List<VertexAttribute> ATTRIBUTES = List.of(
        VertexAttribute.floats(Constants.SHADER_POSITION_LOCATION, POSITION_SOURCE_FLOATS),
        VertexAttribute.floats(Constants.SHADER_POSITION_TARGET_LOCATION, POSITION_TARGET_FLOATS),
        VertexAttribute.floats(Constants.SHADER_SIZE_LOCATION, SIZE_FLOATS),
        VertexAttribute.packedColor(Constants.SHADER_COLOR_LOCATION),
        VertexAttribute.floats(Constants.SHADER_SOURCE_SIZE_LOCATION, SOURCE_SIZE_FLOATS),
        VertexAttribute.floats(Constants.SHADER_TARGET_SIZE_LOCATION, TARGET_SIZE_FLOATS)
    );
}
