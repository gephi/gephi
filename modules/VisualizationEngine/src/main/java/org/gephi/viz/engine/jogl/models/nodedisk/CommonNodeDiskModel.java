package org.gephi.viz.engine.jogl.models.nodedisk;

import org.gephi.viz.engine.jogl.util.gl.VertexAttribute;
import org.gephi.viz.engine.util.gl.Constants;

import java.util.List;

public final class CommonNodeDiskModel {
    public static final String SHADERS_ROOT = Constants.SHADERS_ROOT + "node";

    /**
     * Per-node attributes, in buffer order.
     */
    public static final List<VertexAttribute> ATTRIBUTES = List.of(
            VertexAttribute.floats(Constants.SHADER_POSITION_LOCATION, 2),
            VertexAttribute.packedColor(Constants.SHADER_COLOR_LOCATION),
            VertexAttribute.floats(Constants.SHADER_SIZE_LOCATION, 1)
    );

    /**
     * Size of {@link #ATTRIBUTES} in a float buffer, in floats (a packed color counts as one float).
     */
    public static final int TOTAL_ATTRIBUTES_FLOATS = VertexAttribute.floatCount(ATTRIBUTES);
}
