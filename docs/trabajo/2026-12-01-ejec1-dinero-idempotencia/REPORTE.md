# Reporte — EJEC1: reembolso con monto no positivo (B-01) y `clave_idempotencia` en tablas de dinero (B-02)

> **AVANCE: 55 / 55 — 100,0 %.** (20 primera entrega + 8 ronda REV-1 + 6 EJ1-N1 + 7 segunda vuelta REV-1 + 3 EJ1-N2 + 5 B-39 + 6 tercera vuelta REV-1)

- Fecha: 2026-12-01 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mvp-ejec1-dinero-idempotencia` (base `dev` @ `da44e755`)
- Peldaño de evidencia alcanzado: `TESTED` en backend (tests dirigidos + regresión de los 5 servicios contra PostgreSQL real, gates de bóveda y deriva en verde). No `VERIFIED`: no se ejercitó el camino HTTP de punta a punta con el servicio levantado ni Kafka real, ni la caída del dependido (regla 98.8.4); ver No cubierto
- Base de datos de las pruebas: PostgreSQL 16 real (Testcontainers `postgres:16` con `sql/aplicar.sql` de esta rama;
  la imagen se bajó de `mirror.gcr.io` porque Docker Hub respondía 429). Esquema aplicado además a mano en un
  `postgres:16` en el puerto 5433 (base de `dev` migrada con esta rama).

## Resumen en una línea por ítem del encargo

| Ítem | Estado real en `dev` | Qué se hizo |
|---|---|---|
| B-01 `-50.00` | Ya resuelto (F1.L1.M01): 400 `AP-VAL-01` | Re-ejecutado en verde; documentado el 400 en `aportes.yaml` |
| B-01 `0.00` | **Hueco**: pasaba el patrón y moría en `ck_reembolso_monto` como 422 genérico `AP-BD-03` | CU-19 lo rechaza con `AP-CU19-02` antes de la base (probado contra Postgres real); el mapeo a HTTP 422 se observó con MockMvc y el caso de uso mockeado (R1-04), no con el servicio levantado |
| `aportes.reembolso` | Ya resuelto (F1.L1.M09): columna, `uq_reembolso_clave`, CU-19 | Re-ejecutado en verde (serie y 8 hilos) |
| `tarifas.devengo_comision` | Ya resuelto: `NOT NULL` + `uq_devengo_idem` + CU-31 | Re-ejecutado en verde |
| `nucleo_financiero.retencion_saldo` | Sin columna, pero sus 3 escritores son idempotentes aguas arriba | Demostrado con tests, **sin** agregar columna |
| `tarifas.devolucion_comision` | **Faltaba**; el controlador descartaba el `Idempotency-Key` | Columna + `uq_devolucion_comision_clave` + CU-33 + captura (mismo id) |
| `garantia.movimiento_fondo` | **Faltaba**; dedupe solo por `eventoId`: el mismo recargo con otro `eventoId` acreditaba dos veces (rojo reproducido) | Columna + `uq_movimiento_fondo_clave` + clave derivada del hecho + captura |
| `garantia.abono_recuperacion` | Faltaba; **sin escritor** en el código | Columna + `uq_abono_recuperacion_clave` (guarda de esquema) |
| `entregas.deduccion_entrega` | Faltaba; **sin escritor** en el código (A6) | Columna + `uq_deduccion_entrega_clave` (guarda de esquema) |

## Réplica de la CI antes de entregar (regla nueva de la orquestadora)
`ci_pasos.sh` (de `claude/mvp-ejec7-importe-con-moneda`, corrido desde el scratchpad, sin commitearlo) sobre el árbol
commiteado → **`FALLOS: ninguno`** (`evidencia/CI-pasos.txt`). La primera corrida falló en `verificar_seguridad.py`
por dos cosas de este trabajo: la cifra de restricciones en `docs/Seguridad.md` (194 → 199) y SQL armado con `+` en
6 líneas de tests propios (prohibición 2); se pasaron a text blocks con parámetros y los tres servicios afectados se
re-ejecutaron con `--rerun` (378 + 206 + 191 PASS, `evidencia/CI-reverificacion-tests.txt`).

## Tercera vuelta de REV-1 (`claude/mvp-rev1-dinero` @ b6582622) · 2026-12-02

| Hallazgo | Sev. | Qué se hizo | Evidencia |
|---|---|---|---|
| R3-03 | ALTA | RLS (ENABLE + FORCE, políticas `TO rol_aplicacion`) en `descargo_participante`, `historial_estado_incumplimiento` y `evidencia_incumplimiento`, escrita en `docs/Restricciones.md` (bloque R-GAR-16) → `scripts/extraer_sql.py`. Lectura: titular de SU expediente (`registro_incumplimiento.usuario_id`) o privilegiado/sistema. Inserción del titular: solo su descargo, `PRESENTADO` y sin resolver. `UPDATE`/`DELETE` y escrituras de historial/evidencia: solo privilegiado o sistema. Trigger `tg_descargo_no_autoresuelto` (SECURITY DEFINER, `search_path` fijo): `resuelto_por` nunca es el imputado, ni con rol privilegiado. QUIÉN resuelve no cambió (P-12) | `evidencia/H9.S1-r303-descargo.txt`: rojo 9 → 6 PASS / 3 FAIL (`UPDATE` del imputado = 1 fila; ajeno lee 2 filas; sin excepción); verde CU25* 23/23 con `svc_garantia` (auto-aceptación 0 filas y sigue PRESENTADO; ajeno 0 filas; titular lee; R-GAR-16 rechaza; presentar y resolver OK) |
| R3-02 | MEDIA | El listado de B-39 usa `participanteEsDemostradamenteDelUsuario` (`orElse(false)`): inexistente, ajena sin obligaciones y ajena con obligaciones → vacío → 404, misma respuesta. OpenAPI (404 de `listarMisObligacionesAbiertas`) actualizado | `evidencia/H9.S2-r302-listado.txt`: rojo 11 → 9/2 (inexistente y ajena-sin-obligaciones devolvían página vacía = 200); verde 11/11 |
| R3-02b | — | **Registrado, no cambiado:** `consultarEstadoDelParticipante` (CU-21, previo a B-39) sigue con `participanteEsDelUsuario` (`orElse(true)`), cuya semántica documentada es «sin obligaciones = al día en cero». Distingue «ajena con obligaciones» (404) de «inexistente o sin obligaciones» (200 en cero): el mismo oráculo, más débil. Cerrarlo cambia el contrato (el titular sin obligaciones pasaría a 404). `DECISION_REQUIRED` → Pablo / orquestadora | — |
| R3-05 | BAJA | `HechosDeGruposPorHttp.admisibilidad`: todo lo que no sea un 200 legible y completo → vacío → `AP-CU21-07`; un 5xx ya no sale como `AP-DOM-01` con el nombre del dependido, ni un cuerpo roto como 500; un campo ausente no se completa con `false`. El circuito sigue contando el 5xx como fallo. Test nuevo del adaptador real contra servidor HTTP local (`DependidoDeEnsayo`, doble declarado): correcto, límite (no es del usuario; campos de más) e inválido (4xx, 5xx, cuerpo roto/incompleto, lento, apagado, circuito abierto) | `evidencia/H9.S3-r305-adaptador.txt`: rojo 9 → 6/3 (`ErrorDeDominio: ... respondio 500`); verde 9/9. Vacío → AP-CU21-07: `CU21ObligacionesDelParticipanteTest.gruposCaido` PASS |
| R3-04 | BAJA | **Registrado (`DECISION_REQUIRED`), no cambiado:** ningún endpoint devuelve `reportado_por` ni `nota_gestor` al imputado (solo `ExpedienteRepositorio` los escribe), pero a nivel de base la política de lectura del titular sobre `registro_incumplimiento` le deja leer todas las columnas. Restringirlo exige vista o permisos por columna, y antes una decisión de negocio: en debido proceso (regla 91.4) el imputado puede tener derecho a conocer quién lo reportó. A confirmar con Pablo | — |
| CI y regresión | — | `ci_pasos.sh` → «FALLOS: ninguno»; regresión de los 5 servicios con `--rerun-tasks`: aportes 390, tarifas 206, garantia 194, nucleo-financiero 733, entregas 191 → **1714/1714 PASS** | `evidencia/H9.S5-ci-y-regresion.txt` |
| R1-08 | BAJA | Sin cambios sobre lo ya entregado: CU-29 cerrado (`FONDO_YA_DEVUELTO`); **R1-08b** queda registrado con ID (AP-CU19-02 con 5 significados; separarlo es cambio de contrato de `aportes` + bóveda) | sección «Segunda vuelta» |

## B-39 · lectura de las obligaciones de quien paga (`aportes`) · 2026-12-02

Pedido de la orquestadora (hallazgo de EJEC-3, propuesta `contrato-propuesto-obligaciones.yaml` en
`claude/mvp-ejec3-movil-ciclo` @ 90a39346). La app no podía pagar: no había lectura de las obligaciones propias.

- **Contrato** (`aportes.yaml`): `GET /aportes/obligaciones/{obligacionId}` (`consultarMiObligacion`) y
  `GET /aportes/participantes/{participanteId}/obligaciones-abiertas` (`listarMisObligacionesAbiertas`, `limite` 1..60,
  cursor `despuesDe`+`despuesDeId` por (vencimiento, id)). Schemas `ObligacionDelParticipante` (obligacionId, grupoId,
  periodoId, tipo, `pendiente` = `saldo_pendiente` con su moneda, estado, vence) y `PaginaDeObligaciones`.
  `@Permiso("BILLETERA_VER")`, como `consultarEstadoDelParticipante`.
- **Diferencias con la propuesta de EJEC-3**: lo ajeno es **404** sin cuerpo (no 403), por el patrón F1.L1.M07 del
  contrato; `nombreDelGrupo` **no** se devuelve (dato de `grupos`, regla 98.1; la app lo tiene de
  `GET /grupos/participaciones`); el listado es una página con cursor (no un arreglo suelto); se agregan `periodoId` y
  `tipo`; `vence` no es nulo (la columna es NOT NULL).
- **Propiedad**: `obligacion_aporte` no tiene `usuario_id` (sin RLS de titular); la pertenencia la afirma `grupos` con
  `PertenenciaDelParticipante` (fuera de la transacción, falla cerrado `AP-CU21-07`). "Abierta" = la misma definición que
  `EstadoDelParticipanteRepositorio`.
- **Pruebas**: `CU21ObligacionesDelParticipanteTest` (8, PostgreSQL real con **todas las conexiones en `svc_aportes`**;
  control `current_user = svc_aportes`): saldo exacto (500 + 25 − 100 = 425.00 BOB), ajena e inexistente vacías,
  abiertas ordenadas sin PAGADO/ANULADO, dos páginas sin repetir, `grupos` caído → `AP-CU21-07`.
  `ObligacionesDelParticipanteWebTest` (6): 200 sin `participanteId` en la respuesta, 404 ajena sin cuerpo,
  401/403, 400 por límite 0/61 y cursor incompleto. Evidencia `H8.S1-b39-tests.txt`.
- **Artefactos**: clientes Angular/Dart regenerados (`generarClientes`; versionado solo el índice Dart, +8 exports),
  Postman (`aportes` colección y humo; y `tarifas`, que arrastraba la descripción de la ronda 1 sin regenerar), catálogo
  de operaciones (`servicios/auditoria/.../catalogo-operaciones.json` y `apps/backoffice/.../operaciones.json`,
  **generado, fuera del alcance de archivos original: declarado**). El gateway ya enruta `/api/v1/aportes/**`.
  Gates (`verificar_pruebas_web`, `inventario_endpoints --check`, `verificar_contratos_limites` con 0 hallazgos en
  `aportes`, `verificar_criterios`, `verificar_boveda`, `validar_flujos`) exit 0. Regresión 1699/1699 con `--rerun`.
- **No cubierto**: `grupos` real (la pertenencia se ejercitó contra un doble declarado en sus tres niveles; queda
  verificar contra `grupos`); HTTP de punta a punta con los servicios levantados; el consumo desde la app
  (`apps/movil`, de EJEC-3).

## EJ1-N2, parte de debido proceso (regla 91.4) · 2026-12-02

El imputado no veía su propio expediente con el rol real: `registro_incumplimiento` caía en «denegar por omisión» de
`fn_seg_aplicar_rls()` y `presentarDescargo` le respondía «Ese expediente no existe» (rojo reproducido con
`svc_garantia`). Cambio mínimo en la fuente (`docs/Restricciones.md` → `extraer_sql.py`): `registro_incumplimiento`
entra en `lectura_por_titular` — el titular LEE su fila por `usuario_id`; escribir sigue siendo de privilegiados o del
sistema. `descargo_participante` no lleva `usuario_id` (sin RLS): no necesitó cambio.

| Comprobación (rol real `svc_garantia`) | Resultado |
|---|---|
| El imputado presenta su descargo | rojo («no existe») → verde, 1 descargo |
| Otro participante | no lo ve (0 filas) ni le presenta descargo («no existe») |
| El imputado intenta resolverse a sí mismo | `AP-CU25-05`; y un INSERT en `registro_incumplimiento` como titular → `new row violates row-level security policy` |
| `psql` sobre semillas dev | titular=1, otro participante=0, BACKOFFICE=1 |

**Sigue abierto (P-12, `DECISION_REQUIRED`)**: quién RESUELVE el descargo — el endpoint pide `GRUPO_ADMINISTRAR`
(organizador) y la RLS solo deja ver a privilegiados; un organizador seguiría viendo «no existe». No se tocó.
Evidencia: `evidencia/H7-ej1n2-titular.txt`, `evidencia/H7-regresion.txt` (1685/1685 con `--rerun`), `evidencia/H7-gates.txt`.

## Segunda vuelta de REV-1 (`claude/mvp-rev1-dinero` @ 4adf0334) · 2026-12-02

| ID | Sev. | Qué se hizo | Evidencia |
|---|---|---|---|
| REV1-R2-01 | Alta (preexistente) | Reproducido con `svc_tarifas` y `app.rol = RESPONSABLE_RIESGOS` (único rol con `REVERSO_AUTORIZAR` en las semillas): **`notaCreditoId=null`, 1 devolución, 0 notas** — la plata salía sin papel. Arreglo mínimo: `DevolucionRepositorio.facturaDe` lee **esa** factura como sistema (`Datos.comoSistema`, patrón ya usado en `RetencionRepositorio`), dentro de un caso de uso que ya exigió el permiso; **no** se amplió `pol_factura_electronica_titular` (le abriría toda la tabla a ese rol en cualquier lectura). Y la devolución sin factura **falla** con `AP-CU33-03` (`detalle.motivo = SIN_FACTURA`) sin escribir nada (ambigüedad A5). Después: nota emitida (1 devolución, 1 nota). Paso token → `ContextoSesion.rol`: `ComisionesControllerWebTest` con un `Jwt` de `RESPONSABLE_RIESGOS` (spring-security-test, sin firma, conversor y `SesionDeLaPeticion` reales) → el caso de uso recibe ese rol; `ContextoSesion.rol` → `app.rol` lo ejercita `CU33RolRealTest` | `evidencia/H6.S1-r201-nota-credito.txt` |
| REV1-R2-04 | Baja (preexistente) | Reproducido: 4 `presentarDescargo` simultáneos → **2 descargos**. `presentarDescargo` toma el candado del expediente (`expedientes.bloquear`) → 1 descargo | `evidencia/H6.S2-r204-descargo.txt` |
| REV1-R2-03 | Baja | Plan de contracción ensayado en una base sembrada con `dev` y migrada (ver abajo). Además el `CHECK` se escribe como «agregar solo si no existe» (`DO $$ … IF NOT EXISTS`): re-aplicar `aplicar.sql` ya no deshace un `VALIDATE` (verificado ×2) y en una base nueva se crean los cuatro `NOT VALID` | `evidencia/H6.S3-ensayo-backfill.txt` |
| R1-08 | Baja | CU-29 cerrado en la ronda anterior (`detalle.motivo = FONDO_YA_DEVUELTO`). **R1-08b** (registrado, no corregido): `AP-CU19-02` sigue cubriendo 5 significados; separarlo exige códigos nuevos en bóveda y contrato (cambio de contrato de `aportes`) | — |
| REV1-R2-02 | — | ERP fuera del alcance (instrucción de la orquestadora): no se tocó | — |
| **EJ1-N2 (ampliado)** | preexistente · `DECISION_REQUIRED` | Con `svc_garantia`, la RLS de `registro_incumplimiento` depende solo de `app.rol`: `PARTICIPANTE` → 0 filas, `ORGANIZADOR` → 0, `BACKOFFICE` → 1. El **imputado no ve su propio expediente**: `presentarDescargo` (que hace el participante) y `resolverDescargo` (permiso `GRUPO_ADMINISTRAR`) fallarían en producción con «Ese expediente no existe». No corregido: decidir quién ve y gestiona un expediente es de negocio/seguridad | `evidencia/H6-ej1n2-rls-expediente.txt` |

### Plan de contracción de `clave_idempotencia` (R2-03, regla 97.3.5), ensayado
Estado actual (expandir): columna NULL + `UNIQUE` parcial + `CHECK … NOT VALID` → toda fila nueva lleva clave; las
viejas quedan. En una base sembrada con `dev` y migrada: 7 movimientos de fondo y 1 deducción sin clave.
1. **Migrar** las tablas que admiten `UPDATE`: `deduccion_entrega` y `devolucion_comision` →
   `UPDATE … SET clave_idempotencia = 'legado|' || id WHERE clave_idempotencia IS NULL` (no toca importes) →
   `VALIDATE CONSTRAINT` → **pasa** (ensayado en `deduccion_entrega`). Corre como migración versionada por entorno, no
   desde `aplicar.sql`.
2. **No migrable sin decisión**: `movimiento_fondo` y `abono_recuperacion` son append-only (R-AUD-01). El `UPDATE` de
   backfill lo rechaza la base (`R-AUD-01: movimiento_fondo es append-only`, ensayado). Opciones a decidir: (a) dejar
   el `CHECK` `NOT VALID` para siempre en esas dos (toda fila nueva igual exige clave); (b) una ventana de migración
   autorizada que deshabilite el trigger solo para esa columna, con acta (rompe la regla 91.1.3 por diseño). Se
   recomienda (a). **`DECISION_REQUIRED`**, a confirmar con Pablo.
3. **Contraer**: recién con todas las filas con clave, `SET NOT NULL` y el `CHECK` sin `NOT VALID` en la fuente.
- Efecto lateral declarado: `catalogo_de_datos.py` no lee dentro de los bloques `DO`, así que el catálogo de datos ya
  no lista los `ck_*_clave` como reglas nombradas. El catálogo de errores (`generar_errores.py`, por líneas) sí los
  sigue mapeando a su R-XXX.

## Ronda EJ1-N1: candados de fila sin privilegio con el rol real (2026-12-02)

Pedido de la orquestadora tras la ronda REV-1. **Barrido** (`evidencia/barrido_for_update.py`): cada `FOR UPDATE` /
`forUpdate()` del código de producción de los 5 servicios, cruzado con `has_any_column_privilege(svc_<esquema>, tabla,
'UPDATE')` en una base con el esquema de la rama. Antes: **14 candados, 2 sin privilegio** (`H5.S1-barrido-antes.txt`).
Después: **12 candados, 0 sin privilegio** (`H5.S4-barrido-despues.txt`). Los `FOR UPDATE` dentro de funciones SQL son
todos `SECURITY DEFINER` (corren como dueño), sin riesgo.

| Candado | Caso de uso | Antes (rol real) | Arreglo | Después |
|---|---|---|---|---|
| `tarifas.devengo_comision` (`DevengoRepositorio.bloquear`) | CU-31 `anotarCobro` | **42501 permission denied**: 0 de 8 cobros se anotan (`CU31RolRealTest` rojo) | candado consultivo por devengo (`tarifas.devengo_comision|cobro|<id>`) + lectura después del candado; **R-TAR-19** `uq_cargo_comision_cobrado` (un solo `COBRADO` por devengo, en la base, con su `rechaza por R-TAR-19`) | 8 cobros simultáneos con `svc_tarifas` → 1 `COBRADO`, 7 rechazos de negocio «ya tiene un cobro registrado» |
| `garantia.registro_incumplimiento` (`ExpedienteRepositorio.bloquear`) | CU-25 `resolverDescargo` | **42501 permission denied** (`CU25RolRealTest` rojo, mismo test que el verde) | candado consultivo por expediente | 4 resoluciones simultáneas con `svc_garantia` → 1 `SUBSANADO`, 3 «ya fue resuelto» |

Cómo se prueba con el rol real: la transacción del test hace `SET LOCAL ROLE svc_<esquema>` antes del caso de uso (la
suite normal conecta como dueño de la base y no ve permisos ni RLS).

**EJ1-N2 (preexistente, NUEVO, no corregido, `DECISION_REQUIRED`)**: con el rol real, RLS
(`pol_registro_incumplimiento_titular` = `fn_seg_rol_privilegiado() OR fn_seg_es_sistema()`, privilegiados
`BACKOFFICE`, `CUMPLIMIENTO`, `AUDITOR`) oculta el expediente a quien no sea uno de esos roles; pero el endpoint
`resolverDescargo` exige el permiso `GRUPO_ADMINISTRAR` (`IncumplimientosController:119`). Si quien resuelve es el
organizador, en producción recibiría «Ese expediente no existe». Decidir quién resuelve un descargo (y alinear permiso y
RLS) es de negocio/seguridad: confirmar con Pablo. El test de CU-25 resuelve como `BACKOFFICE`.

## Ronda de correcciones REV-1 (2026-12-02)

La revisora REV-1 (`claude/mvp-rev1-dinero` @ 1a16c2f4, `docs/trabajo/2026-12-01-rev1-dinero/INFORME.md`) aprobó con
observaciones. Estado de cada hallazgo:

| ID | Sev. | Qué se hizo | Evidencia |
|---|---|---|---|
| R1-01 | Alta (preexistente) | Reproducido ANTES del arreglo, peor que en la revisión: **8 pedidos de Bs 18 con claves distintas sobre un cobro de Bs 18 → 8 filas, Bs 144** por el caso de uso, y **4 filas, Bs 72** con INSERT directo a la base. Arreglo: candado consultivo de transacción por devengo (`pg_advisory_xact_lock`) en `fn_tar_validar_devolucion` (fuente `docs/Restricciones.md` → `extraer_sql.py`) y la MISMA clave en CU-33 antes de calcular el tope. **No se usó `FOR UPDATE`**: con el rol real `svc_tarifas` da `42501 permission denied for table devengo_comision` (UPDATE revocado por append-only). Después: 1 fila y Bs 18.00 en los dos caminos; con `svc_tarifas` el candado se toma y el trigger corre hasta su `R-TAR-11` | `evidencia/H4.S1-r101-carrera.txt` (`CU33TopeConcurrenteTest`, rojo → verde, y `psql` con `SET ROLE svc_tarifas`) |
| R1-02 | Media | `CHECK (clave_idempotencia IS NOT NULL) NOT VALID` en las 4 tablas (fuente `Restricciones.md`); semillas `seeders/dev/07` y `09` con clave estable y volumen regenerado; 4 fixturas/tests con INSERT directo ahora pasan clave; `EntradaDevolucion` de CU-33 rechaza clave nula o en blanco. Fila nueva sin clave → 23514 en las 4 tablas (con `svc_garantia` en `movimiento_fondo`); semillas mínimos, dev y volumen aplicadas ×2 con exit 0 → 91 + 13 filas, 0 sin clave, 0 duplicadas; `VALIDATE CONSTRAINT` pasaría **solo en una base limpia** (en una ya sembrada falla: ver R2-03) | `evidencia/H4.S2-r102-check-y-semillas.txt`, `evidencia/H4.S2-S5-tests-dirigidos.txt` |
| R1-03 | Media | `registrarMovimiento` ya no deriva la clave: la recibe del llamador (`IngresoAlFondo.claveDelRecargo/claveDelReverso`, CU-29), la exige (null/blanco → `IllegalArgumentException` sin escribir) y documenta el contrato «vacío = el hecho ya estaba». `FondoRepositorioTest`: sin clave no escribe; misma clave → vacío y 1 fila; misma referencia con claves distintas (dos periodos) → 2 filas | `evidencia/H4.S2-S5-tests-dirigidos.txt` |
| R1-04 | Media | Web test nuevo: `0.00` → **422 `AP-CU19-02`** (MockMvc, caso de uso mockeado). Afirmaciones del reporte bajadas al peldaño real (tabla de arriba y "Cuadre" de 91.6). El cuadre bajo concurrencia ahora sí está probado (R1-01) | ídem |
| R1-05 | Baja | El reintento de CU-33 compara monto, `autorizadaPor`, motivo, detalle, forma y reclamo: cualquier diferencia → `AP-CU33-01` | `CU33IdempotenciaTest.rechazaLaClaveConOtroCampo` |
| R1-06 | Baja (preexistente) | Registrado, no corregido: `autorizadaPor` sale del cuerpo y no de la sesión (`ComisionesController:175`). Cambia el contrato de CU-33; fuera de esta ronda | — |
| R1-07 | Baja | Declarado abajo (Reversibilidad y despliegue) | — |
| R1-08 | Baja | CU-29 "fondo ya devuelto" agrega `detalle.motivo = FONDO_YA_DEVUELTO` para distinguirlo del `AP-CU29-01` reintentable. `AP-CU19-02` sobrecargado: registrado, no corregido (exige códigos nuevos en bóveda y contrato) | regresión de garantía |
| R1-09 | Baja (preexistente) | Registrado, no corregido: 201 en el código, 200 en el contrato | — |
| **EJ1-N1** | **Alta (preexistente, NUEVO)** | Hallado en esta ronda y **corregido en la ronda siguiente** (ver «Ronda EJ1-N1» arriba) | `evidencia/H5.*` |

### Reversibilidad y despliegue (R1-07)
- Orden: **esquema antes que código**. El código nuevo escribe `clave_idempotencia` y falla contra una base sin la
  columna; el código viejo sigue funcionando con el esquema nuevo para todo salvo el `CHECK`, que rechaza sus INSERT
  sin clave en las 4 tablas (en la práctica, `movimiento_fondo` y `devolucion_comision`, las únicas con escritor): el
  `CHECK` debe entrar en el mismo despliegue que el código, no antes.
- Vuelta atrás: `ALTER TABLE … DROP CONSTRAINT ck_<tabla>_clave; DROP INDEX uq_<tabla>_clave; ALTER TABLE … DROP
  COLUMN clave_idempotencia;` por tabla, y restaurar `fn_tar_validar_devolucion` sin el `PERFORM pg_advisory_xact_lock`.
  Sin pérdida de datos de negocio (la clave no la lee nadie fuera de la idempotencia).
- Bloqueos: `aplicar.sql` crea los índices dentro de su `BEGIN` sin `CONCURRENTLY` (patrón del repo) y el `ADD
  CONSTRAINT … NOT VALID` toma `ACCESS EXCLUSIVE` breve, sin recorrer la tabla. En `movimiento_fondo` (con tráfico) el
  índice debería crearse con `CREATE INDEX CONCURRENTLY` fuera de la transacción en producción; no se cambió el
  mecanismo de aplicación (regla 97.3.3, registrado como deuda).

## Completado

| ID | Qué se logró (observable) | Comando de verificación | Resultado |
|---|---|---|---|
| H1.S1.M1 | `POST /pagos/{id}/reembolsos` con `-50.00` → 400 `AP-VAL-01`, error en `monto.monto`, CU-19 sin invocar | `./gradlew :servicios:aportes:webTest --tests '*PagosControllerWebTest*'` | PASS 12/12 · `evidencia/H1-aportes-web-e-integracion.txt` |
| H1.S1.M2 | Reembolso `0.00` → `ErrorDeNegocio AP-CU19-02`, 0 filas en `aportes.reembolso`; `0.01` se solicita (límite) | `:servicios:aportes:integrationTest --tests '*CU19RechazosTest*'` | PASS 12/12 · ídem |
| H1.S1.M3 | `aportes.yaml` documenta 400 (`-50.00`) y 422 `AP-CU19-02` (`0.00`); la interfaz generada lo trae y compila | `./gradlew :servicios:aportes:generarApi --rerun :servicios:aportes:compileJava` | BUILD SUCCESSFUL · `evidencia/H1.S1.M3-openapi.txt` |
| H2.S1.M1 | Reembolso: misma clave en serie y 8 envíos simultáneos → mismo `reembolsoId`, 1 fila | `--tests '*CU19IdempotenciaTest*'` | PASS 6/6 · `evidencia/H1-aportes-web-e-integracion.txt` |
| H2.S1.M2 | Devengo: reintento → misma respuesta, un efecto; concurrencia → nunca doble | `:servicios:tarifas:integrationTest --tests '*CU31Test*'` | PASS · `evidencia/H2.S3-tarifas-cu33-cu31.txt` |
| H2.S1.M3 | Retención: CU-13 con clave, retiro CU-11 (`uq_retiro_idem`) y CU-17 por oficio (`uq_bloqueo_oficio`) → un solo efecto | `:servicios:nucleo-financiero:integrationTest --tests '*CU13IdempotenciaTest*' --tests '*CU11IdempotenciaTest*' --tests '*CU17Test*'` | PASS 18/18 · `evidencia/H2.S1.M3-retencion-aguas-arriba.txt` |
| H2.S2.M1 | Modelo → DDL: 4 columnas `clave_idempotencia VARCHAR(100) NULL` y 4 UNIQUE parciales nombrados; 2.ª generación idéntica | `python3 scripts/generar_ddl.py && python3 scripts/extraer_sql.py` (×2) | exit 0 ×2, diff idéntico · `evidencia/H2.S2.M1-generacion-esquema.txt` |
| H2.S2.M2 | Base de `dev` migrada con esta rama y re-aplicada; columnas e índices presentes | `psql -v ON_ERROR_STOP=1 -f sql/aplicar.sql` ×2 | exit 0 ×2 · `evidencia/H2.S2.M2-aplicacion-esquema.txt` |
| H2.S2.M3 | Guarda de base: duplicado de clave en las 4 tablas → `23505` con el nombre del índice; NULL no colisiona | `psql -f evidencia/H2.S2.M3-guarda-unica.sql` | 4 × 23505 · `evidencia/H2.S2.M3-guarda-unica.txt` |
| H2.S3.M1 | CU-33: misma clave → mismo `devolucionId`, misma nota, 1 fila, 1 evento; 8 hilos → 1 fila; otra petición con la clave → `AP-CU33-01`; misma clave en otro devengo → otra devolución | `:servicios:tarifas:integrationTest --tests '*CU33*'` | PASS · `evidencia/H2.S3-tarifas-cu33-cu31.txt` |
| H2.S3.M2 | Regresión dirigida CU-33 y web de comisiones | `:servicios:tarifas:webTest --tests '*ComisionesControllerWebTest*'` + `--tests '*CU33*'` | PASS 34/34 (mismo archivo) |
| H2.S4.M1 | Fondo: el mismo recargo/reverso con otro `eventoId` → `DUPLICADO`, saldo movido una vez, 1 movimiento con la clave del hecho; 4 hilos → 1 `ANOTADO` | `:servicios:garantia:integrationTest --tests '*CUIngresoAlFondoTest*'` | Rojo con el `src/main` de `dev` (3 FAIL `expected DUPLICADO but was ANOTADO`), verde con el cambio · `evidencia/H2.S4-garantia-movimiento-fondo.txt` |
| H2.S4.M2 | Regresión CU-29 | `--tests '*CU29*'` | PASS (27/27 con el anterior) |
| H2.S5.M1 | Deriva modelo ↔ base en `aportes, garantia, nucleo_financiero, tarifas, entregas` (134 tablas) | `python3 -I evidencia/verificar_deriva.py` | `DERIVA: 0`; control negativo contra base de `dev` → `DERIVA: 4` · `evidencia/H2.S5.M1-deriva.txt` |
| H2.S6.M1 | La bóveda cita R-TAR-18, R-GAR-14/15, R-DES-07 y tiene el criterio del límite 0.01 de CU-19 | `python3 -I scripts/verificar_boveda.py` / `verificar_criterios.py` | exit 0 · `evidencia/H2.S6-gates-boveda.txt` |
| H2.S6.M3 | Cifras de restricciones en `planes/` (194 → 198) | ídem | exit 0 |
| H2.S5.M2 | Regresión completa de los servicios tocados, en serie: aportes 363, tarifas 196, garantía 182, nucleo-financiero 733, entregas 191 | `./gradlew :servicios:<s>:test :servicios:<s>:webTest :servicios:<s>:integrationTest` por servicio | PASS 1665/1665, 0 FAIL, 0 SKIP · `evidencia/H2.S5.M2-regresion.txt` |
| H2.S6.M2 | Rechazo en base: `rechaza por R-GAR-14` (flujo real CU-29 + duplicado), `R-GAR-15`, `R-DES-07` | dentro de la regresión | PASS · ídem |
| H3.S1.M1 | Este reporte, avance calculado | `python3 .claude/hooks/plan_status.py` | `Avance: 20/20 microtareas HECHO (100.0%) · REPORTE.md: completo` |
| H3.S1.M2 | Commit y push a `claude/mvp-ejec1-dinero-idempotencia` | `git push -u origin claude/mvp-ejec1-dinero-idempotencia` | push de `7d7fea4c` OK (`evidencia/H3.S1.M2-push-intermedio.txt`); el commit final se sube igual |
| H4.S1.M1 | R1-01 reproducido: 8 × Bs 18 con claves distintas → Bs 144 (caso de uso) y Bs 72 (INSERT directo) | `integrationTest --tests '*CU33TopeConcurrenteTest*'` | FAIL 2/2 pegado · `evidencia/H4.S1-r101-carrera.txt` |
| H4.S1.M2 | R1-01 corregido: 1 fila, Bs 18.00 en ambos caminos; candado tomado con `svc_tarifas` | ídem + `psql` con `SET ROLE svc_tarifas` | PASS 21/21 (CU-33) · ídem |
| H4.S2.M1 | R1-02: fila nueva sin clave → 23514 en las 4 tablas; semillas ×2 exit 0, 0 filas sin clave | `psql -f sql/aplicar.sql`, `sembrar*.sql` ×2, `sinclave.sql` | `evidencia/H4.S2-r102-check-y-semillas.txt` |
| H4.S3.M1 | R1-03: contrato explícito de `registrarMovimiento` | `--tests '*FondoRepositorioTest*'` | PASS 3/3 · `evidencia/H4.S2-S5-tests-dirigidos.txt` |
| H4.S4.M1 | R1-04: `0.00` → 422 `AP-CU19-02` por MockMvc; reporte corregido | `webTest --tests '*PagosControllerWebTest*'` | PASS 13/13 · ídem |
| H4.S5.M1 | R1-05 y R1-08 aplicadas; R1-06/07/09 registradas | `--tests '*CU33IdempotenciaTest*' --tests '*CU29*'` | PASS · ídem |
| H4.S6.M1 | Regresión en serie tras la ronda + gates + deriva | por servicio `test webTest integrationTest`; `verificar_*`; `verificar_deriva.py` | PASS 1673/1673; gates exit 0; `DERIVA: 0` en dev migrada y en base limpia con semillas · `evidencia/H4.S6-regresion.txt`, `evidencia/H4.S6-gates-y-deriva.txt` |
| H4.S6.M2 | Reporte, push y aviso | `git push -u origin claude/mvp-ejec1-dinero-idempotencia` | ver el SHA en el aviso |
| H5.S1.M1 | Barrido de candados de fila contra el privilegio real de cada `svc_*` | `python3 -I evidencia/barrido_for_update.py` | 14 candados, 2 sin privilegio · `evidencia/H5.S1-barrido-antes.txt` |
| H5.S2.M1 | CU-31 con `svc_tarifas`: 42501 reproducido (0 de 8 cobros) | `integrationTest --tests '*CU31RolRealTest*'` | FAIL 2/2 · `evidencia/H5.S2-cu31-rol-real.txt` |
| H5.S2.M2 | CU-31 corregido + R-TAR-19 en la base | `--tests '*CU31*'` | PASS 17/17: 1 COBRADO de 8, rechazo de base del 2.º COBRADO · ídem |
| H5.S3.M1 | CU-25 `resolverDescargo` con `svc_garantia`: rojo 42501 → verde | `--tests '*CU25RolRealTest*'` / `'*CU25*'` | FAIL 2/2 → PASS 16/16 · `evidencia/H5.S3-cu25-rol-real.txt` |
| H5.S4.M1 | Barrido después, regresión, gates, semillas ×2, deriva | ver archivos | 0 sin privilegio; PASS 1678/1678; gates exit 0; `DERIVA: 0` ×2 · `evidencia/H5.S4-*` |
| H5.S4.M2 | Reporte, push y aviso | `git push` | ver el SHA en el aviso |
| H6.S1.M1 | REV1-R2-01 reproducido con `svc_tarifas` + `RESPONSABLE_RIESGOS`: devolución sin nota (notas=0) | `integrationTest --tests '*CU33RolRealTest*'` | FAIL 2/2 · `evidencia/H6.S1-r201-nota-credito.txt` |
| H6.S1.M2 | Nota emitida con ese rol (1 devolución, 1 nota); sin factura → `AP-CU33-03` sin escribir | `--tests '*CU33*'` | PASS · ídem |
| H6.S1.M3 | Rol del token → `ContextoSesion.rol` (RESPONSABLE_RIESGOS) | `webTest --tests '*ComisionesControllerWebTest*'` | PASS (33/33 junto con CU-33) · ídem |
| H6.S2.M1 | REV1-R2-04: 4 presentaciones simultáneas → 2 descargos; con candado → 1 | `--tests '*CU25RolRealTest*'` / `'*CU25*'` | FAIL → PASS 17/17 · `evidencia/H6.S2-r204-descargo.txt` |
| H6.S3.M1 | REV1-R2-03: plan de contracción ensayado; re-aplicar ya no deshace el `VALIDATE` | `psql -f evidencia/H6.S3-ensayo-backfill.sql` + `aplicar.sql` ×2 | `evidencia/H6.S3-ensayo-backfill.txt` |
| H6.S3.M2 | R1-08 cerrado en CU-29 / R1-08b registrado | — | REPORTE |
| H6.S4.M1 | Regresión forzada (`--rerun`), gates, deriva, barrido | por servicio | PASS 1682/1682; gates exit 0; `DERIVA: 0`; 0 candados sin privilegio · `evidencia/H6.S4-*` |
| H7.S1.M1 | EJ1-N2: el imputado no ve su expediente con `svc_garantia` («no existe») | `integrationTest --tests '*CU25RolRealTest*' --rerun` | FAIL 2/6 · `evidencia/H7-ej1n2-titular.txt` |
| H7.S1.M2 | Lectura por titular en la fuente; imputado presenta, otro no ve, no se resuelve a sí mismo | `--tests '*CU25*' --rerun` + `psql` | PASS 20/20 · ídem |
| H7.S2.M1 | Regresión forzada, gates, push | por servicio con `--rerun` | PASS 1685/1685; gates exit 0 · `evidencia/H7-regresion.txt`, `evidencia/H7-gates.txt` |
| H8.S1.M1 | Contrato de las dos lecturas; API generada compila | `generarApi` + `compileJava` | exit 0 · `evidencia/H8.S2-artefactos-y-gates.txt` |
| H8.S1.M2 | Lectura con rol real `svc_aportes` y doble de `grupos` en 3 niveles | `integrationTest --tests '*CU21ObligacionesDelParticipanteTest*' --rerun` | PASS 8/8 · `evidencia/H8.S1-b39-tests.txt` |
| H8.S1.M3 | Matriz web: 200, 404 ajena, 401, 403, 400 | `webTest --tests '*ObligacionesDelParticipanteWebTest*' --rerun` | PASS 6/6 · ídem |
| H8.S2.M1 | Clientes, Postman, catálogo de operaciones; gates de contrato | ver archivo | exit 0 · `evidencia/H8.S2-artefactos-y-gates.txt` |
| H8.S3.M1 | Regresión forzada de los 5 servicios | por servicio con `--rerun` | PASS 1699/1699 · `evidencia/H8.S3-regresion.txt` |
| H9.S1.M1 | R3-03 rojo con rol real reproducido | `integrationTest --tests '*CU25RolRealTest*'` | FAIL esperado · `evidencia/H9.S1-r303-descargo.txt` |
| H9.S1.M2 | RLS descargo/historial/evidencia + R-GAR-16 | `integrationTest --tests '*CU25*' --rerun` | PASS 23/23 · ídem |
| H9.S2.M1 | Listado B-39 falla cerrado (R3-02) | `integrationTest --tests '*CU21ObligacionesDelParticipanteTest*'` | PASS 11/11 · `evidencia/H9.S2-r302-listado.txt` |
| H9.S3.M1 | Adaptador real de grupos: 5xx/cuerpo roto → vacío (R3-05) | `test --tests '*HechosDeGruposPorHttpTest*'` | PASS 9/9 · `evidencia/H9.S3-r305-adaptador.txt` |
| H9.S4.M1 | R3-04, R3-02b, R1-08b registrados | — | REPORTE § Tercera vuelta |
| H9.S5.M1 | CI + regresión 5 servicios `--rerun-tasks` | `ci_pasos.sh`; `regresion.sh` | FALLOS: ninguno · 1714/1714 · `evidencia/H9.S5-ci-y-regresion.txt` |
## A medias

Ninguna. (Lo no ejercitado de punta a punta está en **No cubierto**, no se declara hecho.)

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| — | ninguno | — |

## Evidencia exigida por la regla 91.6 (dinero)

1. **Asientos generados**: ninguno en los servicios tocados. `grep -rln "asiento_contable\|movimiento_contable"` sobre
   `servicios/{aportes,tarifas,garantia}/src/main` no devuelve nada: el mayor lo mueve `nucleo-financiero` al consumir
   `aportes.reembolso_ejecutado` / `tarifas.comision_devuelta` (invariante 12). Este trabajo no cambia ese camino; el
   efecto de la idempotencia sobre el mayor es que **el evento se emite una sola vez** (`CU33IdempotenciaTest
   .reintentoEnSerie` cuenta 1 fila en `tarifas.evento_dominio`).
2. **Idempotencia ejecutada dos veces**: CU-19 (serie + 8 hilos, mismo `reembolsoId`), CU-33 (serie + 8 hilos, mismo
   `devolucionId`), fondo (mismo hecho con 2 y con 4 `eventoId` distintos → 1 movimiento). Además, la base rechaza la
   segunda fila con `23505` en las 4 tablas (`H2.S2.M3`).
3. **Cuadre**: fondo de Bs 200 + recargo de Bs 25 reentregado → `saldo_disponible = 225.00` y un único
   `movimiento_fondo` con `saldo_resultante = 225.00` (`CUIngresoAlFondoTest.mismoHechoOtroEvento`). Devolución de
   comisión: **en serie**, dos parciales de Bs 9 sobre un cobro de Bs 18 entran justas (`CU33Test.cuadre`); **en
   concurrencia**, 8 pedidos de Bs 18 con claves distintas dejan 1 fila y Bs 18.00 devueltos, por el caso de uso y por
   INSERT directo (`CU33TopeConcurrenteTest`, rojo Bs 144 / Bs 72 antes del arreglo de R1-01).
4. **Reversa**: el reverso de un recargo genera un `AJUSTE_CONTABLE` que lo resta una sola vez aunque el evento llegue
   con otro id (`CUIngresoAlFondoTest.mismoReversoOtroEvento`: saldo vuelve a 200.00, 1 ajuste).
5. **Redondeo**: no aplica. Ningún cambio divide ni multiplica importes: el monto se copia de la petición o del evento
   (`Dinero`, `BigDecimal` escala 2) a la fila; no hay residuo.

## Evidencia exigida por la regla 97.7 (esquema)

1. **Qué cambió en la fuente de verdad**: `docs/entidades/{04,08,11}*.puml` (4 columnas `<<NULL>>`),
   `scripts/generar_ddl.py` (`COLUMNAS_AGREGADAS`, 4 entradas), `docs/Restricciones.md` (R-TAR-18, R-GAR-14, R-GAR-15,
   R-DES-07 con sus `CREATE UNIQUE INDEX ... WHERE clave_idempotencia IS NOT NULL`). Ningún DDL escrito a mano.
2. **Salida de la aplicación**: `evidencia/H2.S2.M2-aplicacion-esquema.txt` (dev → rama, y re-aplicación: exit 0 ×2).
3. **Deriva**: `evidencia/H2.S5.M1-deriva.txt` → `DERIVA: 0` (5 columnas `GENERATED` listadas como omitidas, con motivo).
4. **Consultas de verificación**: columnas e índices por `information_schema`/`pg_indexes` (H2.S2.M2); duplicados
   rechazados (H2.S2.M3); filas por clave en los tests (1 por clave).
5. **Seeds**: no se tocaron (`sql/61_dev`, `sql/62_volumen` siguen insertando sin clave: por eso la columna es NULL).

## Saltos entre servicios (regla 98.8, solo lo que este trabajo toca)

- `nucleo-financiero` → `garantia`: `nucleo_financiero.aporte_aplicado` y `transaccion_reversada` (Kafka) →
  `IngresoAlFondo`. Duplicado probado con el mismo `eventoId` (ya existía) y con **otro** `eventoId` para el mismo hecho
  (nuevo). La prueba de caída del dependido y la traza con `correlationId` **no se ejercitaron** en este trabajo (ver No
  cubierto).

## No cubierto
- **R1-01 por HTTP con varios servicios levantados**: la carrera se probó en el caso de uso y en la base, no con
  peticiones HTTP concurrentes al servicio desplegado. Tampoco se verificó cuántos asientos genera `nucleo-financiero`
  ante devoluciones concurrentes (ya no debería recibir más de una por tope).

- **Integración HTTP de punta a punta** de CU-33 con `Idempotency-Key` real (servicio levantado): el controlador se
  probó con el caso de uso mockeado (`ComisionesControllerWebTest`) y el caso de uso contra Postgres real, por separado.
- **`abono_recuperacion` y `deduccion_entrega`**: solo la guarda de base. No hay escritor, así que no hay "caso de uso
  que provee la clave" ni captura en código; las pruebas `rechaza por R-GAR-15` y `rechaza por R-DES-07` apagan las FK
  con `session_replication_role = replica` dentro de una transacción que se deshace para ejercitar solo el UNIQUE.
- **Kafka real** en el camino del fondo: los tests llaman a `IngresoAlFondo` directamente; no se republicó un mensaje
  por el broker ni se apagó `nucleo-financiero`.
- **Respuesta HTTP del reintento de CU-33**: hoy es `201` en la primera y en el reintento (el contrato declara `200`
  para ambas: desajuste preexistente, igual que en `solicitarReembolso`; ver Riesgos).

## Desvíos del plan

1. **H2.S6 agregado a mitad de camino** (regla 20.6.6): `verificar_boveda.py` y `verificar_criterios.py` quedaron en
   rojo por este trabajo. Para cerrarlos se tocaron archivos fuera del alcance de archivos del encargo:
   `docs/CasosDeUso/CU-19, CU-22, CU-29, CU-33` (citas de restricciones y un criterio gherkin del límite 0.01) y la
   cifra `194 → 198` en tres archivos de `planes/`. No se cambió ningún otro texto de esos archivos.
2. **Archivos generados fuera del alcance listado**: `servicios/auditoria/src/main/resources/catalogo/catalogo-datos.json`,
   `docs/catalogo-de-datos.md` (`catalogo_de_datos.py --escribir`) y `scripts/metadata_enriquecida.json` (lo reescribe
   `generar_ddl.py`). Se regeneran del modelo; si no se commitean, el CI (6i y "Lo derivado no puede divergir") falla.
3. **`CU33Test.reintento` cambió de aserción**: afirmaba que la misma entrada repetida se **rechazaba** ("excede lo
   cobrado"), que era el comportamiento sin clave, contra su propio nombre ("la misma clave dos veces devuelve la misma
   respuesta"). Ahora afirma mismo id/nota/flag con la misma clave **y** conserva el rechazo "excede lo cobrado" con
   otra clave, y 1 fila. No se debilitó: se agregaron aserciones.
4. **El verificador de deriva** (script propio, no había uno en el repo) tuvo un falso positivo con columnas
   `GENERATED` (`TEST_BUG`); se corrigió listándolas como omitidas con motivo y se probó su sensibilidad contra la base
   de `dev` (detecta las 4 columnas ausentes).
5. **Kill-test de garantía**: se corrió el test nuevo contra el `src/main` de `dev` (stash) para demostrar que el
   defecto era real antes de declararlo corregido.

6. **Ronda REV-1**: se tocaron semillas (`seeders/dev/07`, `seeders/dev/09` y el volumen regenerado `seeders/volumen/*`
   → `sql/61_dev`, `sql/62_volumen`), fuera del alcance de archivos original, porque R1-02 lo exige. El volumen se
   regeneró fijando el `date.today()` de Faker en 2026-10-16 (fecha de la semilla `20261016`) para no correr las fechas
   de nacimiento sintéticas; el script no se modificó (envoltorio en el scratchpad). La regeneración trae además un
   bloque `politica_cobertura` que `seeders/dev/04` ya tenía y el volumen no (desfase preexistente, sale de su fuente).

7. **Ronda EJ1-N1**: R-TAR-19 es una restricción nueva (catálogo 198 → 199): se cita en `docs/CasosDeUso/CU-31` y la
   cifra de los tres archivos de `planes/` pasa a 199. Se tocaron `DevengoRepositorio.bloquear` y
   `ExpedienteRepositorio.bloquear` (su firma no cambió; sus llamadores, tampoco).

## Riesgos residuales y deuda

- **Columna NULL + `CHECK NOT VALID`** (R1-02): toda fila nueva exige clave; las filas anteriores a la columna (bases
  ya desplegadas) siguen sin validar. Contraer = `VALIDATE CONSTRAINT` y después `SET NOT NULL`, cuando se hayan
  etiquetado las filas viejas: trabajo aparte.
- **EJ1-N2 (preexistente, `DECISION_REQUIRED`)**: RLS de `registro_incumplimiento` vs. permiso `GRUPO_ADMINISTRAR` de
  `resolverDescargo` (ver «Ronda EJ1-N1»).
- **Permisos y RLS fuera de la suite**: solo `CU31RolRealTest` y `CU25RolRealTest` corren con el rol real; el resto de
  la suite sigue como dueño de la base. El barrido cubre los candados de fila, no otros privilegios (INSERT/SELECT) ni
  RLS de los demás casos de uso.
- **El candado de R1-01 es por devengo**: serializa todas las devoluciones de un mismo devengo (volumen bajo: son
  correcciones de soporte). La clave de texto vive en dos lugares (`DevolucionRepositorio.bloquearDevengo` y
  `fn_tar_validar_devolucion`); si difieren, la base sigue serializando entre sí los INSERT, pero la app dejaría de
  ver el tope serializado antes de emitir la nota.
- **Tests con superusuario**: las pruebas de integración conectan como el dueño de la base; los permisos del rol real
  se verificaron a mano con `psql` (`SET ROLE`), no en la suite.
- **`retencion_saldo` sin `moneda`** (regla 91.1.2): la moneda se toma de la cuenta (`RetencionRepositorio.ver`).
  Fuera de alcance; anotado.
- **`CU13RetenerSaldo.retener(entrada, ctx)` sin clave** sigue siendo público; hoy solo lo usan tests (el único camino
  HTTP usa la variante con clave). Un llamador nuevo podría saltear la idempotencia.
- **CU-17**: el reintento con el mismo oficio no duplica la retención (`uq_bloqueo_oficio`) pero responde con error de
  negocio, no con la respuesta original. No es doble efecto; sí es una semántica de reintento distinta.
- **Contrato vs. código en 201/200**: `solicitarReembolso` y `devolverComision` devuelven `201` y el OpenAPI declara
  `200` (preexistente; `verificar_pruebas_web.py` informa 25 operaciones así, igual que en `dev`).
- **`devueltoAntesDe`** ordena por `(solicitada_en, id)`: si dos devoluciones del mismo devengo tuvieran el mismo
  instante, el flag `devolucionTotal` del reintento podría diferir del original (el `id` es aleatorio). Improbable;
  anotado.

## Decisiones y ambigüedades

- **A1** · `Importe` no rechaza `0.00` en el patrón (se usa en otros endpoints). Supuesto: se corta en CU-19 con 422
  `AP-CU19-02`. Confirmar con el dueño del contrato de `aportes` (Pablo).
- **A2** · `abono_recuperacion` y `deduccion_entrega` sin escritor: se agregó columna + UNIQUE como guarda para el
  escritor futuro (F2 garantía; decisión A6 de entregas). Confirmar con la orquestadora / Pablo si prefieren no tocar
  esas tablas hasta que exista el escritor.
- **A3** · Clave de `movimiento_fondo` = `tipo|referencia_tipo|referencia_id` (el hecho disparador), no el `eventoId`.
  Decisión técnica: es lo que hace que la republicación de un mismo hecho no duplique. Para `APORTE_PERIODICO` (sin
  escritor en código; las semillas usan `referencia_id` = participante) la clave futura deberá incluir el periodo.
- **A5** · CU-33 sobre un devengo cobrado **sin factura**: ahora falla (`AP-CU33-03`, `SIN_FACTURA`) en vez de devolver
  sin nota. La bóveda emite la nota "sobre la factura original" pero su precondición solo exige `COBRADO`. Supuesto
  conservador (pedido de la orquestadora tras REV1-R2-01): nunca sale la plata sin el papel. Confirmar con Pablo si un
  devengo cobrado puede quedar sin facturar y cómo se devuelve en ese caso.
- **A6** · Backfill de `clave_idempotencia` en tablas append-only (R2-03, opción (a) recomendada). Confirmar con Pablo.
- **A4** · El reintento de CU-33 responde con `disponibleRestante` de **hoy**, no el de la primera respuesta (mismo
  criterio que CU-19).
- **Decisión** · `retencion_saldo` no lleva columna: sus tres escritores ya son idempotentes por índices únicos aguas
  arriba (`uq_respuesta_idempotente_…`, `uq_retiro_idem`, `uq_bloqueo_oficio`), demostrado con 18 tests.
