package org.gephi.viz.engine.jogl.util.gl.vao;

import com.jogamp.opengl.GL3ES3;
import org.gephi.viz.engine.jogl.models.nodedisk.CommonNodeDiskModel;
import org.gephi.viz.engine.jogl.util.gl.GLBuffer;
import org.gephi.viz.engine.jogl.util.gl.GLVertexArrayObject;
import org.gephi.viz.engine.util.gl.OpenGLOptions;

import static com.jogamp.opengl.GL.GL_FLOAT;
import static com.jogamp.opengl.GL.GL_UNSIGNED_BYTE;
import static org.gephi.viz.engine.util.gl.Constants.*;

/**
 * Vertex array object for node disks.
 * <p>
 * Binds the circle mesh vertex buffer and, with instanced rendering, the per-node attributes buffer
 * (position, color, size) as instanced attributes.
 */
public class NodesVAO extends GLVertexArrayObject {

    private static final int ATTRIBS_STRIDE = CommonNodeDiskModel.TOTAL_ATTRIBUTES_FLOATS;

    private final GLBuffer vertexBuffer;
    private final GLBuffer attributesBuffer;
    private final boolean instancedRendering;

    public NodesVAO(OpenGLOptions openGLOptions, final GLBuffer vertexBuffer,
                    final GLBuffer attributesBuffer, final boolean instancedRendering) {
        super(openGLOptions);
        this.vertexBuffer = vertexBuffer;
        this.attributesBuffer = attributesBuffer;
        this.instancedRendering = instancedRendering;
    }

    @Override
    protected void configure(GL3ES3 gl) {
        vertexBuffer.bind(gl);
        {
            gl.glVertexAttribPointer(SHADER_VERT_LOCATION, CommonNodeDiskModel.VERTEX_FLOATS, GL_FLOAT, false,
                    0, 0);
        }
        vertexBuffer.unbind(gl);

        if (instancedRendering) {
            attributesBuffer.bind(gl);
            {
                final int stride = ATTRIBS_STRIDE * Float.BYTES;
                int offset = 0;

                gl.glVertexAttribPointer(SHADER_POSITION_LOCATION, CommonNodeDiskModel.POSITION_FLOATS,
                        GL_FLOAT, false,
                        stride, offset);
                offset += CommonNodeDiskModel.POSITION_FLOATS * Float.BYTES;

                gl.glVertexAttribPointer(SHADER_COLOR_LOCATION, CommonNodeDiskModel.COLOR_FLOATS * Float.BYTES,
                        GL_UNSIGNED_BYTE, false, stride, offset);
                offset += CommonNodeDiskModel.COLOR_FLOATS * Float.BYTES;

                gl.glVertexAttribPointer(SHADER_SIZE_LOCATION, CommonNodeDiskModel.SIZE_FLOATS, GL_FLOAT,
                        false, stride,
                        offset);
            }
            attributesBuffer.unbind(gl);
        }
    }

    @Override
    protected int[] getUsedAttributeLocations() {
        if (instancedRendering) {
            return new int[]{
                    SHADER_VERT_LOCATION,
                    SHADER_POSITION_LOCATION,
                    SHADER_COLOR_LOCATION,
                    SHADER_SIZE_LOCATION
            };
        } else {
            return new int[]{
                    SHADER_VERT_LOCATION
            };
        }
    }

    @Override
    protected int[] getInstancedAttributeLocations() {
        if (instancedRendering) {
            return new int[]{
                    SHADER_POSITION_LOCATION,
                    SHADER_COLOR_LOCATION,
                    SHADER_SIZE_LOCATION
            };
        } else {
            return null;
        }
    }
}
