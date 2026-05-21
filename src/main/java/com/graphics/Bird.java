package com.graphics;

import java.util.List;
import org.lwjgl.glfw.GLFW;

/**
 * Representa un jugador: fisica vertical, colisiones, puntaje y renderizado.
 *
 * El pajaro esta compuesto por 6 figuras geometricas:
 *   - Cuerpo    (quad)
 *   - Ala       (quad, animada con onda seno)
 *   - Cola      (triangulo apuntando atras)
 *   - Pico      (triangulo naranja apuntando adelante)
 *   - Ojo       (quad blanco)
 *   - Pupila    (quad negro)
 *
 * Todas las partes se rotan junto con el cuerpo para mantener coherencia
 * cuando el pajaro sube, baja o se inclina segun su velocidad vertical.
 * Cuando el pajaro muere se dibuja semitransparente (alpha=0.4) y deja de moverse.
 */
public class Bird {

    // Fisica
    private static final float GRAVEDAD = -1.9f;
    private static final float IMPULSO  =  0.85f;
    private static final float VEL_MAX  = -1.8f;

    // Tamano de la hitbox (usado tambien para detectar colisiones)
    public static final float ANCHO = 0.10f;
    public static final float ALTO  = 0.10f;

    public final float x;       // posicion horizontal fija del jugador
    public float  y, velY;
    public boolean vivo;
    public int    puntaje;

    private final int   tecla;  // tecla GLFW asignada al jugador
    private final float cr, cg, cb;  // color del cuerpo
    private boolean prevTecla;
    private float   tiempoAla;  // acumulador para la animacion de aleteo
    private float   tiempoFlap; // cuenta regresiva de la animacion de aleteo

    public Bird(float x, int tecla, float r, float g, float b) {
        this.x     = x;
        this.tecla = tecla;
        this.cr = r; this.cg = g; this.cb = b;
        reset();
    }

    public void reset() {
        y         = 0.0f;
        velY      = 0.0f;
        vivo      = true;
        puntaje   = 0;
        tiempoAla  = 0.0f;
        tiempoFlap = 0.0f;
        prevTecla  = false;
    }

    /**
     * Lee la tecla asignada al jugador y aplica impulso en el flanco de presion.
     * Retorna true cuando se detecta una presion nueva (flanco), lo que sirve
     * a AppFlappyBird para saber si hay que iniciar o reiniciar la partida.
     */
    public boolean procesarInput(long window) {
        boolean presionada = GLFW.glfwGetKey(window, tecla) == GLFW.GLFW_PRESS;
        boolean flanco     = presionada && !prevTecla;
        if (flanco && vivo) {
            velY       = IMPULSO;
            tiempoAla  = 0f;
            tiempoFlap = 0.50f;
        }
        prevTecla = presionada;
        return flanco;
    }

    /** Integra fisica, clampea velocidad y detecta colisiones. */
    public void update(float dt, List<Tuberia> tuberias, float gapAlto) {
        if (!vivo) return;

        if (tiempoFlap > 0) {
            tiempoFlap -= dt;
            tiempoAla  += dt;
        }

        velY += GRAVEDAD * dt;
        if (velY < VEL_MAX) velY = VEL_MAX;
        y += velY * dt;

        // Colision con techo y suelo
        if (y + ALTO * 0.5f >= 1.0f || y - ALTO * 0.5f <= -0.91f) {
            vivo = false;
            return;
        }

        // Colision AABB con cada tuberia
        for (Tuberia t : tuberias) {
            if (colisiona(t, gapAlto)) { vivo = false; return; }
        }
    }

    /**
     * Colision AABB simplificada:
     * 1) Si no hay solapamiento horizontal -> no colisiona.
     * 2) Si hay solapamiento horizontal -> colisiona si el pajaro esta fuera del hueco vertical.
     */
    public boolean colisiona(Tuberia t, float gapAlto) {
        float bD = x + ANCHO * 0.5f, bI = x - ANCHO * 0.5f;
        float bA = y + ALTO  * 0.5f, bB = y - ALTO  * 0.5f;
        float pI = t.x - Tuberia.ANCHO * 0.5f;
        float pD = t.x + Tuberia.ANCHO * 0.5f;
        if (bD <= pI || bI >= pD) return false;
        float gt = t.gapCentroY + gapAlto * 0.5f;
        float gb = t.gapCentroY - gapAlto * 0.5f;
        return bA > gt || bB < gb;
    }

    /**
     * Dibuja el pajaro compuesto por 6 figuras.
     *
     * Inclinacion: angulo proporcional a velY, limitado a [-35, +23] grados aprox.
     * Aleteo: el ala oscila con Math.sin sincronizado al tiempo de vuelo.
     * Cada posicion relativa se rota con el cuerpo usando rot() para que las
     * partes permanezcan coherentes cuando el pajaro se inclina.
     */
    public void render(Renderer r) {
        float alpha  = vivo ? 1.0f : 0.4f;
        float angulo = clamp(velY * 0.25f, -0.6f, 0.4f);
        float aleteo = tiempoFlap > 0
            ? (float) Math.sin(tiempoAla * 10.0) * 0.018f
            : 0f;

        // --- Cuerpo ---
        r.quad(x, y, ANCHO, ALTO, angulo, cr, cg, cb, alpha);

        // --- Ala (debajo del cuerpo, oscila verticalmente) ---
        float[] pa = rot(-0.005f, -0.016f + aleteo, angulo);
        r.quad(x + pa[0], y + pa[1], 0.072f, 0.030f,
               angulo, cr * 0.72f, cg * 0.72f, cb * 0.72f, alpha);

        // --- Cola: triangulo apuntando hacia atras (izquierda del pajaro) ---
        // rot base = +PI/2 gira el triangulo (que apunta arriba) para que apunte a la izquierda
        float[] pc = rot(-0.058f, 0.0f, angulo);
        r.tri(x + pc[0], y + pc[1], 0.038f, 0.030f,
              angulo + (float) Math.PI / 2,
              cr * 0.82f, cg * 0.82f, cb * 0.82f, alpha);

        // --- Pico: triangulo naranja apuntando hacia adelante (derecha del pajaro) ---
        // rot base = -PI/2 gira el triangulo para que apunte a la derecha
        float[] pp = rot(0.062f, -0.005f, angulo);
        r.tri(x + pp[0], y + pp[1], 0.042f, 0.026f,
              angulo - (float) Math.PI / 2,
              1.0f, 0.55f, 0.0f, alpha);

        // --- Ojo blanco ---
        float[] po = rot(0.024f, 0.018f, angulo);
        r.quad(x + po[0], y + po[1], 0.028f, 0.028f,
               angulo, 1.0f, 1.0f, 1.0f, alpha);

        // --- Pupila negra (levemente descentrada hacia adelante) ---
        float[] pu = rot(0.028f, 0.014f, angulo);
        r.quad(x + pu[0], y + pu[1], 0.013f, 0.013f,
               angulo, 0.05f, 0.05f, 0.05f, alpha);
    }

    /**
     * Rota un desplazamiento relativo (dx, dy) por el angulo del cuerpo.
     * Necesario para que las partes del pajaro se muevan coherentemente
     * cuando el cuerpo se inclina: sin esto el ojo "flotaria" fuera del cuerpo.
     */
    private static float[] rot(float dx, float dy, float a) {
        float c = (float) Math.cos(a), s = (float) Math.sin(a);
        return new float[]{ dx * c - dy * s, dx * s + dy * c };
    }

    private static float clamp(float v, float min, float max) {
        return Math.max(min, Math.min(max, v));
    }
}
