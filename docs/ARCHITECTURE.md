# Arquitectura

| Módulo | Estado | Función |
| --- | --- | --- |
| `:app` | v0.4 | Interfaz, explorador, editores, audio y proyectos |
| `:engine` | etapas 1-5 | Validación y unión de WebP animado, presupuesto de tamaño, operaciones de píxeles |
| `:whatsapp` | etapa 3 | Paquetes, ContentProvider e intent oficiales |
| `link/` + `app/src/linked` | v0.4 | Cliente no oficial (whatsmeow vía gomobile), aislado; ver WHATSAPP.md |

Los módulos se agregan cuando tienen código real.

## Decisiones
- Proyectos: carpeta con copia del original (máx. 200 MB) y `project.properties`; sin base de datos.
- Explorador propio con permiso de acceso a archivos (`MANAGE_EXTERNAL_STORAGE`; lectura en Android 10 o anterior).
- Audio: `MediaCodec` + `MediaMuxer` OGG/Opus (Android 10+), sin libopus. El resto funciona desde Android 8.
- Android 8 (API 26) como mínimo.
- WebP: codificador del sistema por cuadro y unión propia en Kotlin; no se incluye libwebp. 
- Fondo: borrado manual por color y pincel.
- Sin telemetría. Internet solo para vincular y enviar stickers con audio.

## Limitaciones de la versión 0.4.0
- Audio: requiere Android 10; el recorte es en pasos de 0,1 s y la salida es mono.
- El audio se adelanta 100 ms (como el bot de referencia); falta comprobarlo en un teléfono.
- Video: cuadros con `MediaMetadataRetriever` (simple pero lento). GIF: `Movie` (obsoleto), máx. 20 MB.
- Android 8 puede no previsualizar WebP animado.
- La importación copia solo el WebP: no recupera audio. Animados fuera de norma se rechazan.
- APK solo ARM (arm64 y armv7).
- Salir del editor estático descarta los cambios no exportados.

## Dependencias
| Dependencia | Versión | Uso |
| --- | --- | --- |
| Android Gradle Plugin | 8.11.1 | compilación |
| Kotlin | 2.1.21 | lenguaje y biblioteca estándar |
| Gradle | 8.14.3 | compilación |
| JUnit | 4.13.2 | pruebas |
| Go | 1.27 | puente |
| whatsmeow | ae388b0429be | cliente no oficial |
| go-sqlite3, golang.org/x/mobile | resueltas al compilar | sesión y puente |

## Limitaciones conocidas
- No se encontró API oficial para que apps de terceros creen stickers con audio (nov. 2026).
- El envío con audio depende de un cliente no oficial; puede romperse o causar suspensión de la cuenta.
- La licencia del proyecto está sin definir; ver las obligaciones en [WHATSAPP.md](WHATSAPP.md).
