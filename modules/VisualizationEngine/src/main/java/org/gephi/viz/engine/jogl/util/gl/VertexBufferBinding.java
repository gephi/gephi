package org.gephi.viz.engine.jogl.util.gl;

import java.util.List;
import java.util.Objects;

/**
 * A buffer bound to a {@link GLVertexArrayObject}, and the interleaved attributes it holds, in buffer order.
 * <p>
 * Attributes are read once per vertex, or once per instance (divisor 1) when {@code perInstance} is true.
 *
 * @param buffer      the vertex buffer
 * @param attributes  interleaved attributes, in the order they appear in the buffer
 * @param perInstance whether the attributes advance once per instance instead of once per vertex
 */
public record VertexBufferBinding(GLBuffer buffer, List<VertexAttribute> attributes, boolean perInstance) {

    public VertexBufferBinding {
        Objects.requireNonNull(buffer, "buffer");
        attributes = List.copyOf(attributes);
        if (attributes.isEmpty()) {
            throw new IllegalArgumentException("A buffer binding needs at least one attribute");
        }
    }

    /**
     * Buffer read once per vertex.
     */
    public static VertexBufferBinding perVertex(GLBuffer buffer, VertexAttribute... attributes) {
        return new VertexBufferBinding(buffer, List.of(attributes), false);
    }

    /**
     * Buffer read once per vertex.
     */
    public static VertexBufferBinding perVertex(GLBuffer buffer, List<VertexAttribute> attributes) {
        return new VertexBufferBinding(buffer, attributes, false);
    }

    /**
     * Buffer read once per instance.
     */
    public static VertexBufferBinding perInstance(GLBuffer buffer, List<VertexAttribute> attributes) {
        return new VertexBufferBinding(buffer, attributes, true);
    }

    /**
     * @return distance in bytes between two consecutive vertices (or instances) in the buffer
     */
    public int stride() {
        int stride = 0;
        for (VertexAttribute attribute : attributes) {
            stride += attribute.byteSize();
        }
        return stride;
    }
}
