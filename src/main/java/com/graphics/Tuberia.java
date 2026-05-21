package com.graphics;

/**
 * Dato de una tuberia: posicion, centro del gap y flags de puntaje por jugador.
 * Se extrae de AppFlappyBird para que Bird pueda usarla sin dependencia circular.
 */
public class Tuberia {

    public static final float ANCHO = 0.18f;

    public float   x;
    public float   gapCentroY;
    public boolean puntuadaJ1;
    public boolean puntuadaJ2;
    public boolean puntuadaJ3;
    

    public Tuberia(float x, float gapCentroY) {
        this.x          = x;
        this.gapCentroY = gapCentroY;
    }
}
