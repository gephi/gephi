package org.gephi.viz.engine.jogl.models.edgecircle;

import org.gephi.viz.engine.jogl.util.gl.VertexAttribute;
import org.gephi.viz.engine.util.gl.Constants;

import java.util.List;

public final class CommonEdgeCircleSelfLoop {
    // Attributes 5
    // Index
    // 0: posX
    // 1: posY
    // 2: color
    // 3: size
    // 4: nodeSize
 
    /**
     * Per-edge attributes, in buffer order.
     */
    public static final List<VertexAttribute> ATTRIBUTES = List.of(
            VertexAttribute.floats(Constants.SHADER_POSITION_LOCATION, 2),
            VertexAttribute.packedColor(Constants.SHADER_COLOR_LOCATION),
            VertexAttribute.floats(Constants.SHADER_SIZE_LOCATION, 1),
            VertexAttribute.floats(Constants.SHADER_SELFLOOP_NODE_SIZE_LOCATION, 1)
    );

    /**
     * Size of {@link #ATTRIBUTES} in a float buffer, in floats (a packed color counts as one float).
     */
    public static final int TOTAL_ATTRIBUTES_FLOATS = VertexAttribute.floatCount(ATTRIBUTES);
}
