package com.graphics;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;

/**
 * AppFlappyBird: clase principal del juego.
 *
 * Responsabilidades:
 *   - Inicializar GLFW/OpenGL y crear la ventana.
 *   - Gestionar el bucle principal (input -> logica -> render).
 *   - Administrar la lista de tuberias (spawn, movimiento, limpieza).
 *   - Manejar el estado de la partida (esperando, jugando, game over).
 *   - Calcular la dificultad progresiva en funcion del puntaje.
 *   - Dibujar el fondo (cielo degradado, nubes con parallax, suelo).
 *
 * El renderizado del pajaro esta en Bird; los shaders/VAOs en Renderer.
 *
 * CONTROLES:
 *   Jugador 1 (amarillo): SPACE para saltar.
 *   Jugador 2 (cian):     W     para saltar.
 *   R: reiniciar en game over. ESC: salir.
 */
public class AppFlappyBird {

    private static final int ANCHO_V = 900;
    private static final int ALTO_V  = 700;

    // Gap vertical del hueco entre tuberias (en NDC)
    private static final float TUBERIA_GAP     = 0.48f;

    // Velocidad inicial y maxima de las tuberias
    private static final float VEL_BASE        = 0.62f;
    private static final float VEL_MAX         = 1.40f;

    // Intervalo inicial y minimo entre spawns de tuberias (segundos)
    private static final float SPAWN_BASE      = 1.50f;
    private static final float SPAWN_MIN       = 0.80f;

    // Cuanto crece la velocidad y cuanto baja el spawn por cada punto
    private static final float VEL_POR_PUNTO   = 0.025f;
    private static final float SPAWN_POR_PUNTO = 0.025f;

    private static final float GAP_MIN_Y = -0.45f;
    private static final float GAP_MAX_Y =  0.45f;

    private static final int PUNTOS_VICTORIA = 10;

    private long     window;
    private Renderer renderer;

    // Jugador 1: amarillo, SPACE | Jugador 2: cian, W
    private Bird bird1, bird2, bird3;

    private final List<Tuberia> tuberias = new ArrayList<>();
    private final Random rng = new Random();

    private float   timerSpawn;
    private boolean started, gameOver, prevEsc;
    private String  ganador = "";
    private float   tiempoInicio   = 0;

    // Posiciones X e Y de las nubes (se desplazan en parallax)
    private final float[] nubeX = { 0.80f,  0.30f, -0.20f, -0.75f };
    private final float[] nubeY = { 0.72f,  0.60f,  0.78f,  0.55f };

    // -------------------------------------------------------------------------
    // Flujo principal
    // -------------------------------------------------------------------------

    public void run() {
        init();
        resetGame();
        loop();
        renderer.cleanup();
        GLFW.glfwDestroyWindow(window);
        GLFW.glfwTerminate();
    }

    private void init() {
        if (!GLFW.glfwInit())
            throw new IllegalStateException("No se pudo iniciar GLFW");

        GLFW.glfwDefaultWindowHints();
        GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE,               GLFW.GLFW_FALSE);
        GLFW.glfwWindowHint(GLFW.GLFW_RESIZABLE,             GLFW.GLFW_TRUE);
        GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MAJOR, 3);
        GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MINOR, 3);
        GLFW.glfwWindowHint(GLFW.GLFW_OPENGL_PROFILE,        GLFW.GLFW_OPENGL_CORE_PROFILE);
        GLFW.glfwWindowHint(GLFW.GLFW_OPENGL_FORWARD_COMPAT, GLFW.GLFW_TRUE);

        window = GLFW.glfwCreateWindow(ANCHO_V, ALTO_V, "", 0, 0);
        if (window == 0) throw new RuntimeException("No se pudo crear la ventana");

        GLFW.glfwMakeContextCurrent(window);
        GLFW.glfwSwapInterval(1);   // VSync: limita a 60 fps
        GLFW.glfwShowWindow(window);
        GL.createCapabilities();

        renderer = new Renderer();
        renderer.init();

        bird1 = new Bird(-0.45f, GLFW.GLFW_KEY_SPACE, 0.98f, 0.85f, 0.20f); // amarillo
        bird2 = new Bird(-0.20f, GLFW.GLFW_KEY_W,     0.00f, 1f, 0.00f); // green
        bird3 = new Bird( 0.05f, GLFW.GLFW_KEY_I,     1.00f, 0.00f, 0.00f); 
    }

    private void resetGame() {
        bird1.reset();
        bird2.reset();
        bird3.reset();
        tuberias.clear();
        timerSpawn      = 0;
        started         = false;
        gameOver        = false;
        ganador         = "";
        tiempoInicio    = 0;
        actualizarTitulo();
    }

    // -------------------------------------------------------------------------
    // Bucle principal
    // -------------------------------------------------------------------------

    private void loop() {
        float t0 = (float) GLFW.glfwGetTime();
        while (!GLFW.glfwWindowShouldClose(window)) {
            float ahora = (float) GLFW.glfwGetTime();
            // dt limitado a 33 ms para evitar saltos si el frame se congela
            float dt = Math.min(ahora - t0, 0.033f);
            t0 = ahora;

            procesarInput();
            if (started && !gameOver) actualizar(dt);
            if (!started)  tiempoInicio += dt;
            render();

            GLFW.glfwSwapBuffers(window);
            GLFW.glfwPollEvents();
        }
    }

    // -------------------------------------------------------------------------
    // Input
    // -------------------------------------------------------------------------

    private void procesarInput() {
        // ESC: cierra la ventana (con deteccion de flanco para no repetir)
        boolean escAhora = GLFW.glfwGetKey(window, GLFW.GLFW_KEY_ESCAPE) == GLFW.GLFW_PRESS;
        if (escAhora && !prevEsc) GLFW.glfwSetWindowShouldClose(window, true);
        prevEsc = escAhora;

        // Cada Bird lee su propia tecla y retorna true en el flanco de presion
        boolean s1 = bird1.procesarInput(window);
        boolean s2 = bird2.procesarInput(window);
        boolean s3 = bird3.procesarInput(window);
        if (gameOver) {
            // En game over: R reinicia la partida
            boolean r = GLFW.glfwGetKey(window, GLFW.GLFW_KEY_R) == GLFW.GLFW_PRESS;
            if (r) { resetGame(); started = true; }
            return;
        }

        // Cualquier jugador puede arrancar la partida
        if (!started && (s1 || s2 || s3)) started = true;

        // Sonido de salto (solo si el pajaro esta vivo y presiono este frame)
        if (s1 && bird1.vivo) SoundManager.playJump();
        if (s2 && bird2.vivo) SoundManager.playJump();
        if (s3 && bird3.vivo) SoundManager.playJump();
    }

    // -------------------------------------------------------------------------
    // Logica
    // -------------------------------------------------------------------------

    private void actualizar(float dt) {
      
        int   maxP  = Math.max(Math.max(bird1.puntaje, bird2.puntaje), bird3.puntaje);
        float vel   = Math.min(VEL_BASE  + maxP * VEL_POR_PUNTO,   VEL_MAX);
        float spawn = Math.max(SPAWN_BASE - maxP * SPAWN_POR_PUNTO, SPAWN_MIN);

        // Nubes se desplazan a 1/4 de la velocidad de las tuberias (parallax)
        for (int i = 0; i < nubeX.length; i++) {
            nubeX[i] -= vel * 0.25f * dt;
            if (nubeX[i] < -1.4f) nubeX[i] = 1.4f; 
        }

        
        boolean vivo1Antes = bird1.vivo;
        boolean vivo2Antes = bird2.vivo;
        boolean vivo3Antes = bird3.vivo;
        bird1.update(dt, tuberias, TUBERIA_GAP);
        bird2.update(dt, tuberias, TUBERIA_GAP);
        bird3.update(dt, tuberias, TUBERIA_GAP);
        if (vivo1Antes && !bird1.vivo) SoundManager.playDeath();
        if (vivo2Antes && !bird2.vivo) SoundManager.playDeath();
        if (vivo3Antes && !bird3.vivo) SoundManager.playDeath();

        // Spawn de tuberias con gap vertical aleatorio
        timerSpawn += dt;
        if (timerSpawn >= spawn) {
            timerSpawn = 0;
            float gapY = GAP_MIN_Y + rng.nextFloat() * (GAP_MAX_Y - GAP_MIN_Y);
            tuberias.add(new Tuberia(1.25f, gapY));
        }

        // Mover tuberias, puntuar y eliminar las que salen de pantalla
        Iterator<Tuberia> it = tuberias.iterator();
        while (it.hasNext()) {
            Tuberia t = it.next();
            t.x -= vel * dt;

            // Puntaje independiente: cada jugador puntua cuando supera la tuberia
            float bordeD = t.x + Tuberia.ANCHO * 0.5f;
            if (!t.puntuadaJ1 && bordeD < bird1.x - Bird.ANCHO * 0.5f) {
                t.puntuadaJ1 = true;
                if (bird1.vivo) { 
                     bird1.puntaje++;
                     SoundManager.playPoint(); 
                     actualizarTitulo(); }
            }
            if (!t.puntuadaJ2 && bordeD < bird2.x - Bird.ANCHO * 0.5f) {
                t.puntuadaJ2 = true;
                if (bird2.vivo) { 
                    bird2.puntaje++; 
                    SoundManager.playPoint(); 
                    actualizarTitulo(); 
                }
            }
            if (!t.puntuadaJ3 && bordeD < bird3.x - Bird.ANCHO * 0.5f) {
                t.puntuadaJ3 = true;
                if (bird3.vivo) { 
                    bird3.puntaje++; 
                    SoundManager.playPoint(); 
                    actualizarTitulo(); 
                }
            }

            if (t.x + Tuberia.ANCHO * 0.5f < -1.3f) 
                it.remove();
        }

       
        if (!gameOver && (bird1.puntaje >= PUNTOS_VICTORIA || bird2.puntaje >= PUNTOS_VICTORIA|| bird3.puntaje >= PUNTOS_VICTORIA)) {
            gameOver = true;
            SoundManager.playGameOver();
            if (bird1.puntaje >= PUNTOS_VICTORIA && bird1.puntaje >= bird2.puntaje && bird1.puntaje >= bird3.puntaje)
                ganador = "Gano J1 (amarillo)!";
            else if (bird2.puntaje >= PUNTOS_VICTORIA && bird2.puntaje >= bird1.puntaje && bird2.puntaje >= bird3.puntaje)
                ganador = "Gano J2 (verde)!";
            else if (bird3.puntaje >= PUNTOS_VICTORIA)
                ganador = "Gano J3 (magenta)!";
            else
                ganador = "Empate!";
            actualizarTitulo();
        }

        // La partida termina cuando los tres pajaros mueren
        if (!bird1.vivo && !bird2.vivo && !bird3.vivo && !gameOver) {
            gameOver = true;
            SoundManager.playGameOver();
            if (bird1.puntaje > Math.max(bird2.puntaje, bird3.puntaje))
                ganador = "Gano J1 (amarillo)!";
            else if (bird2.puntaje > Math.max(bird1.puntaje, bird3.puntaje))
                ganador = "Gano J2 (verde)!";
            else if (bird3.puntaje > Math.max(bird1.puntaje, bird2.puntaje))
                ganador = "Gano J3 (magenta)!";
            else
                ganador = "Empate!";
            actualizarTitulo();
        }
    }

    // -------------------------------------------------------------------------
    // Render
    // -------------------------------------------------------------------------

    private void render() {
        // Color base del cielo (capa superior, mas clara)
        GL11.glClearColor(0.40f, 0.72f, 0.95f, 1.0f);
        GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);

        renderer.begin();

        // Capa inferior del cielo (mas oscura, simula degradado hacia el horizonte)
        renderer.quad(0.0f, -0.35f, 2.0f, 1.30f, 0.28f, 0.58f, 0.88f);

        // Nubes: tres quads superpuestos por nube dan forma redondeada
        for (int i = 0; i < nubeX.length; i++) {
            float nx = nubeX[i], ny = nubeY[i];
            renderer.quad(nx,         ny,         0.26f, 0.09f, 1.0f, 1.0f, 1.0f);
            renderer.quad(nx - 0.06f, ny + 0.05f, 0.17f, 0.07f, 1.0f, 1.0f, 1.0f);
            renderer.quad(nx + 0.07f, ny + 0.04f, 0.13f, 0.06f, 1.0f, 1.0f, 1.0f);
        }

        // Suelo: franja verde con borde marron
        renderer.quad(0.0f, -0.955f, 2.0f, 0.09f, 0.22f, 0.60f, 0.18f);
        renderer.quad(0.0f, -1.005f, 2.0f, 0.05f, 0.45f, 0.28f, 0.10f);

        // Tuberias: parte superior e inferior separadas por el gap
        for (Tuberia t : tuberias) {
            float gt = t.gapCentroY + TUBERIA_GAP * 0.5f;
            float gb = t.gapCentroY - TUBERIA_GAP * 0.5f;
            float a  = Tuberia.ANCHO;
            float capAlto = 0.055f;
            float capAncho = a + 0.036f;

            // Tuberia superior
            float hSup = 1.0f - gt;
            if (hSup > 0) {
                float cy = gt + hSup * 0.5f;
                renderer.quad(t.x, cy, a, hSup, 0.18f, 0.68f, 0.22f);          // cuerpo
                renderer.quad(t.x - a * 0.38f, cy, a * 0.10f, hSup, 0.12f, 0.48f, 0.15f); // sombra izq
                renderer.quad(t.x + a * 0.38f, cy, a * 0.10f, hSup, 0.30f, 0.80f, 0.34f); // brillo der
                renderer.quad(t.x, gt - capAlto * 0.5f, capAncho, capAlto, 0.14f, 0.58f, 0.18f); // cap
                renderer.quad(t.x - capAncho * 0.44f, gt - capAlto * 0.5f, capAncho * 0.08f, capAlto, 0.10f, 0.42f, 0.13f); // sombra cap
            }

            // Tuberia inferior
            float hInf = gb + 1.0f;
            if (hInf > 0) {
                float cy = -1.0f + hInf * 0.5f;
                renderer.quad(t.x, cy, a, hInf, 0.18f, 0.68f, 0.22f);          // cuerpo
                renderer.quad(t.x - a * 0.38f, cy, a * 0.10f, hInf, 0.12f, 0.48f, 0.15f); // sombra izq
                renderer.quad(t.x + a * 0.38f, cy, a * 0.10f, hInf, 0.30f, 0.80f, 0.34f); // brillo der
                renderer.quad(t.x, gb + capAlto * 0.5f, capAncho, capAlto, 0.14f, 0.58f, 0.18f); // cap
                renderer.quad(t.x - capAncho * 0.44f, gb + capAlto * 0.5f, capAncho * 0.08f, capAlto, 0.10f, 0.42f, 0.13f); // sombra cap
            }
        }

        // Pajaros (el muerto se dibuja semitransparente desde Bird.render)
        bird1.render(renderer);
        bird2.render(renderer);
        bird3.render(renderer);
        if (gameOver)  renderGameOver();
        if (!started)  renderStartScreen();
    }

    // -------------------------------------------------------------------------
    // Pantalla de Inicio
    // -------------------------------------------------------------------------

    private void renderStartScreen() {
        float bounce = (float) Math.sin(tiempoInicio * 3.0f) * 0.028f;

        // Overlay semitransparente
        renderer.quad(0.0f, 0.0f, 2.0f, 2.0f, 0.0f, 0.0f, 0.0f, 0.46f);

        // Banner superior decorativo
        renderer.quad(0.0f,   0.76f, 2.0f,  0.44f, 0.06f, 0.08f, 0.11f);
        renderer.quad(0.0f,   0.55f, 2.0f,  0.008f, 0.98f, 0.85f, 0.20f);
        renderer.quad(0.0f,   0.97f, 2.0f,  0.008f, 0.00f, 1f, 0.00f);
        renderer.quad( 0.0f,  0.76f, 0.72f, 0.22f, 0.13f, 0.15f, 0.19f);
        renderer.quad(-0.32f, 0.76f, 0.07f, 0.20f, 0.98f, 0.85f, 0.20f);
        renderer.quad( 0.32f, 0.76f, 0.07f, 0.20f, 0.00f, 1f, 0.00f);

        // Pods de cada jugador
        renderPlayerPod(-0.43f, 0.0f, 0.98f, 0.85f, 0.20f, bounce);
        renderPlayerPod( 0.10f, 0.0f, 0.00f, 1f,    0.00f, bounce);
        renderPlayerPod( 0.60f, 0.0f, 1.00f, 0.00f, 0.00f, bounce);
        // Separador central
        renderer.quad(0.0f, 0.10f, 0.052f, 0.052f, 0.785f, 0.76f, 0.76f, 0.80f, 1.0f);
        renderer.quad(0.0f, 0.0f,  0.005f, 0.55f,          0.55f, 0.55f, 0.58f);
    }

    private void renderPlayerPod(float x, float y, float cr, float cg, float cb, float bounce) {
        renderer.quad(x, y, 0.42f, 0.70f, cr * 0.65f, cg * 0.65f, cb * 0.65f);
        renderer.quad(x, y, 0.40f, 0.68f, 0.08f, 0.10f, 0.14f);
        renderer.quad(x, y + 0.27f, 0.40f, 0.14f, cr, cg, cb);

        float bx = x, by = y + 0.06f + bounce;
        renderer.quad(bx,           by,           0.088f, 0.088f, 0, cr, cg, cb, 1.0f);
        renderer.quad(bx + 0.021f,  by + 0.017f,  0.021f, 0.021f, 0, 1f, 1f, 1f, 1f);
        renderer.quad(bx + 0.026f,  by + 0.012f,  0.010f, 0.010f, 0, 0.05f, 0.05f, 0.05f, 1f);
        renderer.tri (bx + 0.054f,  by - 0.003f,  0.030f, 0.018f,
                      -(float) Math.PI / 2, 1.0f, 0.55f, 0.0f, 1.0f);
        renderer.quad(bx - 0.003f,  by - 0.016f,  0.063f, 0.024f,
                      0, cr * 0.72f, cg * 0.72f, cb * 0.72f, 1.0f);
    }

    // -------------------------------------------------------------------------
    // Pantalla de Game Over
    // -------------------------------------------------------------------------

    private void renderGameOver() {
        boolean j1gana = ganador.contains("J1");
        boolean j2gana = ganador.contains("J2");
        boolean j3gana = ganador.contains("J3");

        // Overlay oscuro
        renderer.quad(0.0f, 0.0f, 2.0f, 2.0f, 0.0f, 0.0f, 0.0f, 0.72f);

        // El ganador tiene panel mas alto; paneles centrados en -0.58, 0.0, 0.58
        float h1 = j1gana ? 0.75f : 0.52f;
        float h2 = j2gana ? 0.75f : 0.52f;
        float h3 = j3gana ? 0.75f : 0.52f;
        float pw = 0.38f; // ancho de cada panel
        float maxPts = PUNTOS_VICTORIA;

        // Panel J1 (izquierda)
        renderer.quad(-0.58f, 0.0f, pw, h1, 0.08f, 0.10f, 0.13f);
        renderer.quad(-0.58f, h1 * 0.5f - 0.07f, pw, 0.14f, 0.98f, 0.85f, 0.20f);
        float bh1 = Math.min(bird1.puntaje / maxPts, 1.0f) * 0.28f;
        if (bh1 > 0.005f)
            renderer.quad(-0.58f, -h1 * 0.5f + 0.06f + bh1 * 0.5f, pw * 0.60f, bh1,
                          0.78f, 0.68f, 0.15f);

        // Panel J2 (centro)
        renderer.quad(0.0f, 0.0f, pw, h2, 0.08f, 0.10f, 0.13f);
        renderer.quad(0.0f, h2 * 0.5f - 0.07f, pw, 0.14f, 0.00f, 1.00f, 0.00f);
        float bh2 = Math.min(bird2.puntaje / maxPts, 1.0f) * 0.28f;
        if (bh2 > 0.005f)
            renderer.quad(0.0f, -h2 * 0.5f + 0.06f + bh2 * 0.5f, pw * 0.60f, bh2,
                          0.00f, 0.80f, 0.00f);

        // Panel J3 (derecha)
        renderer.quad(0.58f, 0.0f, pw, h3, 0.08f, 0.10f, 0.13f);
        renderer.quad(0.58f, h3 * 0.5f - 0.07f, pw, 0.14f, 1.00f, 0.00f, 0.00f);
        float bh3 = Math.min(bird3.puntaje / maxPts, 1.0f) * 0.28f;
        if (bh3 > 0.005f)
            renderer.quad(0.58f, -h3 * 0.5f + 0.06f + bh3 * 0.5f, pw * 0.60f, bh3,
                          1.00f, 0.00f, 0.00f);
    }

    // -------------------------------------------------------------------------
    // HUD en barra de titulo
    // -------------------------------------------------------------------------

    private void actualizarTitulo() {
        int   maxP  = Math.max(Math.max(bird1.puntaje, bird2.puntaje), bird3.puntaje);
        int   nivel = 1 + maxP / 5;
        float vel   = Math.min(VEL_BASE + maxP * VEL_POR_PUNTO, VEL_MAX);

        String titulo = String.format(
            "Flappy Bird | J1(SPACE):%d  J2(W):%d  J3(I):%d / %d pts | Niv %d | vel=%.2f",
            bird1.puntaje, bird2.puntaje, bird3.puntaje, PUNTOS_VICTORIA, nivel, vel);

        if (!started)      titulo += "  |  SPACE, W o I para comenzar";
        else if (gameOver) titulo += "  |  " + ganador + " R para reiniciar";

        GLFW.glfwSetWindowTitle(window, titulo);
    }

    public static void main(String[] args) {
        new AppFlappyBird().run();
    }
}
