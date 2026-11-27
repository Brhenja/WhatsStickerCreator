# Integración con WhatsApp

## Oficial (`:whatsapp`)
ContentProvider e intent `ENABLE_STICKER_PACK` según github.com/WhatsApp/stickers.

## No oficial (`link/`)
- Cliente [whatsmeow](https://github.com/tulir/whatsmeow) (MPL-2.0), commit `ae388b0429be`, compilado con gomobile.
- Usa libsignal (go.mau.fi/libsignal, derivada de un proyecto **GPL-3.0**): un APK que la incluya y se distribuya queda sujeto a la GPL-3.0.
- Dependencias por ingeniería inversa: vinculación, subida de archivos y envío. El audio va en `StickerMessage.audioMessage` (campo 26), ya definido en el esquema de ese commit; la preparación del audio sigue lo observado en DavidRamirez206/whatsapp-sound-sticker-bot.
- Envía solo al propio número. Se conecta al vincular, enviar o desvincular; sin servicio en segundo plano.
- Riesgo: WhatsApp puede suspender la cuenta.
- La sesión se guarda en el almacenamiento privado sin copia de seguridad (`noBackupFilesDir`). **No está cifrada con Keystore.**
- Las versiones de `golang.org/x/mobile` y SQLite se resuelven al compilar: esa parte aún no es reproducible.
