# Flappy Bird Multijugador — OpenGL con Java

## Integrante
- Jorge Alfredo Mamani Vargas

---

## Controles

| Acción                | Jugador 1 (amarillo) | Jugador 2 (verde) |
|-----------------------|----------------------|-------------------|
| Saltar                |      `SPACE`         |        `W`        |
| Reiniciar (game over) |        `R`           |        `R`        |
| Salir                 |       `ESC`          |       `ESC`       |

---

## Compilación y ejecución

Requiere **Java 17** y **Maven** instalados.

```bash
# Limpiar, compilar y ejecutar
mvn clean compile exec:exec

# Solo compilar
mvn compile

# Solo ejecutar (tras compilar)
mvn exec:exec
```

---

## Descripción del proyecto

Flappy Bird para dos jugadores simultáneos desarrollado con Java y OpenGL 3.3 (LWJGL). Cada jugador controla un pájaro con su propia tecla. El juego termina cuando ambos pájaros mueren y gana quien haya acumulado más puntos. La dificultad aumenta progresivamente: a mayor puntaje, mayor velocidad y menor intervalo entre tuberías.

---

## Cambios realizados

- **Aleteo por salto:** el ala del pájaro ahora solo anima al presionar la tecla de salto, en lugar de oscilar de forma continua.
- **Condición de fin de juego:** la partida termina únicamente cuando los dos pájaros mueren, no cuando muere uno solo.
- **Mejora visual de tuberías:** se agregaron sombra lateral, brillo y un cap (boca ancha) en el extremo de cada tubería.
- **Pantalla de inicio :** se muestran ambos jugadores al iniciar en recuadros señalando color.
- **Pantalla de gameover :** se muestra puntuacion de ambos jugadores de ambos jugadores con su respectivo color.

