# Arquitectura

| Módulo | Estado | Función |
| --- | --- | --- |
| `:app` | etapa 2 | Interfaz con Views clásicas, importación y proyectos |
| `:engine` | etapa 1 | Motor sin interfaz; hoy analiza y valida WebP |
| `:whatsapp` | etapa 3 | ContentProvider e intent oficiales |
| `:whatsapp-link` | etapas 6-7 | Cliente no oficial (whatsmeow vía gomobile), aislado |

Los módulos se agregan cuando tienen código real.

## Decisiones
- Proyectos: carpeta con copia del original (máx. 200 MB) y `project.properties`; sin base de datos.
- Importación con el selector del sistema, sin permisos.
- Android 8 (API 26) como mínimo.
- libwebp, libopus y libogg mediante JNI en C; sin Rust salvo que una medición lo justifique.
- Fondo: borrado manual por color y pincel.
- Sin telemetría. Internet solo para vincular y enviar stickers con audio.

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
