# Compilación

## Subir a GitHub (desde Windows)

1. Creá un repositorio vacío en GitHub.
2. Descomprimí el zip y subí **el contenido** de la carpeta (incluida `.github`) a la rama `main`
   ("uploading an existing file" arrastrando los archivos, o con git).
3. Si `.github` no se sube por la web, creá los dos archivos con "Add file > Create new file".

## Descargar el APK Debug

Actions > CI > última ejecución en verde > Artifacts > `sticker-creator-debug`.
Es un zip con el APK; instalalo permitiendo "orígenes desconocidos".

Cada ejecución firma Debug con una clave temporal distinta: para instalar una versión nueva
puede que tengas que desinstalar la anterior.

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
