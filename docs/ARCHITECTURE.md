# Arquitectura

| Módulo | Estado | Función |
| --- | --- | --- |
| `:app` | etapas 2-5 | Interfaz, editores, importación y proyectos |
| `:engine` | etapas 1-5 | Validación y unión de WebP animado, presupuesto de tamaño, operaciones de píxeles |
| `:whatsapp` | etapa 3 | Paquetes, ContentProvider e intent oficiales |
| `:whatsapp-link` | etapas 6-7 | Cliente no oficial (whatsmeow vía gomobile), aislado |

Los módulos se agregan cuando tienen código real.

## Decisiones
- Proyectos: carpeta con copia del original (máx. 200 MB) y `project.properties`; sin base de datos.
- Importación con el selector del sistema, sin permisos.
- Android 8 (API 26) como mínimo.
- WebP: codificador del sistema por cuadro y unión propia en Kotlin; no se incluye libwebp. libopus y libogg solo si se implementa el audio.
- Fondo: borrado manual por color y pincel.
- Sin telemetría. Internet solo para vincular y enviar stickers con audio.

## Limitaciones de la versión 0.3.0
- Video: cuadros con `MediaMetadataRetriever` (simple pero lento). GIF: `Movie` (obsoleto), máx. 20 MB.
- Android 8 puede no previsualizar WebP animado.
- La importación copia solo el WebP: no recupera audio. Animados fuera de norma se rechazan.
- Todos los stickers se publican con el emoji 🙂.
- Salir del editor estático descarta los cambios no exportados.

## Dependencias
| Dependencia | Versión | Uso |
| --- | --- | --- |
| Android Gradle Plugin | 8.11.1 | compilación |
| Kotlin | 2.1.21 | lenguaje y biblioteca estándar |
| Gradle | 8.14.3 | compilación |
| JUnit | 4.13.2 | pruebas |

## Limitaciones conocidas
- No se encontró API oficial para que apps de terceros creen stickers con audio (nov. 2026).
- El envío con audio dependerá de ingeniería inversa; puede romperse o causar suspensión de la cuenta.
- La licencia del proyecto está sin definir; revisar la de las dependencias de whatsmeow antes de elegirla.
