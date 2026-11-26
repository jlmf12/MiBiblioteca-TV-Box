# Mi Biblioteca TV Box

Lector de biblioteca de vídeos para Android TV / TV Box, escrito en Kotlin con Jetpack Compose y VLC (`libvlc-all`).

Escanea las carpetas que indiques, agrupa películas y series, completa títulos, carátulas y sinopsis desde TMDB y reproduce con controles por mando (play/pausa, ±10 s, pistas de audio y subtítulos).

## Estructura

```
app/src/main/java/com/mibiblioteca/tv/   Código Kotlin (MainActivity, Model, Scanner, Tmdb, PlayerActivity)
app/src/main/res/                        Icono, banner, textos y temas
app/build.gradle.kts                     Configuración del módulo
build.gradle.kts                         Versiones de los plugins
.github/workflows/build.yml              Compilación automática en GitHub Actions
```

## Compilar el APK

Al hacer `push` a `main`/`master` (o ejecutar el workflow manualmente), GitHub Actions compila y deja los APK en la pestaña **Actions → Compilar APK → artefacto `MiBiblioteca-TV-Box-APK`**.

- `app-debug.apk`: firmado con la clave de depuración, instalable directamente en la TV Box.
- `app-release-unsigned.apk`: release sin firmar; hay que firmarlo antes de distribuirlo.

Si creas un tag (por ejemplo `v1.0`), el APK release se publica también en **Releases**.

El workflow usa Gradle 8.7, Java 17 y Android SDK 34, por lo que no necesitas instalar nada en tu PC.

## Uso en la TV Box

1. Instala el APK debug (por ejemplo con `adb install` o desde un USB).
2. Abre **Ajustes** y añade la clave de [TMDB](https://www.themoviedb.org/settings/api). Puedes usar una API key clásica o un token Bearer de lectura.
3. Añade las rutas absolutas de tus vídeos, p. ej. `/storage/emulated/0/Videos` o `/mnt/usb/UserData/Videos`.
4. Concede el permiso de acceso a todos los archivos cuando Android lo pida (necesario en Android 11+).
5. Pulsa **Actualizar**. La biblioteca se guarda en `library.json` dentro de los datos de la app.

### Controles del reproductor

| Tecla | Acción |
| --- | --- |
| OK / Espacio / Play-Pausa | Pausar o reanudar |
| Derecha / Avance | +10 segundos |
| Izquierda / Retroceso | -10 segundos |
| Arriba | Seleccionar pista de audio |
| Abajo | Seleccionar subtítulos |

La posición de reproducción se guarda y se reanuda al volver a abrir el vídeo.

## Notas

- La clave de TMDB se guarda solo en las preferencias privadas de la app, nunca en este repositorio.
- Los vídeos se escanean en el dispositivo; no se suben a ningún servidor. Solo se consultan metadatos a TMDB.
