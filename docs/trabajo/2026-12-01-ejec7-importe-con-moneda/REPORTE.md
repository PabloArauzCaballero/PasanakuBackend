# Reporte — EJEC-7 · Importe con moneda en el contrato de nucleo-financiero (UX-P-02)

> **AVANCE: 10 / 11 — 90,9 %.** Sin cerrar: H1.S2.M4 (regenerar catálogo de operaciones) BLOQUEADO por alcance — DECISION_REQUIRED de la orquestadora. Regresión del servicio en verde (738/738).

- Fecha: 2026-12-02 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mvp-ejec7-importe-con-moneda` (base `dev` `da44e755`)
- Peldaño de evidencia alcanzado: backend `TESTED` (dirigidos + regresión completa del servicio contra Postgres real +
  mutante); esquema `TESTED`; clientes `RUNS` (generados, sin compilar el paquete Dart/Angular). Sin E2E de UI ni
  despliegue: el trabajo queda en `TESTED`, no `VERIFIED`.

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
| H2.S1.M1 | Barrido de solo lectura de los otros 14 contratos | `barrido_importes.py servicios/*/…yaml` | PASS · `evidencia/H2-barrido-clasificado.md` |

## A medias

ninguna — H1.S2.M4 está en Pendiente (no se empezó: fuera de alcance).

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S2.M4 · Regenerar el catálogo de operaciones | BLOQUEADO — DECISION_REQUIRED (alcance) | `python3 scripts/generar_catalogo_operaciones.py` cambia 4 líneas de **descripción** en `apps/backoffice/…/operaciones.json` y `servicios/auditoria/…/catalogo-operaciones.json`, fuera del alcance de EJEC-7 (`apps/**` es de EJEC-3/4; auditoria es otro servicio). Se revirtieron en el árbol. Mientras no se regeneren, el paso de CI «Catálogo de operaciones … sin divergencia» queda rojo en esta rama. Decide: orquestadora. `evidencia/H1.S2.M3-catalogo-operaciones.txt` |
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
- Catálogo de operaciones NO regenerado (ver Pendiente).

## Riesgos residuales

- **Cliente nuevo contra servidor viejo:** el Dart generado marca `moneda` como `required: true`; contra un servidor 1.5.0
  la deserialización fallaría por clave ausente. Orden de despliegue: backend primero. (Angular no valida en runtime.)
- **Cierres históricos con `moneda = null`:** seguirán mostrándose como «moneda no registrada» hasta un backfill.
- Ninguna CHECK en base impide un cierre con totales ≠ 0 y moneda NULL; lo impide el constructor de `EntradaCierre`
  (único camino de escritura). Una CHECK fallaría con las filas viejas: queda como contracción futura.

## Decisiones y ambigüedades

- **AMB-1** (`null` para cierres viejos y días sin recaudo, nunca BOB). Confirmar: Pablo Arauz / orquestadora.
- **AMB-2** (agregar propiedad a respuestas con `additionalProperties: false` es compatible para los consumidores
  generados). Confirmar: orquestadora.
- `moneda` del cierre declarada **requerida y nullable** (la clave siempre viaja; el valor puede ser null) para que la UI
  distinga «no registrada» de «no enviada».
- AP-CU51-07 (recaudo en dos monedas) se mantiene: `cierre_diario` guarda UNA moneda por día.
