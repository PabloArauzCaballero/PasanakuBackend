# Plan — EJEC1: reembolso con monto no positivo (B-01) y `clave_idempotencia` en tablas de dinero (B-02)

- Fecha: 2026-12-01 · Repos afectados: PasanakuBackend · Rama: `claude/mvp-ejec1-dinero-idempotencia` (base `dev` @ `da44e755`)
- Predecesor: `docs/trabajo/2026-11-21-f1-integridad-mayor/REPORTE.md` (H1.S4.M2 y H1.S5.M2 en A MEDIAS)
- Resultado observable: (B-01) un `POST /pagos/{id}/reembolsos` con monto negativo o cero se rechaza con error de
  contrato antes de tocar la base; (B-02) cada tabla de dinero de la lista o tiene `clave_idempotencia` con `UNIQUE`
  nombrado y un caso de uso que la escribe y responde el mismo `id` al reintento, o tiene evidencia ejecutada de que la
  idempotencia está garantizada aguas arriba.
- Kill-test: disparar dos veces CU-33 (devolver comisión) con la misma `Idempotency-Key` y contar filas en
  `tarifas.devolucion_comision`: si hay 2, no está hecho.

## Hallazgos del descubrimiento (fase 1, contra `dev` @ `da44e755`)

| Tabla | ¿Tiene `clave_idempotencia`? | ¿UNIQUE? | Escritor en código | Conclusión |
|---|---|---|---|---|
| `aportes.reembolso` | Sí (NULL, `15_infra/columnas_agregadas.sql:18`) | `uq_reembolso_clave` parcial (`40_reglas/restricciones.sql:776`) | `CU19ReembolsarPago.solicitar` (candado + búsqueda por clave) | **Ya resuelto** (F1.L1.M09). Se re-ejecuta evidencia. |
| `tarifas.devengo_comision` | Sí, `NOT NULL` (`10_tablas/11_tarifas_comisiones/devengo_comision.sql:26`) | `uq_devengo_idem` (`restricciones.sql:369`) + `uq_devengo_hecho` | `CU31DevengarComision` (`porClave`) | **Ya resuelto**. Se re-ejecuta evidencia. |
| `nucleo_financiero.retencion_saldo` | No | — | `CU13RetenerSaldo` (HTTP, vía `respuesta_idempotente`), `CU17BloquearPorAutoridad` (oficio único), `SolicitudDeRetiro` (`uq_retiro_idem` sobre `orden_retiro`) | Idempotencia **aguas arriba** en los tres escritores: se demuestra con tests, no se agrega columna. |
| `tarifas.devolucion_comision` | No | — | `CU33DevolverComision`; `ComisionesController.devolverComision` **descarta** el `Idempotency-Key` | **Falta**: columna + UNIQUE + CU33 + captura. |
| `garantia.movimiento_fondo` | No | — | `IngresoAlFondo.anotar/revertir` (dedupe por `evento_consumido` = id de evento, no por hecho), `CU29DevolverFondo` | **Falta**: clave derivada del hecho disparador + UNIQUE + captura. |
| `garantia.abono_recuperacion` | No | — | **Ninguno** (solo lectura en `IndicadoresDeGarantiaRepositorio:35`) | Columna + UNIQUE como guarda de esquema; sin caso de uso que la provea (no existe escritor). |
| `entregas.deduccion_entrega` | No | — | **Ninguno** (ambigüedad A6: sin deducciones sobre el principal) | Ídem `abono_recuperacion`. |

B-01: `Importe` (`aportes.yaml:903`, patrón `^\d{1,12}\.\d{2}$`) ya rechaza `-50.00` con 400 `AP-VAL-01`
(`PagosControllerWebTest.reembolsoNegativo`), y `23514` ya mapea a 422 `AP-BD-03` en `plataforma/comun-web`
(`RechazosDeJooqWebTest:62`). **Hueco real**: `0.00` pasa el patrón, CU-19 no lo rechaza y llega a
`ck_reembolso_monto` → 422 genérico `AP-BD-03` en lugar del error del contrato del caso de uso.

Fuentes de verdad del esquema: modelo `docs/entidades/*.puml` → `scripts/generar_ddl.py` (tablas, columnas agregadas) y
`docs/Restricciones.md` → `scripts/extraer_sql.py` (índices parciales y reglas, `sql/40_reglas`). Precedente seguido:
`reembolso.clave_idempotencia` (columna NULL en `COLUMNAS_AGREGADAS` + UNIQUE parcial en `Restricciones.md`).

Entorno: Docker Hub responde 429; la imagen `postgres:16` se obtiene de `mirror.gcr.io` y se re-etiqueta. Testcontainers
con `TESTCONTAINERS_RYUK_DISABLED=true`.

## Alcance
- IN: `servicios/aportes`, `servicios/garantia`, `servicios/nucleo-financiero`, `servicios/tarifas`, `servicios/entregas`,
  sus OpenAPI, `docs/entidades`, `docs/Restricciones.md`, `sql/` generado, `scripts/generar_ddl.py` (solo la lista
  `COLUMNAS_AGREGADAS`), esta carpeta.
- OUT: `servicios/identidad`, `servicios/notificaciones`, `apps/`, `plataforma/` (el mapeo 23514→422 ya existe ahí),
  semillas `sql/61_dev` y `sql/62_volumen` (por eso la columna es NULL), la falta de `moneda` en `retencion_saldo`
  (se anota como deuda).
- Ambigüedades registradas:
  - A1 · ¿`Importe` debería rechazar `0.00` en el patrón? Se usa en otros endpoints; cambiarlo es cambio de contrato
    transversal. Supuesto: se rechaza en CU-19 (422 `AP-CU19-02`) y se documenta en el OpenAPI; el patrón no cambia.
    Confirmar con: dueño del contrato de `aportes` (Pablo).
  - A2 · `abono_recuperacion` y `deduccion_entrega` no tienen escritor: la columna queda como guarda de esquema para el
    escritor futuro (F2 garantía / decisión A6 de entregas). Confirmar con: orquestadora / Pablo.

## H1 — B-01: reembolso con monto no positivo rechazado antes de la base
**CA:** Dado un pago acreditado, cuando se pide un reembolso de `-50.00` o de `0.00`, entonces la API responde error de
contrato (400 `AP-VAL-01` o 422 `AP-CU19-02`), no se inserta fila en `aportes.reembolso` y el contrato lo documenta.
**DoD:** tests web y de integración dirigidos en verde contra Postgres real; OpenAPI regenera y compila.
**Estado:** HECHO (sus tres microtareas con evidencia; regresión del módulo en H2.S5.M2)

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Re-ejecutar la prueba web existente de `-50.00` | `-50.00` → 400 `AP-VAL-01`, `cu19` sin invocar | `./gradlew :servicios:aportes:test --tests '*PagosControllerWebTest*'` → PASS | HECHO · `evidencia/H1-aportes-web-e-integracion.txt` |
| H1.S1.M2 | CU-19 rechaza monto `0.00` con 422 `AP-CU19-02` antes de la base | 0 filas nuevas en `reembolso`; código `AP-CU19-02` | `--tests '*CU19RechazosTest*'` → PASS (Postgres real) | HECHO · `evidencia/H1-aportes-web-e-integracion.txt` |
| H1.S1.M3 | OpenAPI: `monto` > 0 y respuesta 422 documentados en `solicitarReembolso` | `aportes.yaml` lo dice; la API generada compila | `./gradlew :servicios:aportes:compileJava` exit 0 + `grep` del yaml | HECHO · `evidencia/H1.S1.M3-openapi.txt` |

## H2 — B-02: `clave_idempotencia` en las tablas de dinero
**CA:** Dado un reintento de la misma operación de dinero (misma clave o mismo evento de origen), cuando llega dos veces,
entonces existe un solo efecto (una fila, saldo movido una vez) y el segundo intento devuelve el mismo `id`.
**DoD:** esquema regenerado sin diff residual, aplicado en Postgres real, deriva en verde, tests de idempotencia
ejecutados dos veces con salida pegada.
**Estado:** HECHO

### H2.S1 — Lo ya resuelto en `dev`: demostrar con ejecución
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | `reembolso`: idempotencia por clave | reintento serie y concurrente → mismo id, 1 fila | `--tests '*CU19IdempotenciaTest*'` → PASS | HECHO · `evidencia/H1-aportes-web-e-integracion.txt` |
| H2.S1.M2 | `devengo_comision`: idempotencia por clave | reintento → misma respuesta, 1 efecto | `:servicios:tarifas:test --tests '*CU31Test*'` → PASS | HECHO · `evidencia/H2.S3-tarifas-cu33-cu31.txt` |
| H2.S1.M3 | `retencion_saldo`: idempotencia aguas arriba en sus 3 escritores | CU-13 con clave, CU-17 por oficio, retiro por `uq_retiro_idem` → un solo efecto | `:servicios:nucleo-financiero:test --tests '*CU13IdempotenciaTest*' --tests '*CU11IdempotenciaTest*' --tests '*CU17RechazosTest*'` → PASS | HECHO · `evidencia/H2.S1.M3-retencion-aguas-arriba.txt` |

### H2.S2 — Esquema (fuente de verdad → DDL)
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H2.S2.M1 | `clave_idempotencia VARCHAR(100) NULL` en `devolucion_comision`, `movimiento_fondo`, `abono_recuperacion`, `deduccion_entrega` (puml + `COLUMNAS_AGREGADAS`) y UNIQUE parciales nombrados en `Restricciones.md` | DDL generado contiene columnas e índices; segunda generación sin diff | `python3 scripts/generar_ddl.py && python3 scripts/extraer_sql.py` exit 0, y repetirlos → `git diff --stat` vacío respecto de la 1.ª | HECHO · `evidencia/H2.S2.M1-generacion-esquema.txt` |
| H2.S2.M2 | Aplicar `sql/aplicar.sql` en Postgres 16 limpio y re-aplicar (idempotente) | columnas e índices presentes; 2.ª aplicación sin error | `psql -v ON_ERROR_STOP=1 -f sql/aplicar.sql` ×2 exit 0 + `\d` | HECHO · `evidencia/H2.S2.M2-aplicacion-esquema.txt` |
| H2.S2.M3 | Guarda de base: duplicado de clave en las 4 tablas → 23505 | 4 × `unique_violation` | script SQL en `evidencia/` → 4 errores 23505 | HECHO · `evidencia/H2.S2.M3-guarda-unica.txt` |

### H2.S3 — `devolucion_comision` (CU-33)
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H2.S3.M1 | CU-33 recibe la clave del controlador, la persiste, y el reintento devuelve el mismo `devolucionId`; misma clave con otro monto → error de negocio | 2 llamadas = 1 fila, mismo id; concurrente = 1 fila | `:servicios:tarifas:test --tests '*CU33IdempotenciaTest*'` → PASS | HECHO · `evidencia/H2.S3-tarifas-cu33-cu31.txt` |
| H2.S3.M2 | Regresión CU-33 y web de comisiones | tests previos verdes | `--tests '*CU33*' --tests '*ComisionesController*'` → PASS | HECHO · `evidencia/H2.S3-tarifas-cu33-cu31.txt` |

### H2.S4 — `movimiento_fondo` (garantía)
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H2.S4.M1 | `IngresoAlFondo` y `CU29` escriben clave derivada del hecho; el mismo hecho con otro `eventoId` no duplica movimiento ni saldo | 1 movimiento, saldo +monto una vez, 2.º → `DUPLICADO` | `:servicios:garantia:test --tests '*CUIngresoAlFondoTest*'` → PASS | HECHO · `evidencia/H2.S4-garantia-movimiento-fondo.txt` |
| H2.S4.M2 | Regresión CU-29 | verde | `--tests '*CU29*'` → PASS | HECHO · `evidencia/H2.S4-garantia-movimiento-fondo.txt` |

### H2.S5 — Deriva y regresión
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H2.S5.M1 | Verificación de deriva modelo ↔ base para los esquemas en alcance (tabla/columna ausente, nulabilidad) | 0 divergencias | `python3 evidencia/verificar_deriva.py` → `DERIVA: 0` | HECHO · `evidencia/H2.S5.M1-deriva.txt` |
| H2.S5.M2 | Suites de los servicios tocados (aportes, tarifas, garantía, nucleo-financiero, entregas) de a una | verdes o fallos clasificados con evidencia | `./gradlew :servicios:<svc>:test` por servicio | HECHO · `evidencia/H2.S5.M2-regresion.txt` |

### H2.S6 — Gates de la bóveda (trabajo descubierto a mitad de camino, regla 20.6.6)
Al correr los gates de CI que leen el modelo, `verificar_boveda.py` y `verificar_criterios.py` quedaron en rojo **por
este trabajo** (en `dev` dan exit 0): las 4 restricciones nuevas no están citadas por ningún CU, las cifras de
restricciones de `planes/` quedaron desfasadas (194 → 198) y 5 pruebas nuevas no tienen criterio en la bóveda.
Amplía el alcance a `docs/CasosDeUso/CU-19, CU-22, CU-29, CU-33`, a 3 archivos de `planes/` (solo la cifra) y a
pruebas de rechazo en `servicios/garantia` y `servicios/entregas` (ya en alcance).

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H2.S6.M1 | Citar R-TAR-18 (CU-33), R-GAR-14/15 (CU-29), R-DES-07 (CU-22) y registrar los criterios gherkin de B-01 (CU-19) y R-TAR-18 (CU-33) | la bóveda cita las 4 y cada prueba nueva tiene su criterio | `python3 -I scripts/verificar_boveda.py` sin la falla de citas | HECHO · `evidencia/H2.S6-gates-boveda.txt` |
| H2.S6.M2 | Pruebas de rechazo en base: R-GAR-14 y R-GAR-15 (`CU29RechazosTest`), R-DES-07 (entregas, CU-22) | duplicado de clave → violación de `uq_*_clave` | `integrationTest --tests '*CU29RechazosTest*'` y la de entregas → PASS | HECHO · `evidencia/H2.S5.M2-regresion.txt` |
| H2.S6.M3 | Cifras de restricciones en `planes/` (194 → 198) | sin cifras desfasadas | `verificar_boveda.py` y `verificar_criterios.py` exit 0 | HECHO · `evidencia/H2.S6-gates-boveda.txt` |

## H3 — Cierre
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | `REPORTE.md` con avance en la primera línea y evidencia 91.6 / 97.7 | archivo con las tres secciones | `python3 .claude/hooks/plan_status.py` | HECHO · `REPORTE.md + `plan_status.py`` |
| H3.S1.M2 | Commit + push a la rama y aviso a la orquestadora | push OK | `git push -u origin claude/mvp-ejec1-dinero-idempotencia` exit 0 | HECHO · `evidencia/H3.S1.M2-push-intermedio.txt (push de 7d7fea4c) y push final` |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Docker Hub 429 | Testcontainers no arranca | imagen desde `mirror.gcr.io` re-etiquetada como `postgres:16` |
| Cambiar el modelo altera el catálogo de datos (`servicios/auditoria/.../catalogo-datos.json`) | CI 6i en rojo | regenerar con `catalogo_de_datos.py --escribir` y declararlo como desvío (archivo generado fuera del alcance listado) |
| Columna NULL no obliga al escritor futuro | duplicado posible si alguien escribe sin clave | UNIQUE parcial + todo escritor actual la escribe; se declara riesgo residual |

## H4 — Ronda de correcciones de la revisión REV-1 (`claude/mvp-rev1-dinero` @ 1a16c2f4, `INFORME.md`)
**CA:** Dado que la revisión encontró R1-01 (Alta) y R1-02..04 (Media), cuando se reenvía la rama, entonces cada
hallazgo está corregido con su prueba (que falla antes y pasa después cuando aplica) o registrado con su ID.
**DoD:** tests dirigidos contra Postgres real, regresión de los servicios tocados en verde, gates de bóveda en verde.
**Estado:** HECHO

Hallazgo del descubrimiento de esta ronda (2026-12-02, base 5433, rol real): `SET LOCAL ROLE svc_tarifas; SELECT … FROM
tarifas.devengo_comision … FOR UPDATE` → **`ERROR: permission denied for table devengo_comision`** (UPDATE revocado por
append-only, `03_permisos.sql:138`; producción conecta como `svc_tarifas`, `application.yml:11`). Por eso la corrección
sugerida (`FOR UPDATE` del devengo) **no sirve con el rol real**: se usa un candado consultivo por devengo, tomado por la
app y por el trigger con la MISMA clave. El mismo defecto afecta a `CU31DevengarComision:161` (`devengos.bloquear`):
fuera del pedido, se registra como hallazgo nuevo (EJ1-N1), no se corrige.

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H4.S1.M1 | R1-01 · test de carrera: 8 hilos, claves distintas, Bs 18 c/u sobre cobro Bs 18, por la app y por INSERT directo | FALLA con el código actual (devuelto > cobrado) | `integrationTest --tests '*CU33TopeConcurrenteTest*'` → FAIL pegado | HECHO · `evidencia/H4.S1-r101-carrera.txt` |
| H4.S1.M2 | R1-01 · `fn_tar_validar_devolucion` toma `pg_advisory_xact_lock` por devengo (fuente: `Restricciones.md`) y CU-33 toma el mismo candado antes de calcular el tope | el mismo test pasa: 1 fila, devuelto = cobrado | ídem → PASS; `psql` como `svc_tarifas` toma el candado sin error | HECHO · `evidencia/H4.S1-r101-carrera.txt` |
| H4.S2.M1 | R1-02 · `CHECK (clave_idempotencia IS NOT NULL) NOT VALID` en las 4 tablas; semillas y fixturas que insertan en ellas pasan clave estable; CU-33 rechaza clave nula | INSERT nuevo sin clave → 23514; semillas dev aplican ×2 | `psql` aplicar + sembrar dev ×2 exit 0; SQL de rechazo; tests | HECHO · `evidencia/H4.S2-r102-check-y-semillas.txt` |
| H4.S3.M1 | R1-03 · `registrarMovimiento` recibe la clave explícita del llamador (no la deriva), `requireNonNull`, contrato "vacío = el hecho ya estaba" en el Javadoc | clave nula → excepción, nunca una fila perdida en silencio | `integrationTest --tests '*CUIngresoAlFondoTest*' --tests '*FondoRepositorioClaveTest*'` → PASS | HECHO · `evidencia/H4.S2-S5-tests-dirigidos.txt` |
| H4.S4.M1 | R1-04 · web test de `0.00` → 422 `AP-CU19-02` y REPORTE corregido (cuadre en serie / concurrencia ya probada) | 422 observado por MockMvc | `webTest --tests '*PagosControllerWebTest*'` → PASS | HECHO · `evidencia/H4.S2-S5-tests-dirigidos.txt` |
| H4.S5.M1 | Bajas: R1-05 (comparar todo el pedido en el reintento de CU-33), R1-08 (`detalle.motivo` estable en CU-29); R1-06/07/09 registradas | reintento con otro motivo/forma/detalle/reclamo → AP-CU33-01 | `--tests '*CU33IdempotenciaTest*' --tests '*CU29*'` → PASS | HECHO · `evidencia/H4.S2-S5-tests-dirigidos.txt (R1-06/07/09 registradas en REPORTE)` |
| H4.S6.M1 | Regresión en serie (tarifas, garantía, aportes, entregas) + gates de bóveda + deriva | verde | comandos de H2.S5/H2.S6 | HECHO · `evidencia/H4.S6-regresion.txt + evidencia/H4.S6-gates-y-deriva.txt` |
| H4.S6.M2 | REPORTE actualizado, push y aviso a la orquestadora | push OK | `git push` exit 0 | HECHO · `REPORTE.md + push (SHA en el aviso a la orquestadora)` |

## H5 — EJ1-N1: candados `FOR UPDATE` sin privilegio con el rol real (pedido de la orquestadora, 2026-12-02)
**CA:** Dado el rol real de cada servicio (`svc_<esquema>`), cuando un caso de uso de los 5 servicios del alcance
serializa con un candado, entonces el candado se toma sin `42501` y la carrera que protegía sigue protegida, sin dar
UPDATE a tablas append-only.
**DoD:** barrido con 0 candados sin privilegio; tests con `SET LOCAL ROLE svc_*` rojo → verde; concurrencia; regresión.
**Estado:** HECHO

Barrido (`evidencia/H5.S1-barrido-antes.txt`): 14 candados, 2 sin privilegio — `tarifas.devengo_comision`
(`DevengoRepositorio.bloquear`, usado por `CU31DevengarComision.anotarCobro`) y `garantia.registro_incumplimiento`
(`ExpedienteRepositorio.bloquear`, usado por `CU25DeclararIncumplimiento.resolverDescargo`). Ambas con UPDATE revocado
por append-only. La base tampoco impide dos cargos `COBRADO` del mismo devengo (solo la aplicación lo hace).

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H5.S1.M1 | Barrido de candados contra el privilegio real de cada `svc_*` | lista completa con tabla y privilegio | `python3 -I evidencia/barrido_for_update.py` → 2 sin privilegio | HECHO · `evidencia/H5.S1-barrido-antes.txt` |
| H5.S2.M1 | Test con rol real de CU-31 `anotarCobro` y concurrencia de cobros (8 hilos) | FALLA antes (42501) | `integrationTest --tests '*CU31RolRealTest*'` → FAIL pegado | HECHO · `evidencia/H5.S2-cu31-rol-real.txt (rojo)` |
| H5.S2.M2 | `DevengoRepositorio.bloquear` pasa a candado consultivo; R-TAR-19 `uq_cargo_comision_cobrado` (un cobro por devengo, en la base) con su cita en CU-31 y prueba de rechazo | el mismo test pasa: 1 COBRADO con 8 hilos; la base rechaza un 2.º COBRADO | ídem → PASS; `--tests '*CU31RechazosTest*'` | HECHO · `evidencia/H5.S2-cu31-rol-real.txt (verde) + CU31RechazosTest R-TAR-19` |
| H5.S3.M1 | Test con rol real de CU-25 `resolverDescargo` rojo → verde; `ExpedienteRepositorio.bloquear` con candado consultivo | 42501 antes, resuelve después; 2 resoluciones simultáneas → 1 | `integrationTest --tests '*CU25RolRealTest*'` | HECHO · `evidencia/H5.S3-cu25-rol-real.txt` |
| H5.S4.M1 | Barrido otra vez, regresión de los 5 servicios en serie, gates y deriva | 0 sin privilegio; verde | `barrido_for_update.py` exit 0; regresión | HECHO · `evidencia/H5.S4-barrido-despues.txt + H5.S4-regresion.txt + H5.S4-gates-semillas-deriva.txt` |
| H5.S4.M2 | REPORTE, push y aviso | push OK | `git push` | HECHO · `REPORTE.md + push (SHA en el aviso a la orquestadora)` |

## H6 — Segunda vuelta de REV-1 (`claude/mvp-rev1-dinero` @ 4adf0334, INFORME § Segunda vuelta)
**CA:** Dado un operador con el único rol que tiene `REVERSO_AUTORIZAR` (`RESPONSABLE_RIESGOS`), cuando devuelve una
comisión facturada, entonces se emite la nota de crédito en la misma transacción, o el caso de uso falla: nunca sale la
plata sin el papel. Y R2-04, R2-03 y R1-08 quedan corregidos o registrados con su ID.
**DoD:** tests con rol real rojo → verde; regresión de los 5 servicios; gates.
**Estado:** HECHO

Descubrimiento: RLS solo en `factura_electronica` (`pol_factura_electronica_titular` = `fn_seg_rol_privilegiado() OR
fn_seg_es_sistema()`); `nota_credito_debito`, `devolucion_comision`, `devengo_comision` y `cargo_comision` no tienen
política. Decisión: leer la factura DEL devengo como sistema (`Datos.comoSistema`, patrón existente en
`RetencionRepositorio`), no ampliar la política a `RESPONSABLE_RIESGOS` (abriría toda la tabla a ese rol en cualquier
lectura). Ambigüedad A5: devengo cobrado sin factura → el caso de uso falla (el flujo de la bóveda emite la nota "sobre
la factura original"; supuesto conservador pedido por la orquestadora). Confirmar con Pablo.

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H6.S1.M1 | R2-01 · test con `svc_tarifas` + `app.rol=RESPONSABLE_RIESGOS`: devolución de un devengo facturado emite nota; sin factura falla sin devolver | FALLA con el código actual (notas=0) | `integrationTest --tests '*CU33RolRealTest*'` → FAIL pegado | HECHO · `evidencia/H6.S1-r201-nota-credito.txt (rojo)` |
| H6.S1.M2 | R2-01 · `facturaDe` como sistema acotado al devengo; sin factura → `AP-CU33-03` sin escribir nada | el mismo test pasa | ídem → PASS; `--tests '*CU33*'` | HECHO · `evidencia/H6.S1-r201-nota-credito.txt (verde)` |
| H6.S1.M3 | R2-01 · paso token → `app.rol` con un token real de `RESPONSABLE_RIESGOS` (web, MockMvc con la cadena de seguridad real) | `app.rol` del token llega al caso de uso | `webTest --tests '*ComisionesControllerWebTest*'` | HECHO · `evidencia/H6.S1-r201-nota-credito.txt (ComisionesControllerWebTest)` |
| H6.S2.M1 | R2-04 · `presentarDescargo` concurrente (rol real): reproducir; si duplica, candado del expediente | 1 descargo con 4 hilos | `integrationTest --tests '*CU25RolRealTest*'` | HECHO · `evidencia/H6.S2-r204-descargo.txt` |
| H6.S3.M1 | R2-03 · plan de backfill y validación (expandir → migrar → contraer) documentado y ensayado en una base sembrada con dev y migrada | VALIDATE pasa tras el backfill ensayado | `psql` sobre base `resembrar` → salida pegada | HECHO · `evidencia/H6.S3-ensayo-backfill.txt` |
| H6.S3.M2 | R1-08 · cerrado o registrado con ID | REPORTE lo dice | — | HECHO · `REPORTE § Segunda vuelta (R1-08: CU-29 cerrado; AP-CU19-02 registrado como R1-08b)` |
| H6.S4.M1 | Regresión de los 5 servicios, gates, push y aviso | verde | regresión en serie | HECHO · `evidencia/H6.S4-regresion.txt` + `evidencia/H6.S4-gates.txt` + push |

## H7 — EJ1-N2, parte que no es de negocio: el imputado ve su propio expediente (regla 91.4, debido proceso)
**CA:** Dado un expediente declarado, con el rol real `svc_garantia`, cuando el imputado (PARTICIPANTE) presenta su
descargo, entonces lo ve y lo presenta; otro participante no lo ve; el imputado no puede resolverse a sí mismo. Quién
resuelve (organizador vs. backoffice, P-12) NO se toca.
**DoD:** test con rol real rojo → verde; regresión de los 5 servicios con `--rerun`; gates.
**Estado:** HECHO

Descubrimiento: la política sale de `fn_seg_aplicar_rls()` en `docs/Restricciones.md`; `registro_incumplimiento` cae en
"denegar por omisión" (solo privilegiados o sistema). Existe la lista `lectura_por_titular` (titular LEE lo suyo por
`usuario_id`; escribir sigue siendo de privilegiados o sistema). `descargo_participante` no tiene `usuario_id`: sin RLS.
Cambio mínimo: agregar `registro_incumplimiento` a `lectura_por_titular`.

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H7.S1.M1 | Tests de rol real: imputado presenta; otro participante no ve; imputado no se resuelve a sí mismo | FALLA el primero con el código actual | `integrationTest --tests '*CU25RolRealTest*'` → FAIL pegado | HECHO · `evidencia/H7-ej1n2-titular.txt (rojo)` |
| H7.S1.M2 | `registro_incumplimiento` en `lectura_por_titular` (fuente `Restricciones.md` → `extraer_sql.py`) | los tres pasan; con `svc_garantia`: PARTICIPANTE titular=1, otro=0, escritura del titular denegada | ídem → PASS + `psql` | HECHO · `evidencia/H7-ej1n2-titular.txt (verde + psql)` |
| H7.S2.M1 | Regresión `--rerun`, gates, push y aviso | verde | regresión en serie | HECHO · `evidencia/H7-regresion.txt + evidencia/H7-gates.txt + push` |

## H8 — B-39: lectura de las obligaciones del participante en `aportes` (pedido de la orquestadora, hallazgo de EJEC-3)
**CA:** Dado un participante autenticado, cuando la app pide una obligación suya o sus obligaciones abiertas, entonces
recibe importe pendiente exacto con moneda, vencimiento, estado y periodo; la de otra persona es 404 sin confirmar que
existe; el listado está paginado.
**DoD:** contrato + web test con matriz negativa + integración con rol real `svc_aportes`; clientes Angular/Dart,
Postman y catálogo de operaciones regenerados; regresión.
**Estado:** HECHO

Descubrimiento: `obligacion_aporte` no tiene `usuario_id` (sin RLS de titular): la pertenencia participante → usuario
es de `grupos` y se pregunta con `PertenenciaDelParticipante` (patrón F1.L1.M07: fuera de la transacción, falla
cerrado, ajeno = 404). "Abierta" se toma de `EstadoDelParticipanteRepositorio` (`PENDIENTE`, `PROGRAMADO`, `EN_MORA`,
`VENCIDO`, `PAGADO_PARCIAL`). `ObligacionPendiente` (primera cuota) solo trae id y monto: schema nuevo
`ObligacionDelParticipante`. Paginación por cursor como `listarTarifarios`. `nombreDelGrupo` de la propuesta de EJEC-3
NO se incluye: es dato de `grupos` (regla 98.1; la app ya lo tiene de `GET /grupos/participaciones`).
Desvío de alcance: el catálogo de operaciones se escribe también en `apps/backoffice/...` (generado por
`generar_catalogo_operaciones.py`); se regenera y se declara.

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H8.S1.M1 | Contrato: `GET /aportes/obligaciones/{obligacionId}` y `GET /aportes/participantes/{participanteId}/obligaciones-abiertas` (paginado) | compila la API generada | `generarApi` + `compileJava` exit 0 | HECHO · `evidencia/H8.S2-artefactos-y-gates.txt (generarApi/compila)` |
| H8.S1.M2 | Caso de uso de lectura + repositorio + controlador | propio → 200 con saldo_pendiente/moneda/vence/estado/periodo; ajeno → 404 | `integrationTest --tests '*ObligacionesDelParticipanteTest*'` (rol real `svc_aportes`) | HECHO · `evidencia/H8.S1-b39-tests.txt` |
| H8.S1.M3 | Web test: 200, 404 ajeno, 401 sin token, 403 sin permiso, 400 límite inválido | matriz negativa | `webTest --tests '*ObligacionesDelParticipanteWebTest*'` | HECHO · `evidencia/H8.S1-b39-tests.txt` |
| H8.S2.M1 | Clientes Angular/Dart, Postman, catálogo de operaciones regenerados; gates | sin divergencia | `generarClientes`, `generar_postman.py`, `generar_catalogo_operaciones.py`, `verificar_pruebas_web.py` | HECHO · `evidencia/H8.S2-artefactos-y-gates.txt` |
| H8.S3.M1 | Regresión de los 5 servicios con `--rerun`, push y aviso | verde | regresión en serie | HECHO · `evidencia/H8.S3-regresion.txt + push` |

## H9 — Tercera vuelta de REV-1 (`claude/mvp-rev1-dinero` @ b6582622, § Tercera vuelta)
**CA:** Dado el rol real `svc_garantia`, cuando el imputado intenta auto-aceptar su descargo o leer descargos ajenos,
entonces la base lo rechaza (0 filas / violación de política), y el flujo normal presentar → resolver sigue funcionando;
el listado de B-39 contesta 404 a toda participación que no sea demostradamente de la sesión; un 5xx de `grupos` sale
como `AP-CU21-07`.
**DoD:** tests con rol real rojo → verde; `ci_pasos.sh` «FALLOS: ninguno»; regresión de los 5 servicios con
`--rerun-tasks`.
**Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H9.S1.M1 | R3-03 · test con `svc_garantia`: auto-aceptación del imputado y lectura ajena | FALLA hoy (UPDATE 1; lee ajenos) | `integrationTest --tests '*CU25RolRealTest*'` → FAIL pegado | HECHO · `evidencia/H9.S1-r303-descargo.txt` |
| H9.S1.M2 | R3-03 · RLS en `descargo_participante`, `historial_estado_incumplimiento`, `evidencia_incumplimiento` (titular lee lo suyo; inserta su descargo PRESENTADO; cambiar estado solo privilegiado/sistema) + R-GAR-16 (trigger: `resuelto_por` ≠ imputado), en `Restricciones.md` | auto-aceptación rechazada; ajeno 0 filas; presentar y resolver OK | ídem → PASS; `rechaza por R-GAR-16` | HECHO · `evidencia/H9.S1-r303-descargo.txt` |
| H9.S2.M1 | R3-02 · el listado de B-39 falla cerrado: sin obligaciones o inexistente → 404 (pertenencia estricta solo para el listado) | inexistente, ajena sin obligaciones, ajena con obligaciones → vacío | `--tests '*CU21ObligacionesDelParticipanteTest*'` | HECHO · `evidencia/H9.S2-r302-listado.txt` |
| H9.S3.M1 | R3-05 · test del adaptador real `HechosDeGruposPorHttp` contra un servidor simulado (200/4xx/5xx/timeout/cuerpo roto); todo lo no-200 → vacío → `AP-CU21-07` | 5xx y cuerpo roto no salen como AP-DOM-01 / 500 | `test --tests '*HechosDeGruposPorHttpTest*'` | HECHO · `evidencia/H9.S3-r305-adaptador.txt` |
| H9.S4.M1 | R3-04 y R1-08: registrados con motivo e ID (decisión de negocio / cambio de contrato) | REPORTE lo dice | — | HECHO · `REPORTE.md § Tercera vuelta (R3-04, R1-08b, R3-02b)` |
| H9.S5.M1 | `ci_pasos.sh`, regresión `--rerun-tasks`, push y aviso | verde | ver archivos | HECHO · `evidencia/H9.S5-ci-y-regresion.txt` |
