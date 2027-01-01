package org.gephi.viz.engine.jogl.models.edgecircle;

import java.util.List;
import org.gephi.viz.engine.jogl.util.gl.VertexAttribute;
import org.gephi.viz.engine.util.gl.Constants;

public final class CommonEdgeCircleSelfLoop {
    // Attributes 5
    // Index
    // 0: posX
    // 1: posY
    // 2: color
    // 3: size
    // 4: nodeSize
    public static final int VERTEX_FLOATS = 2;
    public static final int POSITION_FLOATS = 2;
    public static final int COLOR_FLOATS = 1;
    public static final int SIZE_FLOATS = 1;
    public static final int NODE_SIZE_FLOATS = 1;

    public static final int TOTAL_ATTRIBUTES_FLOATS
        = POSITION_FLOATS
        + COLOR_FLOATS
        + SIZE_FLOATS
        + NODE_SIZE_FLOATS;

    /**
     * Per-edge attributes, in buffer order. Stride is {@link #TOTAL_ATTRIBUTES_FLOATS} floats.
     */
    public static final List<VertexAttribute> ATTRIBUTES = List.of(
        VertexAttribute.floats(Constants.SHADER_POSITION_LOCATION, POSITION_FLOATS),
        VertexAttribute.packedColor(Constants.SHADER_COLOR_LOCATION),
        VertexAttribute.floats(Constants.SHADER_SIZE_LOCATION, SIZE_FLOATS),
        VertexAttribute.floats(Constants.SHADER_SELFLOOP_NODE_SIZE_LOCATION, NODE_SIZE_FLOATS)
    );
}
