# SpinFocus

<p align="center">
  <img src="docs/icon.png" alt="Logo de SpinFocus: un vinilo con forma de tomate" width="160">
</p>

Una pantalla de estudio para Android: un **vinilo que gira mientras suena tu música de YouTube Music** y un **temporizador pomodoro**, todo en una sola pantalla horizontal, pensada para dejar el teléfono apoyado como un reloj de escritorio.

Es un proyecto personal, hecho para un Huawei P Smart (FIG-LX3, Android 9).

## Qué hace

- **Vinilo animado:** el disco gira mientras YouTube Music está reproduciendo. Al pausar, frena de a poco y el brazo sube. La carátula de la canción es la etiqueta del disco y el fondo toma su color.
- **Controles de música:** anterior, play/pausa y siguiente, y una barra con el progreso de la canción.
- **Pomodoro:** foco, descanso corto y descanso largo, con puntos que muestran cuántos focos llevás hasta el descanso largo.
- **Avisos:** al terminar cada fase suena una notificación con vibración, aunque estés en otra app.
- **Personalizable:** duración de cada fase, color del vinilo (negro, rojo, amarillo, azul, o el de la carátula) y pantalla siempre encendida.
- **Modo stand by:** siempre en horizontal y en pantalla completa.

## Cómo funciona con YouTube Music

SpinFocus no usa tu cuenta de YouTube ni ninguna API de Google. Lee lo que reproduce la app de YouTube Music a través de las sesiones de medios de Android (título, artista, carátula y estado de reproducción) y le manda los controles. Por eso necesita un único permiso: **acceso a las notificaciones**, que se activa una vez desde los ajustes del teléfono.

## Requisitos

- Android 9 (API 28) o superior.
- La app de YouTube Music instalada.
- Para compilarla: [Android Studio](https://developer.android.com/studio).

## Cómo instalarla

1. Cloná el repositorio y abrilo con Android Studio.
2. Esperá a que termine el sync de Gradle.
3. En el teléfono, activá las opciones de desarrollador y la **Depuración USB** (Ajustes > Sistema > Acerca del teléfono, tocá 7 veces "Número de compilación").
4. Conectá el teléfono por cable, elegilo arriba en Android Studio y tocá **Run**.

## Primer uso

1. Abrí SpinFocus y tocá el texto que pide acceso a las notificaciones. Activá **SpinFocus** en la lista.
2. Volvé a la app, abrí YouTube Music y poné una canción.
3. En teléfonos Huawei, entrá a Ajustes dentro de la app > "Inicio de apps (Huawei)" y poné SpinFocus en **Administrar manualmente** con las tres opciones activadas. Si no, EMUI puede cerrar la app en segundo plano.

## Estructura

Todo el código está en `app/src/main/java/com/vinilo/app/`:

| Archivo | Qué hace |
| --- | --- |
| `MainActivity.kt` | Pantalla principal, orientación y pantalla completa |
| `Ui.kt` | Interfaz: vinilo, brazo, pomodoro, controles y ajustes |
| `MediaRepo.kt` | Lee lo que suena en YouTube Music y manda los controles |
| `Pomodoro.kt` | Lógica del temporizador, ajustes guardados y alarma de fin de fase |

La interfaz está hecha con Kotlin y Jetpack Compose. Los íconos de los botones y el vinilo se dibujan directamente en un `Canvas`, sin librerías extra.

## Limitaciones

- El reloj del pomodoro no se guarda si Android cierra la app por completo. El aviso llega igual, pero al volver el temporizador empieza de cero.
- Solo funciona con la app de YouTube Music. Si no la encuentra, usa la primera app de música que esté sonando.
- Está probada solo en un modelo de teléfono.

## Aviso

SpinFocus es un proyecto independiente. No está afiliado, patrocinado ni respaldado por YouTube ni por Google. YouTube Music es una marca de Google LLC.
