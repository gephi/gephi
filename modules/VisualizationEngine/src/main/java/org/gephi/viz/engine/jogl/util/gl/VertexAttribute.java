package org.gephi.viz.engine.jogl.util.gl;

import static com.jogamp.opengl.GL.GL_FLOAT;
import static com.jogamp.opengl.GL.GL_UNSIGNED_BYTE;

/**
 * One shader input read from a vertex buffer: its attribute location, its number of components and their GL type.
 * <p>
 * Attributes are not normalized. Supported types are {@code GL_FLOAT} and {@code GL_UNSIGNED_BYTE}.
 *
 * @param location   shader attribute location
 * @param components number of components, 1 to 4
 * @param glType     {@code GL_FLOAT} or {@code GL_UNSIGNED_BYTE}
 */
public record VertexAttribute(int location, int components, int glType) {

    public VertexAttribute {
        if (location < 0) {
            throw new IllegalArgumentException("Attribute location must be >= 0, got " + location);
        }
        if (components < 1 || components > 4) {
            throw new IllegalArgumentException("Attribute components must be between 1 and 4, got " + components);
        }
        if (glType != GL_FLOAT && glType != GL_UNSIGNED_BYTE) {
            throw new IllegalArgumentException("Unsupported attribute GL type: " + glType);
        }
    }

    /**
     * Attribute made of {@code components} floats.
     */
    public static VertexAttribute floats(int location, int components) {
        return new VertexAttribute(location, components, GL_FLOAT);
    }

    /**
     * RGBA color packed as 4 unsigned bytes, occupying the space of one float in the buffer.
     */
    public static VertexAttribute packedColor(int location) {
        return new VertexAttribute(location, 4, GL_UNSIGNED_BYTE);
    }

    /**
     * @return size of this attribute in the buffer, in bytes
     */
    public int byteSize() {
        return components * (glType == GL_UNSIGNED_BYTE ? Byte.BYTES : Float.BYTES);
    }
}
