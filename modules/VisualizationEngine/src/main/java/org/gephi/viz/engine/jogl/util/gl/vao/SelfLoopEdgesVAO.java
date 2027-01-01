package org.gephi.viz.engine.jogl.util.gl.vao;

import com.jogamp.opengl.GL3ES3;
import org.gephi.viz.engine.jogl.models.edgecircle.CommonEdgeCircleSelfLoop;
import org.gephi.viz.engine.jogl.util.gl.GLBuffer;
import org.gephi.viz.engine.jogl.util.gl.GLVertexArrayObject;
import org.gephi.viz.engine.util.gl.OpenGLOptions;

import static com.jogamp.opengl.GL.GL_FLOAT;
import static com.jogamp.opengl.GL.GL_UNSIGNED_BYTE;
import static org.gephi.viz.engine.util.gl.Constants.*;

/**
 * Vertex array object for self-loop edges (circles).
 * <p>
 * Binds the self-loop circle mesh vertex buffer and the per-edge attributes buffer
 * (position, color, size, node size), as instanced attributes when instanced rendering is used.
 */
public class SelfLoopEdgesVAO extends GLVertexArrayObject {

    private static final int ATTRIBS_STRIDE = CommonEdgeCircleSelfLoop.TOTAL_ATTRIBUTES_FLOATS;

    private final GLBuffer vertexBuffer;
    private final GLBuffer attributesBuffer;
    private final boolean instanced;

    public SelfLoopEdgesVAO(OpenGLOptions openGLOptions, final GLBuffer vertexBuffer,
                            final GLBuffer attributesBuffer, final boolean instanced) {
        super(openGLOptions);
        this.vertexBuffer = vertexBuffer;
        this.attributesBuffer = attributesBuffer;
        this.instanced = instanced;
    }

    @Override
    protected void configure(GL3ES3 gl) {
        vertexBuffer.bind(gl);
        {
            gl.glVertexAttribPointer(SHADER_VERT_LOCATION, CommonEdgeCircleSelfLoop.VERTEX_FLOATS, GL_FLOAT,
                    false,
                    0, 0);
        }
        vertexBuffer.unbind(gl);

        attributesBuffer.bind(gl);
        {
            final int stride = ATTRIBS_STRIDE * Float.BYTES;
            int offset = 0;
            gl.glVertexAttribPointer(SHADER_POSITION_LOCATION, CommonEdgeCircleSelfLoop.POSITION_FLOATS,
                    GL_FLOAT, false,
                    stride, offset);
            offset += CommonEdgeCircleSelfLoop.POSITION_FLOATS * Float.BYTES;

            gl.glVertexAttribPointer(SHADER_COLOR_LOCATION,
                    CommonEdgeCircleSelfLoop.COLOR_FLOATS * Float.BYTES,
                    GL_UNSIGNED_BYTE,
                    false, stride, offset);
            offset += CommonEdgeCircleSelfLoop.COLOR_FLOATS * Float.BYTES;

            gl.glVertexAttribPointer(SHADER_SIZE_LOCATION, CommonEdgeCircleSelfLoop.SIZE_FLOATS, GL_FLOAT,
                    false, stride,
                    offset);
            offset += CommonEdgeCircleSelfLoop.SIZE_FLOATS * Float.BYTES;

            gl.glVertexAttribPointer(SHADER_SELFLOOP_NODE_SIZE_LOCATION,
                    CommonEdgeCircleSelfLoop.NODE_SIZE_FLOATS, GL_FLOAT, false, stride, offset);
        }
        attributesBuffer.unbind(gl);
    }

    @Override
    protected int[] getUsedAttributeLocations() {
        return new int[]{
                SHADER_VERT_LOCATION,
                SHADER_POSITION_LOCATION,
                SHADER_COLOR_LOCATION,
                SHADER_SIZE_LOCATION,
                SHADER_SELFLOOP_NODE_SIZE_LOCATION
        };
    }

    @Override
    protected int[] getInstancedAttributeLocations() {
        if (instanced) {
            return new int[]{
                    SHADER_POSITION_LOCATION,
                    SHADER_COLOR_LOCATION,
                    SHADER_SIZE_LOCATION,
                    SHADER_SELFLOOP_NODE_SIZE_LOCATION
            };
        } else {
            return null;
        }
    }
}
