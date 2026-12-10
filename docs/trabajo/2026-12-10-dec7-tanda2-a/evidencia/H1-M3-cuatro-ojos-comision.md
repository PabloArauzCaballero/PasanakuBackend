# H1.S1.M3 — Devolución de comisión con cuatro ojos reales (dec7)

Supuesto a confirmar con Pablo: cuatro ojos = solicitante ≠ autorizante, en dos peticiones con su propio token (P-13). El rechazo de la misma persona sigue el estándar de la plataforma (`CuatroOjos`, 422 `AP-CU33-04`), no 403 como decía el anexo L5 (decisión: coherente con `solicitarReverso/autorizarReverso`, `plataforma/comun-web/docs/cuatro-ojos.md`).

## Qué cambió
- Esquema: `devolucion_comision.solicitada_por` (NULL), `autorizada_por` pasa a NULL; `ck_devolucion_comision_cuatro_ojos`, `ck_devolucion_comision_autorizante` (R-TAR-22). `generar_ddl.py` «Sin pendientes».
- Contrato `tarifas` 3.0.0 (incompatible, sin consumidores en el repo salvo el catálogo de operaciones): `devolverComision` → `solicitarDevolucionDeComision` (201 SOLICITADA); `autorizadaPor` sale del cuerpo; nueva `autorizarDevolucionDeComision` (`POST /comisiones/devoluciones/{id}/autorizacion`, 200).
- `CU33DevolverComision`: `solicitar` / `solicitadaPor` / `autorizar`. Precondición de estado en el `UPDATE … WHERE estado='SOLICITADA'`; candado por devengo; tope vuelto a comprobar al autorizar.

## Salidas
```
:servicios:tarifas:integrationTest --tests '*CU33*'   BUILD SUCCESSFUL
CU33CuatroOjosTest   tests=7 failures=0 errors=0
CU33Test 5 · CU33IdempotenciaTest 7 · CU33RechazosTest 6 · CU33RolRealTest 2 · CU33CuadreTest 3 · CU33TopeConcurrenteTest 2 → failures=0 errors=0
:servicios:tarifas:webTest                              BUILD SUCCESSFUL (autoriza otra persona 200; misma persona 422 AP-CU33-04; sin permiso 403; sin token 401; autorizadaPor en el cuerpo 400)
python3 scripts/verificar_criterios.py                  Sin divergencias entre la boveda y el codigo.
```
Correcto / límite / inválido: ver `CU33CuatroOjosTest` (solicitar no mueve nada; otra persona autoriza → 1 nota, 1 evento, solicitante ≠ autorizante; autorizar 2–3 veces → misma nota/CUF, 1 nota, 1 evento; dos solicitudes que juntas pasan lo cobrado → la segunda AP-CU33-01; misma persona AP-CU33-04; inexistente AP-CU33-05; la base rechaza `autorizada_por = solicitada_por` y EJECUTADA sin autorizante).

## Sin cubrir
- «Sin descuentos» (retirar `descuento`/`exentoTotal`/segmento de `devengarComision`) y retirar `POST /comisiones/devengos/{id}/cobros`: dependen del consumidor por evento (F3.L5.M37), que no existe; sin él se quitaría la única vía de cobro. Queda registrado, no hecho.
- Evidencia 91.6 completa (asiento, cuadre, reversa) de la devolución no se rehízo: el contra-asiento y el cuadre siguen en `CU33CuadreTest` (3/0).
- Moneda de `devolucion_comision` (columna `moneda`) no se tocó.
- Prueba visual / consumidores web: ninguno consume la operación.
