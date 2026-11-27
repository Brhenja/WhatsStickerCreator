# Compilación

## Subir a GitHub (desde Windows)

1. Creá un repositorio vacío en GitHub.
2. Descomprimí el zip y subí **el contenido** de la carpeta (incluida `.github`) a la rama `main`
   ("uploading an existing file" arrastrando los archivos, o con git).
3. Si `.github` no se sube por la web, creá los dos archivos con "Add file > Create new file".

## Descargar el APK Debug

Actions > CI > última ejecución en verde > Artifacts > `sticker-creator-debug`.
Es un zip con el APK; instalalo permitiendo "orígenes desconocidos".

La clave Debug se guarda en la caché de GitHub Actions para poder actualizar sin desinstalar
(la caché vence tras 7 días sin uso; en ese caso hay que desinstalar una vez).

El paso "Compilar puente de WhatsApp" usa Go y el NDK del runner. En CI, si falla, el APK se
compila igual **sin envío** y queda un aviso en la ejecución. En Release, el fallo detiene la compilación.

## Release firmado

Generar la clave una sola vez (PowerShell, requiere un JDK). Guardala fuera del repositorio y con copia de respaldo:

```powershell
keytool -genkeypair -v -keystore release.keystore -alias sticker -keyalg RSA -keysize 4096 -validity 10000
[Convert]::ToBase64String([IO.File]::ReadAllBytes("$PWD\release.keystore")) | Set-Clipboard
```

En Settings > Secrets and variables > Actions crear:
`KEYSTORE_BASE64` (lo copiado), `KEYSTORE_PASSWORD`, `KEY_ALIAS` (`sticker`), `KEY_PASSWORD`.

Publicar un tag `v0.1.0` o ejecutar Actions > Release > Run workflow.

## Local (opcional)

JDK 17 y Android SDK 35: `bash gradlew :app:assembleDebug` (en Windows, `gradlew.bat`).
