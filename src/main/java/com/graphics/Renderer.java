package com.graphics;

import java.nio.FloatBuffer;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.*;

/**
 * Renderer centraliza todo el pipeline OpenGL:
 * - compila y enlaza los shaders,
 * - sube a la GPU un quad y un triangulo base reutilizables,
 * - expone metodos de dibujo parametrizados (posicion, escala, rotacion, color).
 *
 * El vertex shader aplica: escala -> rotacion 2D -> traslacion.
 * El fragment shader pinta con un color RGBA uniforme (alpha permite transparencia).
 */
public class Renderer {

    private int programa;
    private int vaoQuad, vboQuad;
    private int vaoTri,  vboTri;

    // Ubicaciones de los uniforms en el shader
    private int uOffset, uScale, uRotation, uColor;

    public void init() {
        crearShaders();
        crearGeometrias();
        // Habilita mezcla de transparencia (usado para overlay de game over y pajaro muerto)
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
    }

    private void crearShaders() {
        
        String vert = """
            #version 330 core
            layout(location = 0) in vec2 aPos;
            uniform vec2  uOffset;
            uniform vec2  uScale;
            uniform float uRotation;
            void main() {
                vec2 s  = aPos * uScale;
                float c = cos(uRotation), si = sin(uRotation);
                vec2 r  = vec2(s.x * c - s.y * si, s.x * si + s.y * c);
                gl_Position = vec4(r + uOffset, 0.0, 1.0);
            }
            """;

        
        String frag = """
            #version 330 core
            uniform vec4 uColor;
            out vec4 fragColor;
            void main() { fragColor = uColor; }
            """;

        int v = compilar(GL20.GL_VERTEX_SHADER,   vert, "Vertex");
        int f = compilar(GL20.GL_FRAGMENT_SHADER, frag, "Fragment");

        programa = GL20.glCreateProgram();
        GL20.glAttachShader(programa, v);
        GL20.glAttachShader(programa, f);
        GL20.glLinkProgram(programa);
        if (GL20.glGetProgrami(programa, GL20.GL_LINK_STATUS) == GL11.GL_FALSE)
            throw new RuntimeException("Link: " + GL20.glGetProgramInfoLog(programa));

        GL20.glDeleteShader(v);
        GL20.glDeleteShader(f);

        uOffset   = GL20.glGetUniformLocation(programa, "uOffset");
        uScale    = GL20.glGetUniformLocation(programa, "uScale");
        uRotation = GL20.glGetUniformLocation(programa, "uRotation");
        uColor    = GL20.glGetUniformLocation(programa, "uColor");
    }

    private int compilar(int tipo, String src, String nombre) {
        int id = GL20.glCreateShader(tipo);
        GL20.glShaderSource(id, src);
        GL20.glCompileShader(id);
        if (GL20.glGetShaderi(id, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE)
            throw new RuntimeException(nombre + " shader: " + GL20.glGetShaderInfoLog(id));
        return id;
    }

    private void crearGeometrias() {
        // Quad unitario: dos triangulos que cubren [-0.5, 0.5] en x e y
        float[] quad = {
            -0.5f, -0.5f,   0.5f, -0.5f,   0.5f,  0.5f,
            -0.5f, -0.5f,   0.5f,  0.5f,  -0.5f,  0.5f
        };
        int[] r = subirVertices(quad);
        vaoQuad = r[0]; vboQuad = r[1];

        // Triangulo isoceles: punta en +Y, base en -Y
        // Rotandolo -90 grados apunta a la derecha (pico), +90 a la izquierda (cola)
        float[] tri = { 0.0f, 0.5f,  -0.5f, -0.5f,  0.5f, -0.5f };
        int[] t = subirVertices(tri);
        vaoTri = t[0]; vboTri = t[1];
    }

    // Sube vertices a la GPU y retorna [vao, vbo]
    private int[] subirVertices(float[] data) {
        int vao = GL30.glGenVertexArrays();
        GL30.glBindVertexArray(vao);
        int vbo = GL15.glGenBuffers();
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, vbo);
        FloatBuffer buf = BufferUtils.createFloatBuffer(data.length);
        buf.put(data).flip();
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, buf, GL15.GL_STATIC_DRAW);
        GL20.glVertexAttribPointer(0, 2, GL11.GL_FLOAT, false, 2 * Float.BYTES, 0);
        GL20.glEnableVertexAttribArray(0);
        GL30.glBindVertexArray(0);
        return new int[]{vao, vbo};
    }

    /** Activa el programa de shaders. Llamar una vez al inicio de cada frame. */
    public void begin() {
        GL20.glUseProgram(programa);
    }

    private void setUniforms(float x, float y, float w, float h,
                             float rot, float r, float g, float b, float a) {
        GL20.glUniform2f(uOffset, x, y);
        GL20.glUniform2f(uScale,  w, h);
        GL20.glUniform1f(uRotation, rot);
        GL20.glUniform4f(uColor, r, g, b, a);
    }

    /** Quad sin rotacion, alpha=1 (fondo, tuberias, nubes). */
    public void quad(float x, float y, float w, float h, float r, float g, float b) {
        setUniforms(x, y, w, h, 0, r, g, b, 1);
        GL30.glBindVertexArray(vaoQuad);
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 6);
    }

    /** Quad sin rotacion, con alpha (overlay de game over). */
    public void quad(float x, float y, float w, float h, float r, float g, float b, float a) {
        setUniforms(x, y, w, h, 0, r, g, b, a);
        GL30.glBindVertexArray(vaoQuad);
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 6);
    }

    /** Quad con rotacion y alpha (partes del pajaro que se inclinan). */
    public void quad(float x, float y, float w, float h,
                     float rot, float r, float g, float b, float a) {
        setUniforms(x, y, w, h, rot, r, g, b, a);
        GL30.glBindVertexArray(vaoQuad);
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 6);
    }

    /** Triangulo con rotacion y alpha (pico y cola del pajaro). */
    public void tri(float x, float y, float w, float h,
                    float rot, float r, float g, float b, float a) {
        setUniforms(x, y, w, h, rot, r, g, b, a);
        GL30.glBindVertexArray(vaoTri);
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
    }

    public void cleanup() {
        GL30.glDeleteVertexArrays(vaoQuad);
        GL15.glDeleteBuffers(vboQuad);
        GL30.glDeleteVertexArrays(vaoTri);
        GL15.glDeleteBuffers(vboTri);
        GL20.glDeleteProgram(programa);
    }
}
