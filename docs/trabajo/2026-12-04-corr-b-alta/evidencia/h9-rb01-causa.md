# R-B-01 — «no podés continuar porque tu sesión se cerró» con sesión ACTIVA

## Qué se sabe (con ruta)

- El aviso azul «Tu sesión se cerró.» (`avisos_de_sesion.dart:29`) solo sale con `MotivoDeSalida.cerrada`.
  Sus fuentes: `cliente.dart` (401 y después un refresco fallido) y `CierreDeSesion.ejecutar()` con su motivo
  por omisión (cerrar sesión a mano). El tope de 8 h cierra con `caducada` y el candado con `null`.
- **Antes**, `Refrescador._hacerRefresco` devolvía `false` ante **cualquier** `DioException`, también **sin
  respuesta**: red del celular cortada, app suspendida al ir a la cámara o al escáner, plazo agotado. Y
  `cliente.dart` cerraba la sesión con `cerrada`. Además, el `Dio` del refresco **no tenía plazos**
  (`BaseOptions` solo con `baseUrl`): un refresco colgado al volver de segundo plano dejaba la pantalla
  esperando sin fin.
- El acceso dura 15 min (`pasanaku-app-movil-ux` §1). La verificación desde adentro (carnet, cinco fotos,
  prueba de vida, subida) dura fácilmente más: el primer pedido después de vencer pasa por el refresco.
- Al cerrarse la sesión, `PantallaVerificarIdentidad.dispose` llamaba a `abandonar()`, que **borra las fotos**,
  y `AltaNotifier` se reiniciaba con la nueva generación de sesión: al volver a entrar se empezaba de cero.

## Hipótesis de la orquestadora

| | Hipótesis | Veredicto | Evidencia |
|---|---|---|---|
| a | Refresco de corto plazo o de otro alcance | **Descartada** | `REFRESCO_SESION` vive 43 200 s (12 h, `sql/60_semillas/13-politicas-de-token.sql:33`); la app recibe `tokenRefresco` en el cuerpo con plataforma `IOS`/`ANDROID` (`SesionesController.java:107-123`); el refresco acepta el cuerpo (`SesionController.java:72-73`) |
| b | Volver de segundo plano: el candado o el tope cierran la sesión | **Descartada para «se cerró»** | El candado cierra con `motivo: null` (`app_real.dart:58-60`) y el tope con `caducada` (`app.dart:62-64`): ninguno muestra «se cerró». **Pero** volver de segundo plano con el refresco en vuelo es una forma de quedarse sin respuesta, que es (c′) |
| c | Subida larga + 401 + refresco en paralelo y rotación de un solo uso | **Parcial** | En el cliente, el refresco es de un solo vuelo por sesión (`Refrescador`, `Expando`). En el servidor, el reuso dentro de 10 s se rechaza sin revocar y fuera de 10 s revoca la familia (`RenovarSesion.java:55,132-140`). Si el servidor rotó y la respuesta no llegó, el teléfono se queda con el refresco viejo y el siguiente refresco es un reuso: se revoca. Eso solo se evita con respuesta (ver c′) |
| c′ | **El refresco no llega o su respuesta se pierde, y antes eso cerraba la sesión** | **Demostrada (doble)** | `test/identidad/refresco_sin_respuesta_test.dart` en rojo: `Expected: true Actual: <false>` (`h9-rb01-rojo.txt`) |
| d | El servidor revoca la sesión al cambiar el estado de KYC | **Descartada** | Los únicos `revocada_en` de sesión: refresco con cuenta no habilitada (`PuedeAutenticarse` admite `ACTIVO`, `PRE_REGISTRO`, `INCOMPLETO_KYC`, `PENDIENTE_VERIFICACION`), inactividad **de operador**, cambio de credencial, cambio de roles, reuso de refresco (`RenovarSesion.java`, `CredencialRepositorio.java:55`, `AccesosRepositorio.java:157`, `restricciones.sql:2097,2271`) |

## Contra TEST (sin tokens en la evidencia)

```text
$ curl -X POST …/sesion/refrescar -H 'Content-Type: application/json' -d '{"refresco":"<REFRESCO_INVALIDO>"}'
{"codigo":"AP-SES-01","mensaje":"Inicia sesion para continuar.","trazaId":"ee8a98af-…"}
HTTP 401
$ curl -X POST …/sesion/refrescar        (sin cuerpo)
{"codigo":"AP-SES-01",…}
HTTP 401
```

**No se pudo ejercitar el ciclo completo (ingreso, refresco válido, rotación, reuso)**: hace falta una cuenta
de TEST con contraseña y segundo factor. Las sintéticas `SINT-E2E-A/B` tienen la clave fuera del repositorio
(`%TEMP%\aportaya-s\cuentas-test.txt`, `despliegue/TEST.md`) y TOTP, y el alta real exige el código del correo,
que recién va a ser fijo cuando se cargue `CODIGO_CORREO_FIJO`. Queda **BLOQUEADO** hasta que haya una de las dos.

## Qué se corrigió

1. `Refrescador.intentar()` distingue **renovado**, **rechazado** (el servidor respondió) y **sin respuesta**.
   `cliente.dart` **solo cierra la sesión si el servidor rechazó**. Sin respuesta, la petición falla como
   error de red («revisá tu conexión»), que la pantalla deja reintentar.
2. El `Dio` del refresco usa los mismos plazos que el de la app.
3. Si la sesión se cae igual en medio de la verificación desde adentro, **se retoma**:
   `ResguardoDeVerificacion` guarda en memoria lo hecho por esa persona, la pantalla no borra las fotos si
   se fue porque se cayó la sesión, y al volver a entrar **la misma persona** sigue donde estaba (`volver`
   la lleva a `/identidad/verificar`). Si entra otra persona, se descarta y se borran los archivos.
   Prueba: `test/identidad/verificacion_retomada_test.dart` (correcto, límite e inválido).
