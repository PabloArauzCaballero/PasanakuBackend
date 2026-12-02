# Reporte — EJEC-7 · Importe con moneda en el contrato de nucleo-financiero (UX-P-02)

> **AVANCE: 36 / 37 — 97,3 %.** B-47 + R5-17 + REV-7 R7-14..R7-17: el reverso escribe (o adopta) su contra-asiento en la misma transacción; R-AUD-15 y R-BIL-33 sostienen el 1:1 en la base, con chequeo de duplicados dentro de `aplicar`; `transaccion_reversada` lleva a `aportes` la obligación. Regresión 750/750 con `--rerun-tasks`; `ci_pasos.sh` «FALLOS: ninguno». Peldaño `TESTED`. Abierto (DECISION_REQUIRED, Pablo): la cuota pagada y revertida en `aportes`, los contra-asientos retroactivos en datos reales y si se permite reversar un REVERSO.

- Fecha: 2026-12-02 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mvp-ejec7-importe-con-moneda` (base `dev` `da44e755`)
- Peldaño de evidencia alcanzado: backend `TESTED` (dirigidos + regresión completa del servicio contra Postgres real +
  mutante); esquema `TESTED` (actualización con FK activas + CHECK); simulado y backoffice `TESTED` (vitest real);
  clientes Dart `RUNS` (generados, sin `dart analyze`). Sin E2E de UI ni despliegue: el trabajo queda en `TESTED`.
- **Corrección de la versión anterior (R7-06):** la versión sobre `2119b2aa` decía «verificadores del repo PASS (exit 0)»
  habiendo corrido solo 6 scripts; omitió 6d, 6i y la prueba de contrato del simulado, que estaban en rojo, y su
  Pendiente solo nombraba el catálogo de operaciones. Era una sobre-afirmación. Esta versión lista cada paso con su salida.

## Qué cambió en el contrato (`nucleo-financiero.yaml` 1.5.0 → 1.6.0, ADITIVO)

| Esquema | Campo nuevo | Tipo | Fuente real del valor |
|---|---|---|---|
| `CierreDiarioEnLista` | `moneda` (requerido, nullable) | `BOB \| USD \| null` | columna nueva `cierre_diario.moneda`, escrita por CU-51 con la moneda del recaudo que informa `aportes` (`RecaudoDelDia.PorMoneda.moneda`). `null` = cierre anterior a 1.6.0 o día sin recaudo. |
| `ReversoEnLista` | `moneda` (requerido) | `BOB \| USD` | `transaccion_billetera.moneda` de la transacción original (JOIN por `transaccion_original_id`, FK y columna NOT NULL). |

- No se quitó ni renombró ningún campo; `totalRecaudado/totalConciliado/totalExcepciones/montoReversado` siguen iguales.
- Descripciones de `listarCierresDiarios`/`listarReversos` actualizadas (ya no dicen «SIN moneda»); changelog 1.6.0 en `info`.
- Ningún literal `BOB` en código de producción: lo prueba el mutante (ver Evidencia).

## Completado

| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Barrido del contrato propio: 4 importes sin moneda (3 de cierre, 1 de reverso) | `barrido_importes.py nucleo-financiero.yaml` | PASS · `evidencia/H1.S1.M1-barrido-nucleo.txt` |
| H1.S1.M2 | `cierre_diario.moneda CHAR(3) NULL` por el generador (`COLUMNAS_AGREGADAS`), aplicado sobre una base con el esquema de `dev` (camino de actualización) y re-aplicado (idempotente) | `python3 scripts/generar_ddl.py` ×2 · `psql -f sql/aplicar.sql` ×2 | PASS · `evidencia/H1.S1.M2-*.txt` |
| H1.S1.M3 | Contrato 1.6.0 con `moneda`; servidor generado y compilado | `./gradlew :servicios:nucleo-financiero:compileJava compileTestJava` | PASS · BUILD SUCCESSFUL; `evidencia/H1.S1.M3-barrido-despues.txt` (0 importes sin moneda) |
| H1.S1.M4 | Reverso con la moneda del mayor (BOB y **USD**) | `integrationTest --tests '*CU14ReversosTest'` | PASS 4/4 · `evidencia/H1.S1.M4-M5-integracion-dirigida.txt` |
| H1.S1.M5 | CU-51 guarda la moneda del recaudo (BOB, **USD**), día sin recaudo → NULL, importe sin moneda → rechazado al construir la entrada; el listado la devuelve | `integrationTest --tests '*CU51*'` | PASS 27/27 · mismo archivo |
| H1.S1.M6 | Web: `moneda` en la respuesta (USD, BOB) y `null` explícito (clave presente) para cierre sin moneda | `webTest --tests '*CustodiaControllerWebTest' '*ContabilidadControllerWebTest'` | PASS 18/18 · `evidencia/H1.S1.M6-webtest-dirigido.txt` |
| H1.S2.M1 | Clientes Angular y Dart regenerados con `moneda` | `./gradlew :servicios:nucleo-financiero:generarClientes` | PASS · `evidencia/H1.S2.M1-clientes.txt` |
| H1.S2.M3 | Verificadores del repo: seguridad, bóveda, carriles, inventario de endpoints, límites de contrato, deriva `sql/`, postman | ver archivo | PASS (exit 0) · `evidencia/H1.S2.M3-verificadores.txt`, `H1.S2.M3-postman.txt` |
| H1.S2.M2 | Regresión completa del servicio: test 109, webTest 113, integrationTest 516, 0 fallos, 0 skip | `./gradlew :servicios:nucleo-financiero:test webTest integrationTest --continue` | PASS · BUILD SUCCESSFUL · `evidencia/H1.S2.M2-regresion-servicio.txt` |
| H3.S1.M1 | R7-01 · catálogo de operaciones regenerado (autorizado por la orquestadora): `catalogo-operaciones.json` + `operaciones.json` | paso CI «Catálogo de operaciones … sin divergencia» | PASS exit 0 · `evidencia/H3-ci-pasos.txt` |
| H3.S1.M2 | R7-02 · criterio gherkin «reverso en USD» en `CU-14 Reversar una transacción.md` | `python3 scripts/verificar_criterios.py` (6d) | PASS exit 0 · `evidencia/H3-ci-6d-verificar-criterios.txt` |
| H3.S1.M3 | R7-03 · catálogo de datos con `cierre_diario.moneda` y `ck_cierre_diario_moneda` | paso 6i | PASS exit 0 · `evidencia/H3-ci-pasos.txt` |
| H3.S1.M4 | R7-04 · ejemplos del simulado con `moneda` (cierres: ok `BOB`, adverso `null`; reversos: ok `BOB`, adverso `USD`) | `yarn workspace @aportaya/simulado test:front` + control con ejemplos de `dev` + `@aportaya/backoffice test:front` | PASS 427/427; control 2 FAIL `must have required property 'moneda'`; backoffice 1434/1434 · `evidencia/H3-ci-f2-*.txt` |
| H3.S1.M5 | R7-05 · `ck_cierre_diario_moneda CHECK (moneda IS NULL OR moneda IN ('BOB','USD'))` en `docs/Restricciones.md` (R-BIL-29) → `sql/40_reglas/restricciones.sql`; mapeado a R-BIL-29 por `erroresCatalogo` | psql (XYZ, bob rechazados; USD entra) · `CU51RechazosTest` · `./gradlew erroresCatalogo` | PASS · `evidencia/H3-esquema-actualizacion-fk-activas.txt`, `H3-R7-05-R7-08-integracion.txt`, `H3-ci-4b-errores-catalogo.txt` |
| H3.S1.M6 | R7-07 · camino de actualización re-probado con usuario sintético y FK activas: la fila previa queda con `moneda` NULL; 2ª aplicación idempotente | `psql -f aplicar.sql` (dev → rama, ×2) | PASS exit 0 · `evidencia/H3-esquema-actualizacion-fk-activas.txt` |
| H3.S1.M7 | R7-08 · mensaje de AP-CU51-07: «…el cierre diario guarda una sola moneda por día» | `integrationTest --tests '*CU51CierreDesdeContabilidadTest'` | PASS 9/9 · `evidencia/H3-R7-05-R7-08-integracion.txt` |
| H3.S1.M8 | R7-06/09/10/11 · REPORTE con cada paso de CI y su salida, reversibilidad, Info registradas; regresión final | `./gradlew :servicios:nucleo-financiero:test webTest integrationTest` | PASS 739/739 · `evidencia/H3-regresion-servicio.txt` |
| H2.S1.M1 | Barrido de solo lectura de los otros 14 contratos | `barrido_importes.py servicios/*/…yaml` | PASS · `evidencia/H2-barrido-clasificado.md` |

## A medias

ninguna — H1.S2.M4 está en Pendiente (no se empezó: fuera de alcance).

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S2.M4 · Regenerar el catálogo de operaciones | DESCARTADO como microtarea propia: hecho en H3.S1.M1 tras la autorización de la orquestadora | — |
| UI del portal lee `moneda` | TODO (fuera de alcance) | EJEC-3/EJEC-4 (`apps/**`): mostrar `moneda` y dejar «moneda no registrada» solo para `null`. |
| Backfill de cierres históricos | DECISION_REQUIRED | No hay fuente persistida de su moneda en este esquema; se podría reconstruir preguntando a `aportes` el recaudo de cada fecha. Decide: Pablo Arauz (dueño M3). |
| 15 importes sin moneda en otros servicios (+5 a confirmar) | TODO (otros dueños) | Repartir por la orquestadora: tabla en `evidencia/H2-barrido-clasificado.md`. |

## Barrido de los otros servicios (resumen; detalle archivo:línea en `evidencia/H2-barrido-clasificado.md`)

| Servicio | Importes sin moneda | A confirmar |
|---|---|---|
| aportes | 1 (`EntradaProveedor.comisionFija`) | 0 |
| cumplimiento | 5 (`limitesNuevos[].monto`, `limitesSandbox.montoOperacion`, `montoReclamado`, `ReporteRegulatorioEnLista.montoTotal`, `perdidaCuantificada`) | 0 |
| garantia | 1 (`RestriccionVigente.montoQueLaLevanta`) | 0 |
| grupos | 1 (`SalidaGrupo.fondoPorPeriodo`) | 0 |
| organizador | 2 (`Habilitacion.limiteDeMonto`, `EntradaEvaluacion.limiteDeMontoDelNivel`) | 0 |
| tarifas | 5 (`deltaIngresoEstimado` ×2, `saldoDeLaCuentaDeIngresos`, `totalCobrado`, `ingresoNeto`) | 0 |
| inversiones | 0 | 5 (valores **por cuota**: `valorCuota` ×2, `marcaMaximaPrevia/Nueva`, `cuotaNetaEstimada`) |
| auditoria, entregas, erp, identidad, notificaciones, publicidad, transparencia | 0 | 0 |

## Evidencia

Índice de `evidencia/`:

- `barrido_importes.py` — script de barrido (solo lectura).
- `H1.S1.M1-barrido-nucleo.txt`, `H2-barrido-linea-base.txt`, `H2-barrido-clasificado.md`, `H1.S1.M3-barrido-despues.txt`.
- `H1.S1.M2-generar-ddl.txt`, `H1.S1.M2-esquema-antes.txt`, `H1.S1.M2-esquema-aplicado.txt`.
- `H1.S1.M4-M5-integracion-dirigida.txt`, `H1.S1.M4-M5-mutante-bob.txt`, `H1.S1.M6-webtest-dirigido.txt`.
- `H1.S2.M2-regresion-servicio.txt`, `H1.S2.M1-clientes.txt`, `H1.S2.M3-verificadores.txt`, `H1.S2.M3-postman.txt`, `H1.S2.M3-catalogo-operaciones.txt`.

```text
$ psql -f sql/aplicar.sql   # esquema NUEVO sobre una base con el esquema de dev
exit=0
 moneda            | character                |                        3 | YES
$ segunda aplicacion (idempotencia)
exit=0
```

```text
$ MUTANTE: moneda "BOB" literal en TesoreriaRepositorio.reversos y en CierreDiarioDesdeContabilidad.cerrar
   FAIL · Dado un reverso de una transaccion en USD · … Entonces el monto viaja con moneda USD, la de la transacción original del mayor
   FAIL · Dado un día cuyo recaudo informado por aportes es en USD · … Entonces el cierre guarda USD, … no un BOB supuesto
TOTAL tests=13 fallidos=2
```
(el código se restauró después; las dirigidas volvieron a verde.)

### Pasos de CI que tocan contratos, catálogos, criterios, esquema y frontend (R7-06)

Corridos sobre el árbol commiteado `65aae0d7` con `evidencia/ci_pasos.sh` (mismos comandos que `.github/workflows/ci.yml`);
salida literal completa en `evidencia/H3-ci-pasos.txt`.

| Paso de CI | Resultado | Evidencia |
|---|---|---|
| 4b · `./gradlew erroresCatalogo` (`ck_cierre_diario_moneda=R-BIL-29`) | exit 0 | `H3-ci-4b-errores-catalogo.txt` |
| 5 · `generar_ddl.py` + `git diff --exit-code -- sql/` | exit 0 | `H3-ci-pasos.txt` |
| 6 · `verificar_boveda.py` | exit 0 | idem |
| 6b · `verificar_seguridad.py` | exit 0 (7 avisos preexistentes, ajenos) | idem |
| 6c · `verificar_carriles.py` | exit 0 (2 avisos preexistentes) | idem |
| 6g · `verificar_maqueta.py` | exit 0 | idem |
| 6d · `verificar_criterios.py` | exit 0 (era exit 1 en `2119b2aa`) | idem |
| 6i · narrativas + `test_catalogo_de_datos` + catálogo de datos sin diff | exit 0 (era exit 1) | idem |
| 6f · `verificar_pruebas_web.py` | exit 0 | idem |
| 6j · `validar_flujos.py` | exit 0 (1 aviso preexistente) | idem |
| 6e · `generar_k8s.py` | exit 0 | idem |
| 6h · límites Compose + diff | exit 0 | idem |
| 12 · `./gradlew generateOpenApiClients --no-parallel --no-build-cache` + 3 `test -s`/`grep` | exit 0 | `H3-ci-12-clientes.txt` |
| Postman sin divergencia | exit 0 | `H3-ci-pasos.txt` |
| Catálogo de operaciones sin divergencia | exit 0 (era exit 1) | idem |
| `boveda-y-esquema.yml` · `inventario_endpoints.py --check` | exit 0 | idem |
| `boveda-y-esquema.yml` · `verificar_contratos_limites.py` | exit 0 | idem |
| f0c · `yarn install --immutable` | exit 0 | (corepack con `COREPACK_NPM_REGISTRY`: `repo.yarnpkg.com` bloqueado por la red de la sesión, 403) |
| f0d · `yarn workspace @aportaya/tokens build` · `@aportaya/simulado build` | exit 0 | `H3-ci-f2-simulado.txt` |
| f1 · lint + typecheck de `@aportaya/simulado` y `@aportaya/backoffice` | exit 0 ×4 | `H3-ci-f1-lint-typecheck.txt` |
| f2 · `test:front` de `@aportaya/simulado` (427/427) y `@aportaya/backoffice` (200 archivos, 1434/1434) | exit 0 | `H3-ci-f2-simulado.txt`, `H3-ci-f2-backoffice.txt` |
| f2 · parte Flutter, f0d `diseno-flutter`/`movil` build, `app · *` | **BLOCKED** — `flutter`/`dart` no instalados en el contenedor. No hay consumidor Dart de `CierreDiarioEnLista`/`ReversoEnLista` (grep de REV-7 = 0), ni ejemplos tocados que lea Flutter fuera de los dos JSON ya validados por la prueba de contrato. | — |
| f2 · resto de workspaces JS (`web`, `ui`, `tokens`, `dominio-cliente`, `tutoriales`) | no corridos: no tocados por EJEC-7 | — |
| 13b · webTest y regresión completa del servicio sobre `65aae0d7` (test 109, webTest 113, integrationTest 517) | exit 0 · 739/739, 0 skip | `H3-regresion-servicio.txt` |

### Regla 91.6 (dinero) — qué aplica

1. **Asientos generados:** ninguno. El cambio no mueve dinero: agrega un atributo descriptivo a una fila de cierre y lee
   la moneda de una transacción existente. No se tocó `asiento_contable` ni `movimiento_*`.
2. **Idempotencia:** el cierre sigue idempotente por fecha — `CU51CierreDesdeContabilidadTest.reintento` PASS (mismo
   `cierreId`, una fila). La columna se escribe en el mismo `INSERT`; un reintento no la reescribe.
3. **Cuadre:** no cambia ningún total; `CU51Test.cuadre` PASS.
4. **Reversa:** el listado de reversos ahora trae la moneda de la transacción original; no se generó contra-asiento nuevo.
5. **Redondeo:** sin cambio — los importes se siguen publicando con `setScale(2, UNNECESSARY)`.

### Regla 90.6 (seguridad)
- Amenaza: exponer datos de más en un listado de Auditoría. Control: `moneda` es un código ISO, no dato personal; los
  endpoints mantienen `@Permiso("AUDITORIA_LEER")` y su matriz 401/403 sigue en verde (`CustodiaControllerWebTest`).
- Riesgo residual: ninguno nuevo.

## No cubierto

- Parte Flutter de f0d/f2 y los pasos `app · *` de la CI: `flutter`/`dart` no instalados en el contenedor (BLOCKED,
  ver tabla de pasos de CI). La app no consume estos modelos.

- Integración real contra `aportes` (el recaudo vino del doble `AportesDoble` de las pruebas existentes, en los tres
  niveles: BOB/USD correcto, día sin recaudo límite, dos monedas inválido).
- Compilación del paquete Dart (`dart analyze`) y del cliente Angular: solo se generaron y se verificó por grep.
- UI del portal (fuera de alcance): la captura de «4,44 · sin moneda» no se re-tomó.
- Base de TEST desplegada: el `ADD COLUMN IF NOT EXISTS` se probó sobre una base local con el esquema de `dev`, no en TEST.
- Un reverso cuya transacción original tuviera más de una moneda: imposible por diseño (`transaccion_billetera.moneda`
  es una sola columna NOT NULL).

## Desvíos del plan

- **Archivos fuera de `servicios/nucleo-financiero/**`:** `docs/entidades/03_aportes_pagos_qr.puml` (+1 línea),
  `scripts/generar_ddl.py` (+1 entrada en `COLUMNAS_AGREGADAS`) y lo que el generador regeneró (`sql/10_tablas/…/cierre_diario.sql`,
  `sql/15_infra/columnas_agregadas.sql`, `sql/15_infra/nulabilidad.sql`, `sql/60_semillas/24-metadata-comentarios.sql`,
  `scripts/metadata_enriquecida.json`). Motivo: el cierre no guardaba su moneda en ninguna parte; devolverla «desde su
  fuente real» exige persistirla, y la regla 97.1 obliga a hacerlo por el generador (no DDL a mano). Mismo mecanismo y
  forma que F1.L1.M12 (`reembolso.moneda`, `conciliacion.moneda`…).
- `postman/coleccion/nucleo-financiero.postman_collection.json`: regenerado (2 descripciones), lo exige el paso de CI.
- `clientes/dart/nucleo-financiero/lib/aportaya_cliente_nucleofinanciero.dart` (barril versionado): la regeneración
  agrega 3 exports que faltaban desde 1.4/1.5 (`bloqueo_en_lista`, `pagina_de_bloqueos`, `salida_levantamiento_bloqueo`):
  el barril estaba desactualizado en `dev`.
- Catálogo de operaciones: no regenerado en la primera entrega (fuera de alcance); regenerado en H3 tras la autorización
  de la orquestadora (2026-12-02). Fuera de `servicios/nucleo-financiero/**` en H3, también por sus generadores o como
  fuente de verdad: `docs/Restricciones.md` (+1 CHECK), `docs/CasosDeUso/CU-14 …md` (+1 criterio), `docs/catalogo-de-datos.md`,
  `servicios/auditoria/…/catalogo-datos.json` y `catalogo-operaciones.json`, `apps/backoffice/…/operaciones.json` (solo
  ese derivado) y `packages/simulado/ejemplos/nucleo-financiero/{listarCierresDiarios,listarReversos}.json`.
- El build del simulado creó `packages/simulado/ejemplos/aportes/emitirAvisoDePagoSimulado.json` (ajeno) y entró por
  error en `5cd486c4`; se sacó en `65aae0d7`.

## Riesgos residuales

- **Cliente nuevo contra servidor viejo:** el Dart generado marca `moneda` como `required: true`; contra un servidor 1.5.0
  la deserialización fallaría por clave ausente. Orden de despliegue: backend primero. (Angular no valida en runtime.)
- **Cierres históricos con `moneda = null`:** seguirán mostrándose como «moneda no registrada» hasta un backfill.
- La base ahora impide una moneda fuera de dominio (`ck_cierre_diario_moneda`, R7-05). Lo que **no** impide la base es
  un cierre NUEVO con totales ≠ 0 y moneda NULL: lo impide el constructor de `EntradaCierre` (único camino de
  escritura). No se agregó `CHECK (moneda IS NOT NULL OR totales = 0) NOT VALID` porque `cierre_diario` NO es
  append-only (R-BIL-12 permite `UPDATE` de `cuadrado`/`reabierto_en`): un `UPDATE` sobre una fila vieja con importes
  y sin moneda violaría esa CHECK aun con `NOT VALID`. Queda como contracción futura, después de un backfill.
- `Moneda.valueOf` en la lectura de reversos lee `transaccion_billetera.moneda`, que no tiene CHECK de dominio
  (preexistente, ajeno a EJEC-7): un valor inválido ahí tiraría el listado con 500. Registrado como **R7-05b** para el
  dueño del modelo M10. En cierres ya no puede pasar (la CHECK lo impide).
- **Reversibilidad (R7-09, regla 97.3.1):** el cambio es aditivo. Vuelta atrás, en este orden: (1) revertir el código
  que escribe/lee `moneda` (los commits de EJEC-7); (2) `ALTER TABLE nucleo_financiero.cierre_diario DROP CONSTRAINT
  ck_cierre_diario_moneda; ALTER TABLE nucleo_financiero.cierre_diario DROP COLUMN moneda;` vía el generador
  (quitar la línea del `.puml`, la entrada de `COLUMNAS_AGREGADAS` y el bloque de `Restricciones.md`, y regenerar).
  Se pierde solo la moneda de los cierres hechos después del despliegue; ningún dato previo.
- **R7-10 (Info, registrado):** el modelo Java generado pone `@NotNull` en `CierreDiarioEnLista.getMoneda()` aunque es
  nullable (el generador `spring` no traduce `type: [.., 'null']`); inocuo mientras no se validen respuestas. En Dart,
  sumar un valor al `enum` de `moneda` será incompatible para clientes viejos (`$enumDecode` lanza).
- **Info:** `generateOpenApiClients` reescribe los barriles Dart versionados de otros 6 servicios (aportes,
  cumplimiento, garantia, identidad, notificaciones, tarifas): estaban desfasados en `dev`. No son de EJEC-7: se
  revirtieron en el árbol; la CI no los compara.

## Decisiones y ambigüedades

- **AMB-1** (`null` para cierres viejos y días sin recaudo, nunca BOB). Confirmar: Pablo Arauz / orquestadora.
- **AMB-2** (agregar propiedad a respuestas con `additionalProperties: false` es compatible para los consumidores
  generados). Confirmar: orquestadora.
- `moneda` del cierre declarada **requerida y nullable** (la clave siempre viaja; el valor puede ser null) para que la UI
  distinga «no registrada» de «no enviada».
- AP-CU51-07 (recaudo en dos monedas) se mantiene: `cierre_diario` guarda UNA moneda por día.

---

# H4 — B-47 (S1, dinero): el reverso no dejaba contra-asiento en el mayor

- Origen: orquestadora (2026-12-02), hallado por EJEC-5 (`claude/mvp-ejec5-punta-a-punta` @ 25559c9e, fallo B7).
- Commits: `8bfcde17` (fix + pruebas), `5bdac084` (reporte), `678ecdac` (cifras 194 → 195) y el de cierre.

## Cierre de B-47 — pasos de CI y regresión

| Verificación | Resultado | Evidencia |
|---|---|---|
| Regresión `./gradlew :servicios:nucleo-financiero:test webTest integrationTest --continue --rerun-tasks` | BUILD SUCCESSFUL · test 109, webTest 113, integrationTest 522 → **744/744**, 0 skip | `evidencia/H4-regresion-servicio-rerun.txt` |
| `ci_pasos.sh` (15 pasos de `ci.yml` + `boveda-y-esquema.yml`) sobre `678ecdac`, árbol limpio | **«FALLOS: ninguno»** | `evidencia/H4-ci-pasos.txt` |
| 1.ª corrida de `ci_pasos.sh` (antes de `678ecdac`) | 6 y 6b exit 1: cifras citadas «194 restricciones», ahora son 195 por R-AUD-15 → corregidas en `planes/00`, `05`, `06` y `docs/Seguridad.md` (precedente `16f71a67`) | idem (sobrescrita por la 2.ª; salida de la 1.ª en el commit `5bdac084..678ecdac`) |
| 4b `./gradlew erroresCatalogo` | exit 0 · `uq_asiento_contable_reversa_unica=R-AUD-15` | `evidencia/H4-dinero-91-6.txt` (contexto) |
| Frontend (f1/f2) | no aplica: B-47 no toca contrato, ejemplos ni `apps/` | — |
- **Aclaración de estado:** la orquestadora indicó que esta rama ya está integrada, pero `origin/dev` sigue en `da44e755`
  y no contiene ningún commit de EJEC-7. B-47 va como commits nuevos sobre la misma rama.

## Causa raíz (demostrada)

`CU14ReversarTransaccion.ejecutar` escribía el espejo en billetera con `libro.registrar(...)` (sin vínculo a asiento) y
**nunca llamaba a CU-24**, aunque la especificación de CU-14 (paso 3: «se genera el asiento_contable de reversa con
`asiento_reversa_id`») lo exigía. Además, nada en la base impedía dos contra-asientos del mismo original.

## Corrección

1. `ReversoRepositorio.original` lee `transaccion_billetera.asiento_contable_id`.
2. `CU14ReversarTransaccion.ejecutar`: si la original tiene asiento, escribe PRIMERO el contra-asiento con
   `CU24RegistrarAsiento.reversar` (inverso exacto, `REVERSADO`, `asiento_reversa_id` = original), y el espejo nace
   apuntándolo (`libro.registrarVinculada(..., new Vinculos(empty, contraAsiento), ...)`). Es el mismo orden que
   `ConsumoDeAportes`. Todo ocurre en la **misma transacción de base** (`autorizar` es `@Transactional` + `conContexto`): o
   se escriben los dos o ninguno. Si la original no tiene asiento, el comportamiento es idéntico al anterior
   (`registrar` = `registrarVinculada` con `Vinculos.ninguno()`): no se inventa un asiento.
3. **R-AUD-15** (base): `CREATE UNIQUE INDEX IF NOT EXISTS uq_asiento_contable_reversa_unica ON asiento_contable
   (asiento_reversa_id) WHERE asiento_reversa_id IS NOT NULL`, declarado en `docs/Restricciones.md` y generado por
   `generar_ddl.py`. `erroresCatalogo` lo mapea: `uq_asiento_contable_reversa_unica=R-AUD-15`.
4. La glosa del contra-asiento es `Reversa: CU-14 <tipo>, solicitud <id>`. No copia el motivo, que es texto libre del
   operador (regla 90.2.1).

## Pruebas (`CU14ContraAsientoTest`, rol real `SET LOCAL ROLE svc_nucleo_financiero`, `app.rol = BACKOFFICE`)

| Caso | Antes del fix | Después |
|---|---|---|
| Reversa simple de un aporte con asiento: contra-asiento inverso exacto, espejo enlazado, cuadre | FAIL «Expected size: 1 but was: 0» | PASS |
| Reversa duplicada: misma clave → misma solicitud; autorizar otra vez → `AP-CU14-05`; otra solicitud → `AP-CU14-01`; 1 contra-asiento | FAIL (0) | PASS |
| Doble autorización concurrente (2 hilos): uno `OK`, otro `AP-CU14-05`; 1 contra-asiento | FAIL (0) | PASS |
| `rechaza por R-AUD-15`: un INSERT directo de otro inverso del mismo original lo rechaza la base | FAIL (la base lo aceptaba) | PASS |
| Original sin asiento (transferencia P2P): espejo sin asiento, 0 asientos nuevos | PASS | PASS |
| Reversa **parcial** | SKIP: el contrato no la admite (`EntradaReverso` = `transaccionOriginalId, tipo, motivo`, sin monto, `additionalProperties: false`) | — |

Clasificaciones (regla 80.4), con evidencia en `evidencia/H4-*`:
- **TEST_BUG (mío):** la primera corrida usaba `app.rol = PARTICIPANTE`. La política `pol_movimiento_billetera_titular`
  solo deja ver movimientos ajenos a `BACKOFFICE`, `CUMPLIMIENTO` o `AUDITOR`, y R-BIL-01 fallaba al commit
  («sin movimientos»). `REVERSO_AUTORIZAR` es un permiso de operador (token `BACKOFFICE`, como `CU14ReversosTest`).
  Corregido al contexto real.
- **TEST_BUG (preexistente):** `CUConsumoDeAportesTest.reversaDelAporte` llamaba a mano a CU-24 y después a CU-14 para
  «compensar» el aporte: codificaba el defecto. Con el fix, la llamada manual es un segundo inverso y R-AUD-15 la
  rechaza. Se sacó el paso manual **sin quitar ninguna aserción** y se agregó una (el espejo apunta al contra-asiento).

Mutantes (`evidencia/H4-mutantes.txt`): M1, que escribe el contra-asiento pero no enlaza el espejo, muere con 2 FAIL. M2, que no escribe el contra-asiento, es el código previo al fix: muere con 4 FAIL.

## Regla 91.6 (dinero)

1. **Asientos generados** (`evidencia/H4-dinero-91-6.txt`, corrida real, ids sintéticos):
   ```text
   ASIENTO …4160 | CONFIRMADO | reversa_de=-       | debe=500.00 | haber=500.00 | lineas=[SG|0.00|500.00|BOB, SU|500.00|0.00|BOB]
   ASIENTO …e319 | REVERSADO  | reversa_de=…4160   | debe=500.00 | haber=500.00 | lineas=[SG|500.00|0.00|BOB, SU|0.00|500.00|BOB]
   ```
2. **Idempotencia:** reintento con la misma clave → misma solicitud; segunda autorización → `AP-CU14-05`; dos
   autorizaciones concurrentes → una sola ejecución. En los tres casos hay 1 contra-asiento y 1 transacción `REVERSO`. La
   base lo sostiene con R-AUD-15.
3. **Cuadre** mayor contra billetera (consulta `CU14ContraAsientoTest.CUADRE`, pegada en la prueba): sobre el par
   original + espejo, `billetera_movida=1000.00, mayor_debe=1000.00, mayor_haber=1000.00,
   billeteras_sin_volver_a_cero=0, cuentas_del_mayor_sin_volver_a_cero=0`.
4. **Caso de reversa:** el contra-asiento intercambia debe y haber cuenta por cuenta, con la misma moneda (R-AUD-12);
   el original queda intacto (`CONFIRMADO`, 2 líneas).
5. **Redondeo:** no aplica. El inverso copia los importes exactos de cada línea (`DECIMAL`), sin división ni conversión.

## Datos existentes (H4.S1.M5) — DECISION_REQUIRED de Pablo

- En semillas: **0**. Ninguna semilla (`60_semillas`, `61_dev`, `seeders/`) crea reversos. En una base sembrada como en la
  CI, la consulta de detección da 0 (`evidencia/H4-S1-M5-datos-existentes.txt`).
- En datos reales (servidor TEST, stack de EJEC-5): **no verificado**, porque no hay acceso desde esta sesión. El recorrido
  de EJEC-5 dejó al menos un reverso EJECUTADO sin contra-asiento en su stack descartable.
- **No se corrigió nada a mano.** Plan propuesto, que decide Pablo:
  1. Detectar con la consulta de solo lectura:
     ```sql
     SELECT r.id, r.transaccion_original_id, o.asiento_contable_id
       FROM nucleo_financiero.reverso_transaccion r
       JOIN nucleo_financiero.transaccion_billetera o ON o.id = r.transaccion_original_id
      WHERE r.estado = 'EJECUTADO' AND o.asiento_contable_id IS NOT NULL
        AND NOT EXISTS (SELECT 1 FROM nucleo_financiero.asiento_contable c
                         WHERE c.asiento_reversa_id = o.asiento_contable_id);
     ```
  2. Por cada fila, escribir el contra-asiento retroactivo con CU-24 `reversar` desde un trabajo idempotente (por
     `reverso_transaccion.id`, con fecha contable del día del reverso o del período abierto, según decida contabilidad).
     El espejo ya escrito queda sin `asiento_contable_id`, porque el libro es append-only: el vínculo lo lleva
     `asiento_reversa_id`.
  3. Antes de aplicar R-AUD-15 sobre una base con datos, verificar que no haya duplicados:
     `SELECT asiento_reversa_id, count(*) FROM nucleo_financiero.asiento_contable WHERE asiento_reversa_id IS NOT NULL
     GROUP BY 1 HAVING count(*) > 1;` debe dar 0, o el `CREATE UNIQUE INDEX` falla y corta `aplicar.sql`.

## Riesgos residuales (B-47)

- `CREATE UNIQUE INDEX` (sin `CONCURRENTLY`, como el precedente `uq_reembolso_clave`) toma un bloqueo de escritura
  breve sobre `asiento_contable` al aplicarse. Es aceptable por su tamaño actual; regla 97.3.3.
- Si otro camino (p. ej. `ConsumoDeAsientos` con un evento `*_reversada`) intentara reversar un asiento que CU-14 ya
  reversó, `originalSinReversar` no lo encuentra y el evento queda en reintento (`AP-CU24-06`). Hoy no existe ese cruce:
  las transacciones con asiento enlazado vienen de `ConsumoDeAportes`, no de eventos. Queda registrado.
- Reversar una transacción `REVERSO`, que también tiene contra-asiento: no está ejercitado.
- La restitución (AP-CU14-03) no escribe espejo ni contra-asiento: billetera y mayor quedan sin cambios y la deuda va
  por el evento `restitucion_requerida`. No hay prueba de restitución sobre una original **con** asiento.

---

# H5 — B-47 precisado por REV-5 (R5-17): tres fuentes, billetera / mayor / obligación de `aportes`

R5-17 observó que tras el reverso de un aporte **divergían tres fuentes**: la billetera devolvía el aporte, el mayor
seguía en 300.00 sin contra-asiento, y las 6 obligaciones de `aportes` quedaban `PAGADO`.

| Fuente | Dueño | Estado tras esta rama | Cómo |
|---|---|---|---|
| Billetera (espejo `REVERSO`) | nucleo-financiero | Coherente | CU-14, misma transacción |
| Mayor (contra-asiento) | nucleo-financiero | Coherente | CU-14 → CU-24 `reversar`, misma transacción (H4) |
| Obligación del aporte | **aportes** | **Sin cambios: pendiente de decisión de negocio** | nucleo publica el hecho por outbox; no lee ni escribe la base de aportes (98.1, 98.3) |

**Qué se implementó (commit `6e96effb`):** `nucleo_financiero.transaccion_reversada` suma, de forma aditiva, `origenTipo`
(`OBLIGACION_APORTE` para un aporte), `origenId` (la obligación), `monto`, `moneda` y `asientoContraId` (este último solo si
hubo contra-asiento). Va en la misma transacción que billetera y mayor, por outbox. El pacto
`contratos/pactos/nucleo-financiero-garantia-transaccion-reversada.json` documenta los campos nuevos; `consumidorExige`
no cambia. Pruebas en `evidencia/H5-tres-fuentes-y-pacto.txt`: productor 2/2, consumidor `garantia` 4/4 (tolera campos
de más), y `tresFuentes` PASS:

```text
TRES_FUENTES billetera_movida=800.00 mayor_debe=800.00 mayor_haber=800.00 billeteras_sin_cero=0 mayor_sin_cero=0
 | evento={"tipo":"ANULACION","monto":"400.00","moneda":"BOB","origenId":"<obligación>","origenTipo":"OBLIGACION_APORTE",
           "asientoContraId":"<contra>","transaccionReversoId":"<espejo>","transaccionOriginalId":"<original>"}
 | obligacion(aportes, sin tocar)=PENDIENTE
```
La obligación de la fixture está en `PENDIENTE` porque en la prueba no corre `aportes`. En el stack real de REV-5
estaba en `PAGADO`. La prueba demuestra que nucleo **no la toca**; no demuestra la convergencia de `aportes`, que hoy no
existe.

## Cierre de H5

| Verificación | Resultado | Evidencia |
|---|---|---|
| Regresión `--rerun-tasks` (código de `6e96effb`) | test 109, webTest 113, integrationTest 523 → **745/745** | `evidencia/H5-regresion-servicio-rerun.txt` |
| `ci_pasos.sh` sobre `5bf84c13`, árbol limpio | **«FALLOS: ninguno»** | `evidencia/H5-ci-pasos.txt` |
| Pacto productor / consumidor `garantia` | 2/2 · 4/4 | `evidencia/H5-tres-fuentes-y-pacto.txt` |

## DECISION_REQUIRED — Pablo (dueño de M3/aportes)

**Pregunta:** cuando un aporte **ya aplicado** (dinero movido y asentado) se reversa por CU-14, ¿qué pasa con su
obligación en `aportes`? La bóveda no lo define. Opciones con sus precedentes:
1. **Igual que `CU21CompensarAporte`:** el pago pasa a `REVERSADO` y la obligación vuelve a pendiente por ese importe
   (`EN_MORA` si ya venció). Es el precedente más cercano, pero hoy cubre solo el aporte que el libro **nunca aplicó**.
2. **Un estado propio** (por ejemplo `REVERTIDO`) que no reabra la cuota: el reverso fue un error nuestro y no debería generar mora.
3. **No reversar aportes por CU-14** y canalizarlos por CU-19 (reembolso de aportes), como sugiere REV-5. En ese caso
   CU-14 debería rechazar `origenTipo = OBLIGACION_APORTE`.

**Qué falta, sea cual sea la decisión (no es de este servicio):** un consumidor idempotente en `aportes` de
`aportaya.nucleo_financiero.transaccion_reversada`, con deduplicación por `event_id` en la misma transacción
(precedente: `CU21CompensarAporte`). Debe ubicar la obligación por `origenId` cuando `origenTipo = OBLIGACION_APORTE` y
validar `monto` y `moneda` contra el pago guardado, no contra el evento. **Limitación:** si una obligación tiene más de un
pago, `origenId` solo nombra la obligación. Si hiciera falta el `pagoId`, aportes tendría que guardar el
`transaccionId` que ya recibe en `nucleo_financiero.aporte_aplicado`; hoy no lo guarda.

## Estado intermedio declarado (regla 98.4)

Desde que el reverso se ejecuta hasta que `aportes` consuma el evento (hoy: **nunca**, porque no hay consumidor), la
obligación sigue `PAGADO` mientras billetera y mayor ya devolvieron el dinero. La UI de aportes muestra una cuota
pagada cuyo dinero fue devuelto. La ventana se cierra cuando exista el consumidor. No hay riesgo de dinero duplicado: el
mayor y la billetera, que son la fuente de verdad del saldo (91.1.5), ya están cuadrados.

---

# H6 — Observaciones de REV-7, tercera vuelta (R7-14..R7-17), commit `068f2338`

| ID | Qué se hizo | Evidencia |
|---|---|---|
| R7-14 | **R-BIL-33** (`docs/Restricciones.md` → `generar_ddl.py`): `uq_transaccion_billetera_asiento`, único parcial sobre `transaccion_billetera.asiento_contable_id`. El 1:1 entre billetera y mayor ya no depende de cuántos escritores haya. `erroresCatalogo`: `uq_transaccion_billetera_asiento=R-BIL-33`. | «rechaza por R-BIL-33» PASS (`H6-S1-M3-M4-dirigidas.txt`) |
| R7-15 | Si el asiento ya tiene contra-asiento por otro camino, **CU-14 lo adopta**: no escribe otro, enlaza el espejo a él y la solicitud termina `EJECUTADA`, en vez de quedar trabada en `SOLICITADA` con la billetera sin reversar. Si dos caminos compiten a la vez, el que pierde choca con R-AUD-15, todo se revierte y la reautorización cae en la adopción. Se descartó un estado `RECHAZADA`: exigía cambiar el esquema de `solicitud_reverso` y dejaba la billetera divergente. | adopción PASS; mutante M3 (sin adopción) muerto por `uq_asiento_contable_reversa_unica` (`H4-mutantes.txt`) |
| R7-16 | Chequeo de duplicados **dentro de `aplicar`**: un bloque `DO` antes de cada índice único nuevo corta con `R-AUD-15: N asiento(s) con más de un contra-asiento…` o `R-BIL-33: N asiento(s) enlazados por más de una transacción…`, más la consulta que los lista. | `H6-S1-M2-chequeo-duplicados.txt`: dev → duplicado sintético → `exit=3` con el mensaje (×2); sin duplicados `exit=0`, crea los 2 índices; 2.ª aplicación `exit=0` |
| R7-17 | Pruebas: **USD** (contra-asiento y evento en USD, cuadre 0/0) · **restitución con asiento** (ni espejo ni contra-asiento; billetera y mayor sin cambios; la deuda va por `restitucion_requerida`) · **reverso de un REVERSO** (contra-asiento del contra-asiento, igual al original; neto = efecto del aporte). | `CU14ContraAsientoTest` 11/11 |

Cifras citadas: 195 → 196 restricciones (`planes/00`, `05`, `06`, `docs/Seguridad.md`).

**Cierre H6:** regresión `--rerun-tasks` (código de `068f2338`): test 109, webTest 113, integrationTest 528 → **750/750**,
0 skip (`evidencia/H6-regresion-servicio-rerun.txt`). `ci_pasos.sh` sobre `d42c70a6` con árbol limpio: **«FALLOS: ninguno»**
(`evidencia/H6-ci-pasos.txt`). 4b `erroresCatalogo`: `uq_transaccion_billetera_asiento=R-BIL-33`.

Decisión registrada: **reversar un REVERSO** está permitido hoy (CU-14 solo exige `APLICADA`; en la base R-AUD-06 solo pide
`asiento_reversa_id <> id`) y produce el efecto contable y de billetera correcto (re-aplica la operación). Si negocio
prefiere prohibirlo, se rechaza en `exigirReversable` con `AP-CU14-01`. Confirmar con: Pablo.

**Error mío, declarado:** el primer intento del mutante M3 no se aplicó (spotless había reformateado la línea y el patrón
no la encontró) y su «BUILD SUCCESSFUL» llegó a anotarse en `H4-mutantes.txt`. Lo borré antes de commitear y repetí con
`grep -c MUTANTE = 1` antes de correr; el resultado válido es el que figura.
