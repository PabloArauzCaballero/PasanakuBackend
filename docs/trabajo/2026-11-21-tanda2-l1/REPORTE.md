# Reporte — Tanda 2, lote L1 (`aportes` y `nucleo-financiero`)

> **AVANCE: 17 / 21 — 81,0 %.** Cierre 2026-12-09 (dec3-tanda2-2): +1 (H1.S1.M13 sellado, H1.S1.M5 contraída; nueva H1.S1.M16 TODO). Detalle en docs/trabajo/2026-12-09-dec3-tanda2-2/REPORTE.md.

- Actualizado: 2026-11-23 · Plan: [PLAN.md](./PLAN.md) · `dev`: `3debc917`; promoción a `test`: #498 (`5dca19d6`).
- PR hacia `dev`: #418, #430, #454, #456, #458, #461, #480, #483 y #488 están mergeados; #425/#447/#449/#455 fueron cerrados al consolidarse sus cambios en PRs mergeados. Sin PR abiertos de este lote. #498 promovió `dev` a `test`.
- Peldaño de evidencia por área:
  - `aportes` y `nucleo-financiero` (código): `TESTED`, con pruebas dirigidas en verde contra PostgreSQL 16 real local y controles negativos (mutantes) que fallan sin el cambio. No llega a `VERIFIED`: el camino HTTP de punta a punta con los servicios levantados no se ejercitó.
  - Integración con Testcontainers: las clases que levantan su propio contenedor (`AislamientoEsquemaTest`, `ArranqueTest`) quedan **NO COMPROBADAS: requieren Docker** (máquina de Pablo).

Cálculo del avance: 20 microtareas en el reporte (14 de H1 + 4 de H2 + L1.P01 + M10c agregado después). `HECHO` incluye los 10 anteriores más F1.L1.M01 (#480) y F1.L1.M10c (#488); M07 y M11 siguen `A MEDIAS`. F1.S4.M2 quedó `DESCARTADO` para L1 (no suma y se declara abajo).

## Completado

| ID | Qué se logró (observable) | Comando | Resultado |
|---|---|---|---|
| L1.M00 | Los logs de CU-10, CU-12 y CU-21 ya no escriben el importe. Un barrido por servicio lo impide en adelante. | `./gradlew :servicios:{aportes,nucleo-financiero}:testBarrido` | PASS. Con el código de `dev`, el barrido falla (control negativo). `evidencia/M00-logs-sin-importes.txt` · PR #418 |
| F1.L1.M03 | Un reverso necesita dos actos y dos tokens. `autorizadaPor` desaparece del contrato. La misma persona recibe 422 `AP-CU14-02`. La base lo exige con R-BIL-27. | `webTest ReversoCuatroOjosWebTest` (7/7) + `integrationTest` de 12 clases que reversan (76/76) + psql con `SET ROLE svc_nucleo_financiero` | PASS. El mutante sin la segunda firma hace fallar 2 pruebas. `evidencia/M03-*` · cambios incluidos en la pila mergeada por #454 (PR #425 cerrado sin merge) |
| F1.L1.M06 | La firma del webhook cubre `X-Timestamp`. Un reenvío con otro timestamp da `FIRMA_INVALIDA` y no escribe nada. | `test VerificadorDeFirmaWebhookTest` (12/12) + `integrationTest CU100WebhookTest` (9/9) | PASS. El mutante que firma solo el cuerpo hace fallar 4 pruebas. `evidencia/M06-firma-timestamp.txt` · PR #430 |
| F1.L1.M05 | El secreto del webhook de `aportes` sale de `APORTES_WEBHOOK_SECRETO`, sin valor por omisión. Si falta o es corto, el servicio no arranca. No queda ningún literal en `src/main`. | `test SecretoWebhookDeEntornoTest` (2/2) + grep | PASS. `evidencia/M05-secreto-webhook.txt` · PR #458 (antes #450). **Antes de desplegar hay que cargar la variable en Coolify.** |
| F1.L1.M04 | `nucleo-financiero` arranca con perfil productivo sin `@MockitoBean`. Instruir un retiro devuelve `AP-CU11-15 PROVEEDOR_DE_DESEMBOLSO_NO_CONFIGURADO`. | `ArranqueProduccionTest` contra la Postgres local (2/2) + `ProveedorDeRetiroNoConfiguradoTest` (2/2) | PASS. Sin el adaptador: «No qualifying bean». `evidencia/M04-desembolso-fail-closed.txt` · PR #461 (antes #451) |
| F1.L1.M13 | El sello del cierre diario cubre cuenta, fecha, moneda, saldos y el sello anterior. `primeraRuptura` señala el primer día alterado. | `test SelloDelDiaTest` (6/6) + `integrationTest CU51* CU15*` | PASS. El mutante con el sello viejo hace fallar 6 pruebas. `evidencia/M13-sello-cierre.txt` · PR #461 (antes #436) |
| F1.L1.M09 | Solicitud de reembolso, aprobación y alta de proveedor son idempotentes. La misma clave devuelve el mismo id y deja una sola fila, en serie y en concurrencia. R-BIL-28 y R-BIL-31 están en la base. | `integrationTest CU19IdempotenciaTest` (6/6) + `CU99IdempotenciaTest` (4/4) | PASS. Los mutantes hacen fallar 5 pruebas. `evidencia/M09-*`, `evidencia/M09b-*` · PR #447 y #456 |
| F1.L1.M12 | `reembolso`, `disputa_pago`, `conciliacion`, `excepcion_conciliacion` y `extracto_bancario` llevan moneda (R-BIL-29). Un reembolso de un pago en USD queda en USD. La conciliación anota la moneda del pago. | `integrationTest CU19MonedaTest` (3/3) + `CU132ConciliacionTest` (3/3) + migración sobre una base existente | PASS. Los mutantes fallan. `evidencia/M12-*`, `evidencia/M12b-*` · PR #449 y #454 |
| L1.P01 | Pedido de L2: `nucleo-financiero` deja de consultar la oferta de `entregas`. Se borraron el puerto, el cliente HTTP, el pago a tercero, el pacto y sus pruebas, y `pagarAlTercero` responde 410 `AP-CU13-10` sin efecto. | `test` + `webTest` (`pagoATerceroRetirado`) + integración CU12*/CU13* (95/97; las 2 restantes requieren Docker) | PASS. `evidencia/L2PEDIDO-retiro-ofertas.txt` · PR #461 |
| F1.L1.M10 | El bloqueo por autoridad guarda quién lo registró y lo levanta otra persona (R-BIL-32); el saldo vuelve en la misma transacción. Registrar y levantar exigen permisos propios (`BLOQUEO_AUTORIDAD_REGISTRAR` y `BLOQUEO_AUTORIDAD_LEVANTAR`) y existe la ruta `POST /billetera/bloqueos/{id}/levantamiento`. | `BloqueoAutoridadWebTest` (7/7) + CU17 contra la base (16/16) + dos siembras idénticas | PASS. El mutante hace fallar 5 de 7. `evidencia/M10-*`, `evidencia/M10b-*` |

## A medias

### F1.L1.M07 — BOLA en `aportes` (estado/reembolso #458; identidades de servicio #483, ambos en `dev` y `test`)
- **Qué anda:**
  - En `dev`: el estado de un participante ajeno y el reembolso de un pago ajeno devuelven 404.
  - Las lecturas internas (`morosos`, `primera-cuota` y `recaudo`) usan credenciales de servicio; `garantia` tiene su rol y configuración de servicio.
  - Lo prueban `IdentidadDeServicioWebTest` (17/17), las pruebas de los adaptadores y un mutante sobre el inventario de rotación. `test`, `webTest` y `testBarrido` están en verde en los cuatro servicios (`evidencia/M07b-*`).
- **Qué no anda:** el permiso transitorio `ENTREGA_EJECUTAR` sigue habilitando el recaudo hasta completar la validación en TEST.
- **Qué falta exactamente:** retirar ese permiso transitorio tras validar que los consumidores usan las credenciales de servicio en TEST. Las integraciones Testcontainers de `grupos`, `entregas` y `garantia` no corrieron localmente (Docker).
- **Dónde quedó:** #483 está integrado y promovido por #498; las credenciales y el chequeo previo a promoción fueron confirmados como listos.

## Cerrado desde el reporte original

### F1.L1.M10c — `GET /billetera/bloqueos` y bandeja de Cumplimiento (#488 y #493)
- **Qué anda:**
  - Contrato 1.4.0, aditivo, con paginación por cursor `(recibidoEn, id)` descendente, filtro por estado en lista blanca y respuesta mínima (sin número de oficio ni documento; el importe con la moneda de la cuenta).
  - `puedeLevantar` es falso para quien registró el bloqueo.
  - Lo prueban `BloqueoListadoWebTest` (14/14, matriz negativa) y `CU17ListadoTest` (4/4 contra PostgreSQL), con dos mutantes detectados. `CU17CuatroOjosTest` confirma contra la base que quien registra no levanta (`evidencia/BLOQUEOS-*`).
- **Estado:** endpoint integrado en #488; la bandeja de backoffice se integró en #493. Ambos están en `dev` y se promovieron a `test` con #498.

### F1.L1.M01 — Importe nunca negativo (PR #458 y #480, integrados en `dev` y `test`)
- **Qué anda:**
  - En `aportes` (ya en `dev`): `Importe` en reembolso y disputa, que da 400 `AP-VAL-01` con el campo. El cobro dejó de recibir el importe por el cuerpo en la operación nueva de M11.
  - En `nucleo-financiero.yaml` 1.3.0, `Importe` cubre los 13 campos de importe de las 11 entradas; un negativo da 400 `AP-VAL-01` con el campo.
  - Lo prueban: `ImporteDeEntradaTest`, que recorre el contrato; las pruebas web de recarga, transferencia y retención negativas; `webTest` 91/91; `integrationTest` en verde salvo 25 pruebas que necesitan Docker. Evidencia en `evidencia/M01b-importe-en-nucleo-financiero.txt`.
- **Estado:** el cambio del contrato de `nucleo-financiero` (#480) y las tres llamadas de la app quedaron integrados; promoción a `test` en #498. La compatibilidad Flutter fue parte de la integración. No quedan cambios de esta microtarea pendientes.

## A medias pendientes

### F1.L1.M08 — Hechos de dinero inmutables (PR #458 (antes #455), apilado sobre #454)
- **Qué anda:**
  - `pago`, `reembolso` y sus dos historiales de estado son append-only: trigger R-AUD-01 y `REVOKE UPDATE, DELETE` a `svc_aportes`, generados desde `APPEND_ONLY` (`scripts/modelo.py`).
  - El estado cambia agregando una fila de historial, y desde cada estado se sale una sola vez (R-BIL-30).
  - `AppendOnlyTest` 9/9. `UPDATE` como `svc_aportes` da `permission denied` y, como superusuario, `R-AUD-01`. Dos reversos concurrentes dejan una sola fila.
  - Integración de `aportes`: 141/144, y las 3 en rojo son las de Docker. El mutante hace fallar 5 pruebas. El humo del esquema da 0 FALLA.
- **Qué no anda:** `webhook_pasarela` sigue cambiando su estado con `UPDATE`.
- **Qué falta exactamente:** particionar `webhook_pasarela` por fecha, como `bitacora_evento`. Su retención es ELIMINAR a los 24 meses, y una tabla append-only solo se purga con DETACH + DROP de la partición. Después, sellarla y llevar su estado a `webhook_transicion` o `historial_estado_webhook`.
- **Dónde quedó:** la parte de pago/reembolso se integró en #458 y se promovió por #498; el cierre queda pendiente por `webhook_pasarela`.

### F2.L1.M01 — Consumidor de respaldo y cobertura empresarial (PR #461 (antes #452))
- **Qué anda:** el listener escucha solo `entregas.desembolso_acreditado`, y una prueba fija esos tópicos. `CAJA_EMPRESA` salió de la configuración y del compose.
- **Qué no anda:** quedan los mapeos `RESERVA_RESPALDO`, `POZO_GRUPO` y `DESEMBOLSO`, que apuntan a las cuentas 9.x.
- **Qué falta exactamente:** las cuentas del fondo del grupo del modelo A (F3) para reemplazar esas cuentas. Después, F2.L1.M02. También que L2 retire el productor en `garantia`.
- **Dónde quedó:** el retiro parcial se integró en #461 y se promovió por #498; las cuentas 9.x permanecen hasta la decisión/modelo pendiente de F3.

### F1.L1.M11 — El cobro no toma monto, canal ni referencia del cliente (parcial; app migrada en #460)
- Qué anda: fase de expansión del contrato (regla 98.1.3), `aportes.yaml` 1.1.0. La operación nueva `pagarCuotaConSaldo` (`POST /aportes/obligaciones/{id}/pago-con-saldo`) no admite campos: con cualquiera responde 400 `AP-VAL-02`. El servidor cobra el pendiente leído en la misma transacción, por `BILLETERA_MOVIL` y con la referencia que él mismo fija. La operación vieja `cobrarAporte` responde 422 `AP-CU21-10` ante un canal que no sea el saldo, un recargo, un proveedor o `esManual`, y 422 `AP-CU21-02` si el monto difiere del pendiente; el reintento con la misma clave devuelve el pago original. Lo prueban `PagoConSaldoWebTest` (21/21), `CU21PagoConSaldoTest` (6/6, contra PostgreSQL) y tres mutantes que hacen fallar las pruebas. Regresión de `aportes` en verde salvo 3 pruebas que necesitan Docker. Evidencia en `evidencia/M11-cobro-sin-confianza-en-el-cuerpo.txt`.
- Qué no anda: `cobrarAporte` todavía acepta `monto` (aunque lo compara con el pendiente) y sigue en el contrato.
- Qué falta exactamente: contraer el contrato y borrar la operación antigua, una vez confirmado el uso migrado de `pagarCuotaConSaldo`.
- Dónde quedó: la app migró en #460 y fue promovida a `test` por #498; el trabajo de contracción sigue pendiente.

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| F2.L1.M02 | TODO | Depende de F3: el árbol 9.x lo usan `POZO_GRUPO` y `DESEMBOLSO`, que asientan el desembolso vigente. Sacarlo antes rompe ese asiento. |
| F2.L1.M03 | TODO | Depende de F1.L1.M11 (el contrato del cobro deja de llevar `canal`) y de que la app (L6) no ofrezca los canales retirados. |
| F2.L1.M04 | TODO | Necesita el evento de apertura de período de `grupos` (L3) y su pacto, o un trabajo con ShedLock, y el ADR de inicio automático (F0·ADR-054). |
| F1.S4.M2 | DESCARTADO para L1 | Vive en `grupos` (F1.L3.M03, lote L3): el `LIMIT 1` está en `ConsultasRepositorio.usuarioDelAlias`. La parte de `nucleo-financiero` (rechazar un destino ambiguo) depende del contrato nuevo que defina L3. |

## Evidencia
Índice de `evidencia/`, con comandos y salidas literales:
- `M00-logs-sin-importes.txt`: barrido y control negativo.
- `M03-pruebas.txt`, `M03-r-bil-27.sql`, `M03-r-bil-27-psql.txt`: reverso. Pruebas web e integración, más las invariantes con el rol de la app.
- `M06-firma-timestamp.txt`: firma del webhook, vector `openssl` y mutante.
- `M13-sello-cierre.txt`: sello encadenado y mutante.
- `M07-bola-aportes.txt`: matriz negativa y mutante.
- `M01-importe-api.txt`: importes negativos y mutante.
- `M09-reembolso-idempotente.txt`: idempotencia en serie y concurrente, más la migración sobre una base existente.
- `M09b-idempotencia-aprobacion-proveedor.txt`: aprobación y alta de proveedor, con mutantes.
- `M12-moneda-reembolso.txt` y `M12b-moneda-conciliacion.txt`: moneda al lado del importe, migración y mutantes.
- `L2PEDIDO-retiro-ofertas.txt`: retiro del consumidor de ofertas y del pacto con `entregas`.
- `M10b-permisos-y-levantamiento.txt`: semillas idempotentes, ruta y matriz negativa.
- `M11-cobro-sin-confianza-en-el-cuerpo.txt`: contrato 1.1.0, pruebas web y de integración, mutantes, verificadores e impacto en la app.
- `M10-bloqueo-autoridad.txt`: cuatro ojos, liberación de la retención y mutante.
- `M08-hechos-inmutables.txt`: sellado, historial, concurrencia, humo del esquema y mutante.
- `M05-*`, `M04-*`, `F2M01-*`: secreto del webhook, desembolso fail-closed y consumidor de respaldo.

## No cubierto
- **Integración con Testcontainers.** Las pruebas Java corrieron contra PostgreSQL 16 local, con el gancho `APORTAYA_TEST_DB_URL`, el mismo de `BaseDeCU04` de identidad. Lo agregué a `BaseDeBilletera` (#425) y a `BaseDeAportes` (#430). Las clases que levantan su propio contenedor no corrieron.
- **RLS desde Java.** La conexión de prueba es como superusuario. Las invariantes nuevas se probaron con `psql` y `SET ROLE`.
- **Cobertura jacoco local.** Maven Central respondió 429 y no la pude correr. La mide el CI.
- **Camino HTTP de punta a punta** con los servicios levantados: no se ejercitó.

## Desvíos del plan
- F1.L1.M03 usa una tabla nueva, `solicitud_reverso`, y no el estado `SOLICITADO` de `reverso_transaccion`. El motivo: R-SEG-04 (sección compartida de `Restricciones.md`) exige `autorizada_por NOT NULL` en esa tabla. Precedente: `solicitud_cierre_billetera`.
- F1.L1.M01 no cambió el tipo `Dinero` de las entradas de `nucleo-financiero`, para no romper la compilación de la app (L6).
- F1.L1.M07 se acotó a estado y reembolso. El resto cruza servicios.
- #447 va apilado sobre #425 porque los dos agregan una regla R-BIL y suben la misma cifra.
- F1.L1.M08 usa el nombre `historial_estado_*`, el patrón de `historial_estado_entrega`, y no `*_transicion` como decía el anexo (regla 00.1.4). `webhook_pasarela` queda fuera: hay que particionarla primero.
- F1.L1.M08 actualizó a mano la cifra fija de `sql/50_verificacion/prueba_humo.sql`, de 47 a 51 tablas selladas. Es un archivo escrito a mano que el generador conserva, y el propio archivo pide subir esa cifra con `APPEND_ONLY`. Lo declaré en #455.
- F1.L1.M12 deja las columnas nullable (fase expandir, regla 97.3.5). El anexo pedía `NOT NULL`; contraer va después de rellenar las filas viejas.
- `CU19Test.concurrencia` se actualizó al requisito de M09: el reintento del mismo aprobador recibe la misma respuesta. Conserva la aserción de efecto único y el rechazo para otra persona.
- L1.P01 borró pruebas que ejercitaban la compra del mercado, una función eliminada por el negocio (D-L2-1). La justificación escrita está en #461 (regla 80.5.5).
- Archivos compartidos tocados, todos mecánicos o derivados, cada uno declarado en su PR:
  - cifras de tablas, restricciones y entidades en `README.md`, `planes/*` y `docs/Seguridad.md`;
  - una línea en `COLUMNAS_AGREGADAS` de `scripts/generar_ddl.py`;
  - catálogo de datos y notas de `docs/Modelos` regenerados;
  - ejemplos de `packages/simulado` para el contrato del reverso.

## Riesgos residuales
- **CI de #418, `Los cinco corredores`.**
  - Primera corrida: `plataforma:gateway` `ArranqueRateLimitGatewayTest` es intermitente, porque depende del tiempo de reposición del balde. Al relanzar el job pasó.
  - Re-ejecución: `servicios:entregas` cobertura de ramas 0,70 < 0,71.
  - Ninguno de los dos módulos lo toca el PR. Los dejo registrados para los dueños de `plataforma` y de L2. No bajé umbrales ni subí timeouts.
- **CI de #436, #441 y #445.**
  - `Los cinco corredores` falla por la misma cobertura de ramas de `servicios:entregas` (0,70 < 0,71). Ninguno de esos PR toca `entregas` (L2).
  - #445 tuvo además un rojo EXTERNAL en `Dependencias, secretos e imagen`: el repositorio de plugins de Gradle no resolvió `kotlin-stdlib:2.4.0`.
  - No bajé umbrales. Para el dueño de L2.
- **`CU40Test` de `nucleo-financiero`.** En local falla con `fn_lim_evaluar` también sin mis cambios (verificado con `git stash`): es previo.
- **`webhook_pasarela` sigue mutable.** Particionarla choca con la unicidad `uq_webhook_idem`, porque en una tabla particionada el `UNIQUE` debe incluir la clave de partición. La deduplicación tendría que vivir en una tabla aparte. Es una decisión de diseño a registrar antes de F1.L1.M08 parte 2.
- **Fallo cerrado de `grupos`.** Con #441, `grupos` recibe 404 cuando pide el estado de otra persona: la contraparte de una permuta o el titular en un traspaso. Cae a «no al día» (falla cerrado). Esas rutas están decididas para eliminarse (tanda 7).
- **Filas viejas.** Las filas de `saldo_diario_billetera` cerradas antes de #436 tienen el sello viejo. Si se verifica la cadena sobre ellas, aparece una ruptura en el primer día nuevo.

## Decisiones y ambigüedades
- **AMB-L1-3** (bloqueo judicial como acción humana, con dos personas): supuesto del anexo. Confirmar con Cumplimiento antes de F1.L1.M10.
- **Idempotencia de la aprobación por estado + actor:** no se persiste el valor del `Idempotency-Key` de la aprobación. La unicidad la da la única salida de `SOLICITADO` (R-BIL-30). Confirmar con Pablo si quiere la clave guardada.
- **Clave de alta reusada para otro código:** responde `AP-CU99-01`; no hay un código propio en el catálogo de CU-99. Confirmar si se agrega uno.
- **Permiso para solicitar un reverso:** se usa `REVERSO_AUTORIZAR` para los dos actos. No existe `REVERSO_SOLICITAR` en el catálogo, que es compartido. `CuatroOjos` garantiza que sean dos personas. Confirmar con Pablo si quiere un permiso separado.


## Cierre 2026-12-08 (sesión autónoma, rama `claude/cierre-tanda2-20261208`)

Triage contra `origin/dev` `efe586a58`. Entorno: PostgreSQL 16 local en 5433 con `sql/aplicar.sql` (para `generateJooq`) y `dockerd` local con Testcontainers `postgres:16` (RYUK desactivado). Peldaño: `TESTED` por microtarea cerrada (tests dirigidos con salida en `evidencia/`); no `VERIFIED` (sin despliegue ni UI real). Evidencia nueva: archivos `evidencia/cierre-20261208-*` y los nombrados en cada fila del PLAN.

Cierre 2026-12-08: +2 (H2.S1.M1, H2.S1.M5). Siguen A MEDIAS H1.S1.M3/M5/M13 y TODO H2.S1.M3/M4.
