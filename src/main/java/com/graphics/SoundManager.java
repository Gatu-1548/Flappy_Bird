package com.graphics;

import javax.sound.sampled.*;

/**
 * Reproduce tonos sinteticos de onda seno con latencia minima.
 *
 * Tecnica de baja latencia:
 *   Los Clip se pre-abren en el bloque static (una sola vez al cargar la clase).
 *   Al reproducir solo se hace stop/setFramePosition(0)/start, que son
 *   llamadas no bloqueantes sobre un Clip ya inicializado (~microsegundos).
 *   Abrir un Clip nuevo cada vez implica llamar a AudioSystem.getLine() y
 *   clip.open(), que pueden tardar decenas de milisegundos -> delay perceptible.
 *
 * Los sonidos de secuencia (punto, game over) se ejecutan en hilos daemon
 * para no bloquear el bucle del juego mientras esperan entre tonos.
 */
public class SoundManager {

    private static final int SAMPLE_RATE = 44100;

    // Clips pre-abiertos: reproduccion inmediata sin overhead de apertura
    private static Clip clipJump;
    private static Clip clipDeath;
    private static Clip clipPointA, clipPointB;
    private static Clip clipOverA,  clipOverB, clipOverC;

    static {
        try {
            AudioFormat fmt = new AudioFormat(SAMPLE_RATE, 16, 1, true, false);
            clipJump   = abrir(fmt, gen(600,  0.07, 0.30));
            clipDeath  = abrir(fmt, gen(220,  0.18, 0.38));
            clipPointA = abrir(fmt, gen(880,  0.06, 0.28));
            clipPointB = abrir(fmt, gen(1100, 0.06, 0.28));
            clipOverA  = abrir(fmt, gen(400,  0.12, 0.36));
            clipOverB  = abrir(fmt, gen(320,  0.12, 0.36));
            clipOverC  = abrir(fmt, gen(250,  0.22, 0.36));
        } catch (Exception ignored) {
            // Audio no disponible: todos los clips quedan null, los metodos retornan sin error
        }
    }

    /** Tono agudo al saltar. Llamada directa (sin hilo): stop/reset/start es inmediato. */
    public static void playJump()     { tocar(clipJump);  }

    /** Tono grave al morir un pajaro. */
    public static void playDeath()    { tocar(clipDeath); }

    /** Dos tonos ascendentes al sumar un punto. */
    public static void playPoint() {
        daemon(() -> { bloquear(clipPointA); bloquear(clipPointB); }, "point");
    }

    /** Secuencia descendente al terminar la partida. */
    public static void playGameOver() {
        daemon(() -> { bloquear(clipOverA); bloquear(clipOverB); bloquear(clipOverC); }, "gameover");
    }

    // -------------------------------------------------------------------------

    /** Reinicia y lanza el clip sin esperar que termine (no bloqueante). */
    private static void tocar(Clip c) {
        if (c == null) return;
        c.stop();
        c.setFramePosition(0);
        c.start();
    }

    /** Igual que tocar() pero espera a que el audio termine antes de volver. */
    private static void bloquear(Clip c) {
        if (c == null) return;
        c.stop();
        c.setFramePosition(0);
        c.start();
        c.drain();
    }

    private static void daemon(Runnable r, String nombre) {
        Thread t = new Thread(r, "audio-" + nombre);
        t.setDaemon(true);
        t.start();
    }

    private static Clip abrir(AudioFormat fmt, byte[] buf) throws Exception {
        Clip c = (Clip) AudioSystem.getLine(new DataLine.Info(Clip.class, fmt));
        c.open(fmt, buf, 0, buf.length);
        return c;
    }

    private static byte[] gen(double freq, double dur, double vol) {
        int n = (int) (SAMPLE_RATE * dur);
        byte[] buf = new byte[2 * n];
        for (int i = 0; i < n; i++) {
            double fade = i > n * 0.80 ? 1.0 - (i - n * 0.80) / (n * 0.20) : 1.0;
            short s = (short) (Math.sin(2.0 * Math.PI * i * freq / SAMPLE_RATE)
                               * Short.MAX_VALUE * vol * fade);
            buf[2 * i]     = (byte) (s & 0xFF);
            buf[2 * i + 1] = (byte) ((s >> 8) & 0xFF);
        }
        return buf;
    }
}
