package org.gephi.viz.engine.jogl.util.gl;

import com.jogamp.opengl.GL;
import org.gephi.viz.engine.jogl.models.edgecircle.CommonEdgeCircleSelfLoop;
import org.gephi.viz.engine.jogl.models.edgeline.CommonEdgeLineModel;
import org.gephi.viz.engine.jogl.models.nodedisk.CommonNodeDiskModel;
import org.junit.Assert;
import org.junit.Test;

import java.util.List;

import static org.gephi.viz.engine.util.gl.Constants.*;

public class VertexLayoutTest {

    // Bindings only touch the buffer during GL calls, so an unallocated buffer id is enough here
    private static final GLBuffer BUFFER = new GLBufferMutable(0, GLBufferMutable.GL_BUFFER_TYPE_ARRAY);

    /**
     * The CPU side fills attribute buffers at fixed float offsets, so these sizes must not change silently.
     */
    @Test
    public void testModelAttributeSizes() {
        Assert.assertEquals(4, CommonNodeDiskModel.TOTAL_ATTRIBUTES_FLOATS);
        Assert.assertEquals(8, CommonEdgeLineModel.TOTAL_ATTRIBUTES_FLOATS);
        Assert.assertEquals(5, CommonEdgeCircleSelfLoop.TOTAL_ATTRIBUTES_FLOATS);
    }

    @Test
    public void testStrideMatchesFloatCount() {
        assertStride(CommonNodeDiskModel.ATTRIBUTES, CommonNodeDiskModel.TOTAL_ATTRIBUTES_FLOATS);
        assertStride(CommonEdgeLineModel.ATTRIBUTES, CommonEdgeLineModel.TOTAL_ATTRIBUTES_FLOATS);
        assertStride(CommonEdgeCircleSelfLoop.ATTRIBUTES, CommonEdgeCircleSelfLoop.TOTAL_ATTRIBUTES_FLOATS);
    }

    @Test(expected = IllegalArgumentException.class)
    public void testFloatCountRejectsPartialFloat() {
        VertexAttribute.floatCount(List.of(new VertexAttribute(SHADER_COLOR_LOCATION, 3, GL.GL_UNSIGNED_BYTE)));
    }

    @Test
    public void testPackedColorTakesOneFloat() {
        final VertexAttribute color = VertexAttribute.packedColor(SHADER_COLOR_LOCATION);
        Assert.assertEquals(4, color.components());
        Assert.assertEquals(GL.GL_UNSIGNED_BYTE, color.glType());
        Assert.assertEquals(Float.BYTES, color.byteSize());
    }

    @Test
    public void testUsedAndInstancedLocations() {
        final VertexBufferBinding mesh = VertexBufferBinding.perVertex(BUFFER,
                VertexAttribute.floats(SHADER_VERT_LOCATION, 2));
        final VertexBufferBinding nodes = VertexBufferBinding.perInstance(BUFFER, CommonNodeDiskModel.ATTRIBUTES);

        Assert.assertArrayEquals(
                new int[]{SHADER_VERT_LOCATION, SHADER_POSITION_LOCATION, SHADER_COLOR_LOCATION, SHADER_SIZE_LOCATION},
                GLVertexArrayObject.usedAttributeLocations(mesh, nodes));
        Assert.assertArrayEquals(
                new int[]{SHADER_POSITION_LOCATION, SHADER_COLOR_LOCATION, SHADER_SIZE_LOCATION},
                GLVertexArrayObject.instancedAttributeLocations(mesh, nodes));
    }

    @Test
    public void testMeshOnlyHasNoInstancedLocations() {
        final VertexBufferBinding mesh = VertexBufferBinding.perVertex(BUFFER,
                VertexAttribute.floats(SHADER_VERT_LOCATION, 2));

        Assert.assertArrayEquals(new int[]{SHADER_VERT_LOCATION}, GLVertexArrayObject.usedAttributeLocations(mesh));
        Assert.assertArrayEquals(new int[0], GLVertexArrayObject.instancedAttributeLocations(mesh));
        Assert.assertEquals(2 * Float.BYTES, mesh.stride());
    }

    @Test
    public void testPerVertexAttributesAreNotInstanced() {
        final VertexBufferBinding edges = new VertexBufferBinding(BUFFER, CommonEdgeLineModel.ATTRIBUTES, false);
        Assert.assertArrayEquals(new int[0], GLVertexArrayObject.instancedAttributeLocations(edges));
    }

    @Test(expected = IllegalArgumentException.class)
    public void testDuplicateLocationIsRejected() {
        GLVertexArrayObject.usedAttributeLocations(
                VertexBufferBinding.perVertex(BUFFER, VertexAttribute.floats(SHADER_POSITION_LOCATION, 2)),
                VertexBufferBinding.perInstance(BUFFER, CommonNodeDiskModel.ATTRIBUTES));
    }

    @Test(expected = IllegalArgumentException.class)
    public void testEmptyBindingIsRejected() {
        new VertexBufferBinding(BUFFER, List.of(), false);
    }

    @Test(expected = IllegalArgumentException.class)
    public void testUnsupportedTypeIsRejected() {
        new VertexAttribute(SHADER_VERT_LOCATION, 2, GL.GL_UNSIGNED_INT);
    }

    private static void assertStride(List<VertexAttribute> attributes, int totalFloats) {
        Assert.assertEquals(totalFloats * Float.BYTES,
                new VertexBufferBinding(BUFFER, attributes, true).stride());
    }
}
