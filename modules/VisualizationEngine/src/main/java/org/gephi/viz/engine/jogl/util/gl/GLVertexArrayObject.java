package org.gephi.viz.engine.jogl.util.gl;

import static com.jogamp.opengl.GL3ES3.GL_VERTEX_ARRAY_BINDING;

import com.jogamp.opengl.GL3ES3;
import com.jogamp.opengl.util.GLBuffers;
import java.nio.IntBuffer;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import org.gephi.viz.engine.util.gl.OpenGLOptions;

/**
 * VAO abstraction that checks for actual support of VAOs and emulates it if not supported.
 * <p>
 * The layout is described by the {@link VertexBufferBinding}s given at construction: each buffer and the
 * interleaved {@link VertexAttribute}s it holds. Attributes of a per-instance binding get a divisor of 1.
 *
 * @author Eduardo Ramos
 */
public final class GLVertexArrayObject {

    private final boolean vaoSupported;
    private final VertexBufferBinding[] bindings;
    private final int[] attributeLocations;
    private final int[] instancedAttributeLocations;

    private boolean initialized = false;
    private int arrayId = -1;
    private final int[] previousArrayId = new int[1];

    public GLVertexArrayObject(OpenGLOptions openGLOptions, VertexBufferBinding... bindings) {
        if (bindings.length == 0) {
            throw new IllegalArgumentException("A VAO needs at least one buffer binding");
        }
        for (VertexBufferBinding binding : bindings) {
            Objects.requireNonNull(binding, "binding");
        }
        this.bindings = bindings.clone();
        this.attributeLocations = usedAttributeLocations(this.bindings);
        this.instancedAttributeLocations = instancedAttributeLocations(this.bindings);
        this.vaoSupported = openGLOptions.isVAOSupported();
    }

    /**
     * @return every attribute location of every binding, in binding order
     * @throws IllegalArgumentException when two attributes share a location
     */
    static int[] usedAttributeLocations(VertexBufferBinding... bindings) {
        final int[] locations = Arrays.stream(bindings)
            .flatMap(binding -> binding.attributes().stream())
            .mapToInt(VertexAttribute::location)
            .toArray();

        final Set<Integer> seen = new HashSet<>();
        for (int location : locations) {
            if (!seen.add(location)) {
                throw new IllegalArgumentException("Attribute location " + location + " is bound twice");
            }
        }
        return locations;
    }

    /**
     * @return the attribute locations of per-instance bindings, in binding order
     */
    static int[] instancedAttributeLocations(VertexBufferBinding... bindings) {
        return Arrays.stream(bindings)
            .filter(VertexBufferBinding::perInstance)
            .flatMap(binding -> binding.attributes().stream())
            .mapToInt(VertexAttribute::location)
            .toArray();
    }

    private void init(GL3ES3 gl) {
        initialized = true;

        if (vaoSupported) {
            IntBuffer vertexArrayName = GLBuffers.newDirectIntBuffer(1);

            GLFunctions.glGenVertexArrays(gl, 1, vertexArrayName);
            arrayId = vertexArrayName.get(0);

            // Note: important to store the previous value of active VAO.
            // The OpenGL pipeline always has an active default VAO,
            // and we should restore the status to that one when doing the call to unbind
            // If we fail to restore it, other renderers such as JOGL text will fail and draw nothing
            gl.glGetIntegerv(GL_VERTEX_ARRAY_BINDING, previousArrayId, 0);

            bind(gl);
            configureAll(gl);
            unbind(gl);
        }
    }

    public void use(GL3ES3 gl) {
        if (!initialized) {
            init(gl);
        }

        if (vaoSupported) {
            bind(gl);
        } else {
            configureAll(gl);
        }
    }

    public void stopUsing(GL3ES3 gl) {
        if (vaoSupported) {
            unbind(gl);
        } else {
            unconfigureEnabledAttributes(gl);
        }
    }

    private void configureAll(GL3ES3 gl) {
        configure(gl);
        configureEnabledAttributes(gl);
    }

    private void configure(GL3ES3 gl) {
        for (VertexBufferBinding binding : bindings) {
            final int stride = binding.stride();
            int offset = 0;

            binding.buffer().bind(gl);
            for (VertexAttribute attribute : binding.attributes()) {
                gl.glVertexAttribPointer(attribute.location(), attribute.components(), attribute.glType(), false,
                    stride, offset);
                offset += attribute.byteSize();
            }
            binding.buffer().unbind(gl);
        }
    }

    private void bind(GL3ES3 gl) {
        GLFunctions.glBindVertexArray(gl, arrayId);
    }

    private void unbind(GL3ES3 gl) {
        GLFunctions.glUnbindVertexArray(gl, previousArrayId[0]);
    }

    private void configureEnabledAttributes(GL3ES3 gl) {
        for (int attributeLocation : attributeLocations) {
            gl.glEnableVertexAttribArray(attributeLocation);
        }
        for (int instancedAttributeLocation : instancedAttributeLocations) {
            GLFunctions.glVertexAttribDivisor(gl, instancedAttributeLocation, 1);
        }
    }

    private void unconfigureEnabledAttributes(GL3ES3 gl) {
        for (int attributeLocation : attributeLocations) {
            gl.glDisableVertexAttribArray(attributeLocation);
        }
        for (int instancedAttributeLocation : instancedAttributeLocations) {
            GLFunctions.glVertexAttribDivisor(gl, instancedAttributeLocation, 0);
        }
    }

    public void destroy(GL3ES3 gl) {
        if (vaoSupported && arrayId != -1) {
            IntBuffer vertexArrayName = GLBuffers.newDirectIntBuffer(1);
            vertexArrayName.put(0, arrayId);
            GLFunctions.glDeleteVertexArrays(gl, 1, vertexArrayName);
            arrayId = -1;
        }
        initialized = false;
    }
}
