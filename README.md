# LumodSound

Proyecto de Android Studio con Jetpack Compose + Material 3 y NewPipeExtractor.

## Cómo abrirlo
1. Descomprime el zip y abre la carpeta `LumodSound` en Android Studio.
2. Deja que sincronice Gradle (si te sugiere actualizar AGP/Kotlin, acepta).
3. Ejecuta en un dispositivo o emulador con Android 8.0+ (minSdk 26).

## Qué incluye esta etapa
- Pantalla principal: título grande, tarjetas póster, cuadrados de álbum, listas por páginas con imán, barra inferior de 5 pestañas y esqueleto de carga.
- Mini reproductor flotante (cápsula) y reproductor grande que sube con el dedo.
- Micro animaciones: rebote al presionar, entrada escalonada de secciones, ecualizador animado, carátula que se encoge al pausar, corazón con rebote, barra de progreso que se engrosa al arrastrar, play/pausa con transformación.
- NewPipeExtractor: búsqueda en YouTube Music y resolución del audio (`data/MusicRepository.kt`).

## Pendiente (siguientes etapas)
Búsqueda, biblioteca, cola real, letras, servicio en segundo plano con notificación, y las pestañas Novedades/Radio.

## Notas
- La versión del extractor está en `app/build.gradle.kts` (`v0.26.5`). Si YouTube cambia algo y deja de reproducir, súbela a la última de https://github.com/TeamNewPipe/NewPipeExtractor/releases
- Sin `minSdk 33`, el extractor necesita desugaring (ya está activado).

## Novedades: Spotify y configuración
- **Spotify (portado de LumodSound):** inicio de sesión con WebView (cookie `sp_dc`, también se puede pegar a mano), letras sincronizadas de Spotify (entran después de BetterLyrics y antes de LRCLIB) y Canvas: el video en bucle aparece sobre la carátula del reproductor grande. Código en `data/Spotify*.kt`, `data/CanvasCache.kt` y `ui/player/CanvasVideo.kt`.
- **Configuración:** se abre con el icono de perfil de Inicio / Novedades (`ui/settings/`). Incluye cuenta, Spotify, reproducción automática, almacenamiento (borrar cachés) y versión. Cabecera con la carátula desenfocada, listas agrupadas, interruptores animados y botón de atrás de cristal con desenfoque.
- Los endpoints de Spotify son internos y cambian sin avisar (sobre todo el TOTP del token). La pantalla *Spotify > Probar conexión* muestra qué paso falla.
- **Canvas a pantalla completa:** con el video listo y sonando, tras 4 s sin tocar la carátula crece a pantalla completa y se esconden los controles (queda título y artista). Cualquier toque los devuelve.
- **Hojas de cristal:** `ui/components/GlassSheet.kt` (hoja con velo + `blurBehindSheet` para desenfocar lo de atrás). La usa "Borrar cachés".

- **Estilo del reproductor:** Configuración > Reproductor > *Portada completa*. Activado (por defecto): la carátula ocupa todo el ancho arriba y se funde con el fondo, con el artista en un tono claro de la portada. Desactivado: el reproductor anterior con la carátula cuadrada centrada. Se guarda en `data/PlayerStyleStore.kt`; el dibujo está en `NowPlayingScreen(fullCover = …)`.
- **Letra por sílabas:** el texto se dibuja una sola vez y la parte cantada se pinta encima con un barrido suave (`SyllableText` en `LyricsPanel.kt`), con la posición interpolada al ritmo de la pantalla (`rememberSmoothPosition`). Fuente Inter Bold (licencia OFL) en `res/font/`. Con Canvas a pantalla completa, la línea de la letra baja junto al título y el artista.

## Compilar con GitHub Actions
El archivo `.github/workflows/build.yml` compila el APK en GitHub (Java 17, Android SDK 35 y Gradle 8.9; el proyecto no trae `gradlew`).
1. Sube la carpeta `LumodSound` a un repositorio de GitHub (la raíz del repositorio debe ser donde están `settings.gradle.kts` y `.github`).
2. Entra a la pestaña **Actions**. Se ejecuta solo en cada push; también a mano con **Run workflow**.
3. Cuando termine, abre la ejecución y descarga el APK en **Artifacts → LumodSound-debug**.

## Caché y descargas
- Lo que escuchas se guarda en la caché (100 MB, 1 GB o ilimitada, a elegir en Configuración). **Biblioteca → Caché** muestra todas, también las que aún no están completas.
- **Ahorro de datos** (Configuración): audio de menor calidad, sin precarga ni Canvas y videos a 360p.
- **Descargar** (menú de una canción) la guarda de forma permanente en **Biblioteca → Descargas**; no se borra al limpiar las cachés.
