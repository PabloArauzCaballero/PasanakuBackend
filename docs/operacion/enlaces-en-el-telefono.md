# Enlaces cortos que abren la app (CU-188)

Lo que el código ya trae y lo que falta configurar. Nada de esto es un secreto.

| Qué | Dónde | Quién |
|---|---|---|
| Elegir el dominio de los enlaces | `ENLACES_URL_BASE` (servidor), `-PhostDeEnlaces` (APK), `DOMINIO_DE_ENLACES` (`ios/Flutter/*.xcconfig`) | Dueño |
| Huella SHA-256 de la firma de Android de producción | `ANDROID_HUELLAS_SHA256` en el contenedor `movil` (la app en el navegador) | Dueño (cuenta de Google Play) |
| Team ID de Apple | `APPLE_TEAM_ID` en el contenedor `movil` (la app en el navegador); sin él, el archivo de asociación responde 404 | Dueño |
| Fichas de las tiendas | `ENLACES_URL_TIENDA_ANDROID` y `ENLACES_URL_TIENDA_IOS`; vacías, sin la app se va al destino web | Dueño |

## iPhone: pasos que faltan

1. En la cuenta de Apple Developer, activar **Associated Domains** en el identificador de la app y regenerar el perfil
   de aprovisionamiento que usa la CI (`docs/entregables/secretos-ios.md`).
2. Recién entonces, en `ios/Runner.xcodeproj/project.pbxproj`, cambiar las tres líneas `CODE_SIGN_ENTITLEMENTS` a
   `Runner/RunnerConEnlaces.entitlements`.

El orden importa: con el permiso declarado y el perfil sin él, la firma de la versión para TestFlight falla.
