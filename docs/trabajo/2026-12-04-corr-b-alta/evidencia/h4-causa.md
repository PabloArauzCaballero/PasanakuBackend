# H4 — Por qué el alta se trababa con un aviso de sesión

## Hechos (con ruta)

1. **El alta no tiene sesión.** Todas sus llamadas van a rutas públicas: `@Publico` en
   `servicios/identidad/.../UsuariosController.java:235,250,261,276` (alta, pedir y confirmar el
   código, borrador), `ExpedienteController.java:88,123` (fotos y estado con `Token-De-Alta`) y
   `servicios/cumplimiento/.../CumplimientoController.java:157` (contratos vigentes).
2. **Una ruta pública responde 401 si llega con un token inválido.** La cadena de seguridad de los
   servicios (`plataforma/comun-web/.../ConfiguracionDeSeguridad.java`) usa
   `oauth2ResourceServer(jwt)`: el filtro del bearer valida la cabecera `Authorization` antes de
   que se decida si la ruta es pública. Comprobado contra TEST el 2026-12-04 (sin datos de nadie):

   ```text
   $ curl -s -o /dev/null -w "vigentes sin token %{http_code}\n" https://api.aportaya.161.97.85.216.sslip.io/api/v1/cumplimiento/contratos/vigentes
   vigentes sin token 200
   $ curl … -H "Authorization: Bearer eyJhbGciOiJSUzI1NiJ9.eyJzdWIiOiJ4In0.invalida" …/cumplimiento/contratos/vigentes
   vigentes con bearer invalido 401
   $ curl … -X POST -H "Authorization: Bearer …invalida" -d '{}' …/usuarios/verificaciones/correo
   POST verificaciones/correo cuerpo vacio, bearer invalido 401
   $ curl … -X POST -d '{}' …/usuarios/verificaciones/correo
   POST verificaciones/correo cuerpo vacio, sin bearer 400
   ```

3. **La app mandaba el token guardado aunque la sesión fuera anónima.**
   `apps/movil/lib/dominio/cliente.dart` (`_TrazaYSesion.onRequest`) leía `tokenDeAcceso()` del
   almacén y, si había algo, ponía `Authorization: Bearer …`, sin mirar el estado de la sesión.
4. **La sesión puede quedar anónima con tokens guardados.** `Sesion.hidratar`
   (`apps/movil/lib/proveedores/sesion.dart`) pasa a `anonima` si leer el almacén lanza, **sin
   borrar nada** (no puede: el almacén no responde). En iOS el llavero se guarda con
   `KeychainAccessibility.unlocked_this_device` (`infraestructura/ios/almacen_seguro_ios.dart`):
   no se puede leer con el teléfono bloqueado. Un arranque con el llavero no disponible deja la
   sesión anónima y, cuando el teléfono se desbloquea, el token viejo vuelve a leerse en cada
   petición. Además el llavero de iOS **sobrevive a desinstalar la app**.
5. **Sin salida.** Con el 401, el interceptor intenta refrescar (`Refrescador`), el refresco del
   token viejo falla, y `Sesion.cerrar` **no hace nada si la sesión ya es anónima**
   (`if (_estado == EstadoDeSesion.anonima) return`): el token sobrante sigue ahí y cada
   reintento vuelve a dar 401. La pantalla muestra el texto del 401 sin código propio
   (`dominio/errores.dart`: «Tu sesión venció. Volvé a ingresar.»), y el alta no avanza nunca.

## Reproducción

`apps/movil/test/identidad/alta_sin_credencial_sobrante_test.dart`, con el servidor simulado
como TEST (401 a un bearer inválido, 202 sin bearer). Salida en rojo: `h4-01-rojo.txt`.

## Hipótesis descartadas

- *Un token parcial del propio alta que vence*: el alta no abre sesión; el `tokenDeAlta` viaja en
  la cabecera `Token-De-Alta`, no en `Authorization`, y un rechazo ahí es 403, no 401
  (`identidad.yaml`, `/usuarios/{usuarioId}/documentos`).
- *El gateway exige JWT*: no tiene Spring Security (`plataforma/gateway/build.gradle.kts`) ni
  plugin de JWT (`scripts/generar_gateway.py`).
- *El candado al volver de segundo plano*: ya arreglado en el #586 (no bloquea sin sesión).

## No demostrado

Qué dejó el token sobrante en el teléfono de Pablo (llavero no disponible al arrancar, un build
anterior, una desinstalación). No hay teléfono ni registro del dispositivo: el mecanismo de 3–5
es el que el código permite y el que TEST confirma; queda para confirmar con Pablo en TestFlight 4.

## Corrección

Con la sesión anónima el interceptor **no manda** el token guardado ni intenta refrescar: una
persona sin sesión nunca habla con el servidor como si tuviera una. El token sobrante se deja
donde está (si es de una sesión real, el próximo arranque con el llavero disponible la restaura
y el candado la protege). Con la sesión activa nada cambia.
