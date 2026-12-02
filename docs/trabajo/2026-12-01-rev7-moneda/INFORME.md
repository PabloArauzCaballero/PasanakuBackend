# INFORME — REV-7 · Revisión ultra estricta de EJEC-7 (importe con moneda en nucleo-financiero)

> **QUINTA PASADA (2026-12-02, EJEC-7b, `e950b783..16450ae1`): FAIL — 1 Alta introducida por el diff (R7-19) y 3
> Altas que ya existían o son una decisión no registrada (R7-20..22).** Lo ejecutable está en verde: regresión de
> 6 servicios **2079/2079** con `--rerun-tasks`, `ci_pasos` 15/15, esquema ×2 sin deriva, los dos bugs de suma
> **rojo→verde**. Detalle en [§ Quinta pasada](#quinta-pasada--ejec-7b-e950b78316450ae1).

> **CUARTA PASADA (2026-12-02, cabeza `6e035c79`): PASS con observaciones.** R7-14..R7-17 cerrados y reproducidos.
> Abierto: **0 Bloqueante · 0 Alta · 0 Media** · 1 Baja nueva (R7-18: la adopción no verifica que el contra-asiento
> previo sea el inverso exacto). Detalle en [§ Cuarta pasada](#cuarta-pasada--6e035c79).

> **TERCERA VUELTA (2026-12-02, cabeza `8f48d8ce`, bug de dinero B-47): PASS con observaciones.** El reverso de
> CU-14 deja su contra-asiento en la misma transacción. Reproducido: rojo→verde, rollback total ante una falla a
> mitad, concurrencia 5/5, R-AUD-15 en base, evento compatible, 745/745 y CI en verde. Abierto: **0 Bloqueante ·
> 0 Alta · 0 Media** · 1 Baja (R7-14) · 3 Info. Detalle en [§ Tercera vuelta](#tercera-vuelta--8f48d8ce-b-47).

> **SEGUNDA VUELTA (2026-12-02, cabeza `845f4682`): PASS con observaciones.** R7-01..R7-11 cerrados y re-verificados
> en esta sesión. Abierto: **0 Bloqueante · 0 Alta · 0 Media**; 1 observación preexistente fuera de alcance (R7-05b) y
> 2 Info. Detalle en [§ Segunda vuelta](#segunda-vuelta--845f4682). La primera vuelta queda abajo sin editar.

> **PRIMERA VUELTA (cabeza `2119b2aa`) — VEREDICTO GLOBAL: FAIL — la rama NO es integrable tal como está.** El código de producto es correcto
> (738/738 reproducido, 4/4 mutantes muertos, esquema idempotente, JOIN sano), pero **4 pasos de CI quedan en
> rojo** y **3 de ellos no están declarados** en el REPORTE de EJEC-7, que además afirma «verificadores exit 0».
> Hallazgos: **Bloqueante 0 · Alta 4 · Media 2 · Baja 3 · Info 2.**

- Fecha: 2026-12-02 · Revisor: sesión REV-7 · Orquestadora: session_01979NUjuGtxGjtpR6w8PLXu
- Revisado: `claude/mvp-ejec7-importe-con-moneda` @ `2119b2aa` contra `origin/dev` @ `da44e755` (merge-base = `da44e755`, 2 commits).
- Método: todo se re-ejecutó en esta sesión; no se tomó nada del REPORTE como evidencia. Las salidas literales
  están en `evidencia/` (índice al final). Toda línea de base se comparó contra un worktree de `origin/dev`.
- Datos: solo sintéticos (usuario `SINT-REV7`, UUIDs `00000000-…`), en un cluster Postgres descartable local.

## Veredicto por ítem

| # | Ítem | Veredicto | Evidencia |
|---|---|---|---|
| 1 | Diff vs alcance y desvíos | **PASS** (con observación R7-09) | §1 |
| 2 | Regresión y tests dirigidos | **PASS** — 109 + 113 + 516 = 738/738, 0 skip | `evidencia/R2-regresion.txt` |
| 3 | Compatibilidad real del contrato | **PASS condicionado** (orden: backend antes que backoffice) · ver R7-04, R7-10 | §3 |
| 4 | Moneda del cierre con recaudo en 2 monedas | **PASS** — AP-CU51-07 rechaza, no suma | §4 |
| 5 | JOIN de reversos (duplica / pierde) | **PASS** | §5 |
| 6 | Mutante BOB fijo | **PASS** — reproducido (2 rojos) + 3 mutantes propios muertos | `evidencia/R6-mutantes.txt` |
| 7 | Esquema: deriva, reversibilidad, nombres | **FAIL parcial** — aplica e idempotente PASS; falta CHECK de dominio (R7-05); reversibilidad no declarada (R7-09) | `evidencia/R7-esquema.txt`, `R7-verificadores.txt` |
| 8 | Paso CI «catálogo de operaciones» | **FAIL** — confirmado rojo (y hay 3 rojos más) | `evidencia/R8-catalogo-operaciones.txt` |
| 9 | Muestra del barrido (≥5 de 15) | **PASS** — 7/7 confirmados | `evidencia/R9-muestra-barrido.txt` |
| 10 | Palabras del reporte vs evidencia | **FAIL** — «verificadores exit 0» y peldaño `TESTED` sin los gates 6d, 6i y f2 (R7-06) | §10 |

---

## §1 · Diff vs alcance (`git diff --stat origin/dev...2119b2aa`: 41 archivos, +1127/−33)

| Archivos | ¿En alcance del PLAN? | Juicio |
|---|---|---|
| `servicios/nucleo-financiero/**` (contrato, 6 clases main, 7 tests) | IN | OK |
| `docs/entidades/03_aportes_pagos_qr.puml` (+1), `scripts/generar_ddl.py` (+4) | Desvío declarado | Correcto: es la fuente de verdad (97.1). Mismo mecanismo que F1.L1.M12. |
| `sql/10_tablas/…/cierre_diario.sql`, `sql/15_infra/columnas_agregadas.sql`, `sql/15_infra/nulabilidad.sql`, `sql/60_semillas/24-metadata-comentarios.sql`, `scripts/metadata_enriquecida.json` | Desvío declarado (regenerado) | Verificado: `generar_ddl.py` sobre la rama deja diff vacío (`R7-verificadores.txt`). |
| `postman/coleccion/nucleo-financiero.postman_collection.json` | Desvío declarado | Verificado: `generar_postman.py` deja diff vacío. |
| `clientes/dart/nucleo-financiero/lib/aportaya_cliente_nucleofinanciero.dart` | Desvío declarado | Correcto: +3 exports que faltaban en `dev`. |
| `docs/trabajo/2026-12-01-ejec7-importe-con-moneda/**` | IN | — |
| **Faltan** (deberían estar y no están): `catalogo-operaciones.json` + `operaciones.json` (declarado), **`docs/catalogo-de-datos.md` + `catalogo-datos.json`** y **`packages/simulado/ejemplos/nucleo-financiero/{listarCierresDiarios,listarReversos}.json`** y el criterio gherkin de la bóveda para el test nuevo de CU-14 (no declarados) | — | Ver R7-01..R7-04 |

## §2 · Regresión reproducida

```text
$ ./gradlew :servicios:nucleo-financiero:test :servicios:nucleo-financiero:webTest :servicios:nucleo-financiero:integrationTest --continue
BUILD SUCCESSFUL in 3m 8s
exit=0
test tests= 109 failures= 0 errors= 0 skipped= 0
webTest tests= 113 failures= 0 errors= 0 skipped= 0
integrationTest tests= 516 failures= 0 errors= 0 skipped= 0
```
Dirigidos presentes y en verde dentro de esa corrida (nombres extraídos de los XML): reverso en USD (CU-14), cierre
USD desde contabilidad, listado USD + sin recaudo, día sin pagos sin suponer moneda, AP-CU51-07 dos monedas, entrada
inválida sin moneda, web `moneda` USD/BOB y `null` explícito con clave presente.
Nota de entorno: la primera corrida falló en `generateJooq` (sin base en `127.0.0.1:5433`, clase `ENVIRONMENT`); se
levantó un Postgres 16 local con el esquema de la rama y se re-corrió.

## §3 · Compatibilidad real

- **OpenAPI 3.1 bien expresado.** `CierreDiarioEnLista.moneda`: en `required` + `type: [string, 'null']` +
  `enum: [BOB, USD, null]` → es JSON Schema 2020-12 correcto (el `null` tiene que estar en el `enum`, y está).
  `ReversoEnLista.moneda`: requerido no nulo, `enum: [BOB, USD]`.
- **Generadores (regenerados en esta sesión, `generarClientes` exit 0):**
  - Angular: `moneda: CierreDiarioEnListaMonedaEnum | null;` y `moneda: ReversoEnListaMonedaEnum;` → correcto.
  - Dart (`dart-dio` + json_serializable): `@JsonKey(name: r'moneda', required: true, includeIfNull: true)` sobre
    `final CierreDiarioEnListaMonedaEnum? moneda;` → requerido-nullable correcto. `disallowUnrecognizedKeys: false`.
  - Java servidor: `getMoneda()` lleva `@NotNull` pese a ser nullable (el generador `spring` no traduce el
    `type: [.., 'null']`). Inocuo hoy porque las respuestas no se validan; ver R7-10.
- **Consumidores existentes (servidor nuevo, cliente viejo):** compatible. Angular no valida en runtime; Dart ignora
  claves desconocidas. **Apps viejas de `apps/movil`: sin impacto** — ningún archivo Dart de `apps/movil/lib` ni de
  `packages/` usa `CierreDiarioEnLista`/`ReversoEnLista` (grep = 0). El único consumidor es `apps/backoffice`
  (`rutas/operacion/cierres` y `rutas/operacion/reversos`).
- **Cliente nuevo contra servidor viejo:** Dart lanzaría `MissingRequiredKeysException`; Angular recibiría
  `undefined` tipado como `… | null`. Orden obligatorio: **nucleo-financiero 1.6.0 se despliega antes** que
  cualquier front que use el cliente nuevo. Declarado por EJEC-7 en Riesgos; correcto.
- **Lo que sí rompe:** los consumidores *de prueba* del contrato — los ejemplos comprometidos del simulado ya no
  validan (R7-04).

## §4 · Moneda del cierre con recaudo en dos monedas

`CierreDiarioDesdeContabilidad.java:44-48`: si `resumen.porMoneda().size() > 1` lanza AP-CU51-07 **antes** de tocar
la base; nunca se suman monedas distintas (91.1.2 cumplida). Test `rechaza con AP-CU51-07 un dia con recaudo en dos
monedas: el cierre no las suma` en verde en la regresión. El único otro constructor de `EntradaCierre` en main es
`CU51EjecutarCierreDiario.java:178`; la guarda del record (`:214-222`) impide importes ≠ 0 sin moneda (mutante M4
lo confirma). Observación: el mensaje de error sigue diciendo «el cierre diario no modela moneda» (R7-08).
Fuera del cambio: un día con recaudo en dos monedas no se puede cerrar nunca (comportamiento previo, no introducido).

## §5 · JOIN de reversos (`TesoreriaRepositorio.java:168`)

- **¿Duplica?** No: une por `t.id`, que es `pk_transaccion_billetera` (`sql/10_tablas/10_*/transaccion_billetera.sql:27`).
- **¿Pierde reversos?** No: `reverso_transaccion.transaccion_original_id UUID NOT NULL` + `fk_reverso_transaccion_transaccion_original_id … ON DELETE RESTRICT`
  (`sql/20_claves/10_billetera_custodia.sql:257-260`). Además `transaccion_billetera` no tiene RLS (comprobado en
  base real: `relrowsecurity = f`, 0 políticas), así que el contexto de sesión no puede filtrar filas del JOIN.
- Paginación: el cursor y el `ORDER BY` se calificaron con `r.` → orden determinista intacto.

## §6 · Mutantes (`evidencia/R6-mutantes.txt`)

| Mutante | Resultado |
|---|---|
| M1 (declarado) · `"BOB"` literal en reversos y en el cierre | **muerto** · 2 FAIL: CU-14 USD y CU-51 USD (idéntico a lo declarado) |
| M2 (propio) · `CierreDiarioRepositorio` no persiste `moneda` | **muerto** · 4 FAIL |
| M3 (propio) · el controller publica siempre `null` en cierres | **muerto** · 1 FAIL webTest |
| M4 (propio) · sin la guarda importe≠0 ⇒ moneda en `EntradaCierre` | **muerto** · 1 FAIL |

Tras cada mutante: `git checkout -- servicios` y 0 archivos sucios.

## §7 · Esquema (`evidencia/R7-esquema.txt`)

Camino de actualización real: esquema de `dev` → fila sintética previa en `cierre_diario` (con FK y triggers
activos) → `aplicar.sql` de la rama (exit 0) → **la fila previa queda con `moneda` NULL** → 2ª aplicación (exit 0,
sigue 1 fila). `generar_ddl.py` sobre la rama deja `sql/` sin diff (deriva modelo→DDL = 0). Columna `CHAR(3) NULL`.
Fallas: **sin CHECK de dominio** (la base acepta `'XYZ'`, `'bob'` y un cierre nuevo de 9.00 con `moneda` NULL —
reproducido) → R7-05; reversibilidad no declarada → R7-09. No se crean índices ni constraints nuevos (nada que nombrar).

## §8 · CI (`evidencia/R8-*.txt`, `R6d-*.txt`, `R11-*.txt`), comparado con `origin/dev`

| Paso de CI (`.github/workflows/ci.yml`) | `dev` | Rama EJEC-7 | ¿Declarado? |
|---|---|---|---|
| «Catálogo de operaciones generado desde OpenAPI sin divergencia» (l. 287) | exit 0 | **exit 1** (2 archivos, 4 líneas) | Sí |
| 6d · `verificar_criterios.py` (l. 163) | exit 0 | **exit 1** | **No** |
| 6i · catálogo de datos al día (l. 167) | diff vacío | **diff exit 1** (2 archivos, +12/−1) | **No** |
| f2 · `test:front` → `simulado/pruebas/ejemplos-contra-esquema.spec.ts` | 8/8 PASS (arnés) | **4 FAIL** (arnés) | **No** |
| 5 · `generar_ddl.py` sin diff · postman sin diff · `verificar_boveda/seguridad/carriles/pruebas_web`, `validar_flujos` | — | exit 0 | — |

## §9 · Barrido (muestra 7 de 15)

`aportes.yaml:799` `comisionFija` · `cumplimiento.yaml:1521-1524` `montoReclamado` (declarado A-7 en el propio
contrato; la línea citada 1522 es la del `type`) · `garantia.yaml:769` · `grupos.yaml:1379` · `organizador.yaml:697` ·
`tarifas.yaml:780` y `:781` — los 7 son importes `string` decimal sin `moneda` en ±12 líneas. Confirmado. El barrido
re-corrido sobre nucleo-financiero da 1 resto (`ConciliacionEnLista.ratioCobertura`): es un ratio, no un importe;
falso positivo correctamente excluido.

## §10 · Palabras del reporte vs evidencia

| Afirmación de EJEC-7 | Evidencia real | Juicio |
|---|---|---|
| «Regresión 738/738» | Reproducido | Correcta |
| «mutante BOB → 2 rojos» | Reproducido | Correcta |
| «esquema aplicado 2 veces» | Correcta, pero su evidencia muestra la 1ª corrida con `exit=3` y la verificación de «fila previa con NULL» **fallida**; borraron la fila y no la re-probaron | Sobre-afirmación menor (R7-07); reproducido aquí PASS |
| «Verificadores del repo … PASS (exit 0)» | Corrieron 6 scripts; **omitieron 6d, 6i y la prueba de contrato del simulado**, los tres rojos | **Sobre-afirmación** (R7-06) |
| Peldaño backend `TESTED` | Válido para el servicio; la rama como entregable está por debajo de `RUNS` en CI | Debe decir que la rama no pasa CI |
| «el único rojo de CI es el catálogo de operaciones» (implícito en Pendiente) | Hay 4 | Falso por omisión |

---

## Hallazgos

### R7-01 · Alta · CI «Catálogo de operaciones» en rojo (declarado)
- Dónde: `servicios/auditoria/src/main/resources/catalogo/catalogo-operaciones.json`, `apps/backoffice/src/app/rutas/sistemas/operaciones/dominio/operaciones.json` (descripciones de `listarCierresDiarios` y `listarReversos`).
- Reproducción: `python3 scripts/generar_catalogo_operaciones.py >/dev/null && git diff --exit-code --stat -- <3 catálogos>` → exit 1 en la rama, exit 0 en `dev`.
- Corrección: decisión de la orquestadora (ya escalada como DECISION_REQUIRED). Recomendación: regenerar y commitear los 2 archivos en la misma rama — son derivados, no código de otro carril.

### R7-02 · Alta · CI 6d `verificar_criterios.py` en rojo (NO declarado)
- Dónde: `servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/CU14ReversosTest.java:88` — prueba nueva sin su bloque `gherkin` en la bóveda.
- Reproducción: `python3 scripts/verificar_criterios.py` → `1 FALLAS: CU-14 · nucleo-financiero: prueba sin criterio en la boveda — «Dado un reverso de una transaccion en USD …»` exit 1; en `dev` exit 0.
- Corrección: agregar el criterio (mismo texto) al CU-14 de la bóveda, como ya se hizo para los criterios nuevos de CU-51.

### R7-03 · Alta · CI 6i catálogo de datos desfasado (NO declarado)
- Dónde: `docs/catalogo-de-datos.md` y `servicios/auditoria/src/main/resources/catalogo/catalogo-datos.json` no traen `cierre_diario.moneda`.
- Reproducción: `python3 -I scripts/catalogo_de_datos.py --escribir && git diff --exit-code -- <2 archivos>` → `2 files changed, 12 insertions(+), 1 deletion(-)` exit 1; en `dev` diff vacío.
- Corrección: correr el generador y commitear ambos archivos (derivado de `sql/`, mismo trabajo de esquema).

### R7-04 · Alta · Ejemplos del simulado fuera de contrato → prueba de contrato del front en rojo (NO declarado)
- Dónde: `packages/simulado/ejemplos/nucleo-financiero/listarCierresDiarios.json` y `listarReversos.json` (escenarios `ok` y `adverso` sin `moneda`). El generador los **conserva** (`generar-ejemplos.mjs:4-7`), así que el build de CI no los arregla.
- Reproducción: arnés que replica `ejemplos-contra-esquema.spec.ts` (ajv 2020, mismas opciones): rama → `fallos=4` (`data/items/0 must have required property 'moneda'` ×4); `dev` → `fallos=0`.
- Impacto: `yarn test:front` rojo, y el mock que consumen Angular/Flutter sirve respuestas que violan el contrato 1.6.0 (las specs del backoffice `pantalla-de-cierres.spec.ts:11` y `listado-de-reversos.spec.ts:10` leen esos ejemplos).
- Corrección: agregar `moneda` a esos 4 escenarios (`"BOB"`/`"USD"` y al menos uno `null` para cierres, que es el caso «moneda no registrada»).
- No cubierto: no se ejecutó el `vitest` real (sin `node_modules`); se ejecutó un arnés equivalente.

### R7-05 · Media · `cierre_diario.moneda` sin CHECK de dominio, y lecturas con `Moneda.valueOf` que convierten un valor inválido en 500
- Dónde: falta en `sql/40_reglas/restricciones.sql` junto a R-BIL-29 (`:780-798`), donde el **mismo patrón F1.L1.M12 que EJEC-7 dice seguir** declara `ck_<tabla>_moneda CHECK (moneda IS NULL OR moneda IN ('BOB','USD'))` para las 5 columnas hermanas. Lectura: `ConsultarTesoreria.java:61` (cierres) y `:92` (reversos).
- Reproducción: en base real con el esquema de la rama, `INSERT … moneda='XYZ'`, `'bob'` y un cierre nuevo de 9.00 con `moneda` NULL → `INSERT 0 3` (`R7-esquema.txt`). Con una sola fila así, `Moneda.valueOf("XYZ")` lanza `IllegalArgumentException` y **el listado entero** de cierres cae (no ejercitado end-to-end: deducido del código + base que lo acepta).
- La justificación del REPORTE («Una CHECK fallaría con las filas viejas») es falsa para el CHECK de dominio: `moneda IS NULL OR …` admite las filas viejas, como prueba el precedente.
- Regla: 91.2 (la invariante vive en la base) y 97.5 / coherencia con el patrón existente (00 §1.4).
- Corrección: `ck_cierre_diario_moneda CHECK (moneda IS NULL OR moneda IN ('BOB','USD'))` en el bloque R-BIL-29; opcional, `ck_cierre_diario_importe_con_moneda CHECK (moneda IS NOT NULL OR (total_recaudado=0 AND total_conciliado=0 AND total_excepciones=0)) NOT VALID` para filas nuevas. (`transaccion_billetera.moneda` tampoco tiene CHECK de dominio: preexistente, pero ahora alimenta otro `valueOf`.)

### R7-06 · Media · Sobre-afirmación de evidencia en el REPORTE de EJEC-7 (regla 30 / 40 §5)
- Dónde: `docs/trabajo/2026-12-01-ejec7-importe-con-moneda/REPORTE.md` fila H1.S2.M3 («Verificadores del repo … PASS (exit 0)») y Pendiente (solo menciona el catálogo de operaciones).
- Reproducción: §8 de este informe.
- Corrección: declarar los 4 pasos de CI en rojo y bajar el estado a `A MEDIAS` hasta corregirlos.

### R7-07 · Baja · La evidencia original de esquema no demuestra lo que el reporte afirma
- Dónde: `…/ejec7…/evidencia/H1.S1.M2-esquema-aplicado.txt`: 1ª aplicación `exit=3`, `ERROR: column "moneda" does not exist`; luego borran la fila sintética y nunca re-prueban que una fila previa queda con NULL.
- Reproducción: aquí se re-hizo con FK activas y PASS (`R7-esquema.txt`). Corrección: reemplazar la evidencia.

### R7-08 · Baja · Mensaje de AP-CU51-07 obsoleto
- Dónde: `CierreDiarioDesdeContabilidad.java:47` «… y el cierre diario no modela moneda.» — ahora sí la modela (guarda UNA).
- Corrección: «…el cierre diario guarda una sola moneda por día.» (el javadoc y el YAML ya se actualizaron; el mensaje no).

### R7-09 · Baja · Reversibilidad del cambio de esquema no declarada (97.3.1)
- Dónde: `scripts/generar_ddl.py:84` / `sql/15_infra/columnas_agregadas.sql` (`ADD COLUMN IF NOT EXISTS`). Sin plan de vuelta escrito.
- Corrección: declarar en el reporte la vuelta (`ALTER TABLE nucleo_financiero.cierre_diario DROP COLUMN moneda` + revertir la entrada; aditivo, sin pérdida previa) y su orden (antes revertir el código que la escribe).

### R7-10 · Info · Modelo Java generado con `@NotNull` sobre un campo nullable; enum Dart cerrado
- `…/build/generated/openapi/…/CierreDiarioEnLista.java` `getMoneda()` lleva `@NotNull`: si algún día se valida la respuesta, el `null` legítimo fallaría. En Dart, `$enumDecode` lanzará ante una moneda nueva (p. ej. si `Moneda` suma un valor): agregar un valor al `enum` será un cambio incompatible para clientes Dart. Solo registrar.

### R7-11 · Info · Evidencia contradictoria en H1.S2.M1
- `…/evidencia/H1.S2.M1-clientes.txt` muestra ` M …/aportaya_cliente_nucleofinanciero.dart` y debajo «(vacio = el barril no cambia…)». Ajustar el texto.

## Cuenta por severidad

| Bloqueante | Alta | Media | Baja | Info |
|---|---|---|---|---|
| 0 | 4 (R7-01..04) | 2 (R7-05, R7-06) | 3 (R7-07..09) | 2 (R7-10, R7-11) |

Para integrar: corregir R7-01..R7-04 (todos son derivados o datos de prueba, ninguno toca lógica) y, recomendado
antes del merge, R7-05.

## Índice de evidencia (`evidencia/`)

- `R2-regresion.txt` — regresión completa reproducida (+ `raw-regresion.log`).
- `R6-mutantes.txt` — M1..M4.
- `R7-esquema.txt` — actualización dev→rama con fila previa, idempotencia, ausencia de CHECK.
- `R7-verificadores.txt` — `generar_ddl` y postman sin diff; verificadores (incluye `verificar_criterios` exit 1).
- `R6d-verificar-criterios.txt` — 6d rama vs `dev`.
- `R8-catalogo-operaciones.txt` — paso CI de operaciones.
- `R8b-catalogo-datos.txt` — paso CI 6i.
- `R11-ejemplos-simulado.txt` — ejemplos del simulado contra el esquema, rama vs `dev`.
- `R9-muestra-barrido.txt` — 7 líneas del barrido.

## No cubierto

- `vitest` real del simulado y del backoffice (sin `node_modules`): se usó un arnés equivalente con ajv.
- Compilación del cliente Dart (`dart`/`build_runner` no instalados): solo inspección del código generado.
- Integración real con `aportes` (los tests usan el doble `AportesDoble`, igual que EJEC-7).
- El 500 por `Moneda.valueOf` con un valor inválido no se ejercitó por HTTP (R7-05).
- Despliegue en TEST y comportamiento de la UI del backoffice.

---

## Segunda vuelta · `845f4682`

- Revisado: `git diff 2119b2aa 845f4682` (3 commits: `5cd486c4`, `65aae0d7`, `845f4682`; 26 archivos, +417/−22).
  Fuera de docs de trabajo, el cambio toca solo: `docs/Restricciones.md` (+CHECK en R-BIL-29) → `sql/40_reglas/restricciones.sql`
  (regenerado), `docs/CasosDeUso/CU-14 …md` (+1 criterio), `docs/catalogo-de-datos.md` + `catalogo-datos.json` +
  `catalogo-operaciones.json` + `apps/backoffice/…/operaciones.json` (regenerados), 2 ejemplos del simulado (+`moneda`),
  `CierreDiarioDesdeContabilidad.java` (mensaje) y `CU51RechazosTest.java` (+1 test). Ningún cambio de lógica nuevo.
- Todo re-ejecutado en esta sesión con la cabeza `845f4682` en un checkout de `HEAD` separado (detached).
  Salidas literales en `evidencia/segunda-vuelta/`.

### Estado de cada hallazgo

| ID | Antes | Ahora | Reproducción (esta sesión) |
|---|---|---|---|
| R7-01 catálogo de operaciones | FAIL | **CERRADO** | `generar_catalogo_operaciones.py` + diff de los 3 catálogos → exit 0 (`S2-ci-python.txt`) |
| R7-02 criterio CU-14 USD | FAIL | **CERRADO** | `verificar_criterios.py` → exit 0 «Sin divergencias» |
| R7-03 catálogo de datos (6i) | FAIL | **CERRADO** | narrativas exit 0 · `test_catalogo_de_datos` exit 0 · `catalogo_de_datos.py --escribir` + diff → exit 0 |
| R7-04 ejemplos del simulado | FAIL | **CERRADO** | vitest real `@aportaya/simulado test:front` **427/427** (`S2-simulado-vitest.txt`); arnés ajv 8/8 PASS; backoffice typecheck exit 0 y `test:front` **200 archivos, 1434/1434** (`S2-backoffice.txt`) |
| R7-05 CHECK de dominio | FAIL | **CERRADO** | Base real: `ck_cierre_diario_moneda` presente y `convalidated = t`; `XYZ`, `bob`, `EUR` → rechazados; `BOB`, `USD`, `NULL` → aceptados (`S2-esquema.txt`). Test nuevo `CU51RechazosTest.rechazaMonedaFueraDeDominio` en verde, y **muere** si se quita la CHECK (mutante M5, `S2-mutante-check.txt`) |
| R7-05b `transaccion_billetera.moneda` sin CHECK | — | **OBSERVACIÓN (preexistente, fuera de alcance)** | Registrada por EJEC-7 en Riesgos para el dueño de M10. `Moneda.valueOf` en reversos (`ConsultarTesoreria.java:92`) daría 500 con un valor fuera de dominio. Sugerido: `ck_transaccion_billetera_moneda` y `ck_cuenta_billetera_moneda` en un trabajo propio |
| R7-06 reporte vs evidencia | FAIL | **CERRADO** | El REPORTE nuevo lista los pasos de CI uno por uno, cada uno con su salida; los que yo reproduje coinciden |
| R7-07 evidencia de esquema | Baja | **CERRADO** | Re-probado aquí: dev → fila previa (FK activas) → rama ×2, exit 0 / exit 0; la fila previa queda con `moneda` NULL |
| R7-08 mensaje AP-CU51-07 | Baja | **CERRADO** | Diff: «…guarda una sola moneda por dia»; regresión en verde |
| R7-09 reversibilidad | Baja | **CERRADO** | REPORTE §Riesgos: orden de vuelta (código → `DROP CONSTRAINT` → `DROP COLUMN` por el generador) |
| R7-10 `@NotNull` Java / enum Dart cerrado | Info | **Registrado** (sin cambio, correcto para Info) | — |
| R7-11 texto contradictorio H1.S2.M1 | Info | **CERRADO** | `H1.S2.M1-clientes.txt` corregido |

### Pasos de CI reproducidos (mismos comandos que `.github/workflows/ci.yml`)

| Paso | Resultado |
|---|---|
| 5 · `generar_ddl.py` + `git diff --exit-code -- sql/` | exit 0 |
| `boveda-y-esquema.yml` · `generar_ddl.py` + `generar_semillas.py` + diff `sql/` | exit 0 |
| 6 / 6b / 6c / 6g / 6d / 6f / 6j (`verificar_boveda`, `_seguridad`, `_carriles`, `_maqueta`, `_criterios`, `_pruebas_web`, `validar_flujos`) | exit 0 ×7 |
| 6i · catálogo de datos | exit 0 |
| Postman sin divergencia | exit 0 |
| Catálogo de operaciones sin divergencia | exit 0 |
| 12 · `generateOpenApiClients --no-parallel --no-build-cache` + 3 comprobaciones | exit 0 |
| f0c · `yarn install --immutable` (con `COREPACK_NPM_REGISTRY`: `repo.yarnpkg.com` da 403 en la red de la sesión) | exit 0 |
| f0d · `tokens build` + `simulado build` | exit 0 |
| f1 · typecheck `@aportaya/backoffice` | exit 0 |
| f2 · `test:front` `@aportaya/simulado` 427/427 · `@aportaya/backoffice` 1434/1434 | exit 0 |
| Regresión del servicio: test 109 · webTest 113 · integrationTest **517** (+1 por R7-05) = **739/739**, 0 skip | exit 0 (`S2-regresion.txt`) |
| Árbol tras todos los generadores | limpio (solo se excluyen artefactos sin seguimiento en git; ver abajo) |

### Pregunta de la orquestadora: ¿BOB/USD tiene procedencia o es un catálogo inventado? (regla 97.4)

**Tiene procedencia; no es un catálogo inventado ni paralelo.** Los códigos son ISO-4217 (estándar público). El dominio
cerrado `{BOB, USD}` ya existía y no lo introduce EJEC-7: enum `Moneda` en
`plataforma/comun-dominio/src/main/java/bo/aportaya/plataforma/dominio/Moneda.java` (decisión registrada en
`docs/Arquitectura/ADR-019 Dinero con BigDecimal.md:50`), los `enum: [BOB, USD]` de los contratos y las 5 CHECK
hermanas de R-BIL-29 (`ck_reembolso_moneda`, `ck_disputa_pago_moneda`, `ck_conciliacion_moneda`,
`ck_excepcion_conciliacion_moneda`, `ck_extracto_bancario_moneda`), además de `ck_desbloqueo_etapa_moneda`. EJEC-7
reutiliza la lista existente en lugar de crear una nueva (97.4.6). Observación preexistente, no atribuible a EJEC-7:
la lista está repetida como literal en cada CHECK en lugar de una tabla de catálogo codificada (97.4.7). Si se quiere
corregir, es un trabajo transversal del modelo.

### Observaciones de esta vuelta (Info, no bloquean)

- **R7-12 · Info:** sigue sin haber invariante en base que impida un cierre **nuevo** con importes ≠ 0 y `moneda` NULL. Hoy lo impide el
  constructor de `EntradaCierre`, que es el único camino de escritura. EJEC-7 lo declara, y su razón para no usar `NOT VALID` es
  correcta: PostgreSQL valida la fila nueva en cada `UPDATE`, y `cierre_diario` admite `UPDATE` de `cuadrado`/`reabierto_en`.
  Alternativa a evaluar antes del backfill: una CHECK con fecha de corte,
  `moneda IS NOT NULL OR (total_recaudado = 0 AND total_conciliado = 0 AND total_excepciones = 0) OR cerrado_en < '<fecha de despliegue 1.6.0>'`.
- **R7-13 · Info (ajeno a EJEC-7):** `generateOpenApiClients` reescribe los barriles Dart de `aportes`, `cumplimiento`,
  `garantia`, `identidad`, `notificaciones` y `tarifas` (barriles commiteados desactualizados en `dev`; el de
  nucleo-financiero queda limpio). `simulado build` crea `ejemplos/aportes/emitirAvisoDePagoSimulado.json`, que no está en
  git (también ajeno). Ningún paso de CI compara esos archivos. Los revertí en el árbol.

### No cubierto (segunda vuelta)

- La parte Flutter de f2 y `diseno-flutter`/`movil` build: no hay `flutter`/`dart` en el contenedor. Riesgo bajo: no hay
  consumidor Dart de `CierreDiarioEnLista`/`ReversoEnLista` (grep = 0).
- E2E del backoffice y despliegue en TEST.
- La integración real con `aportes` sigue contra el doble `AportesDoble`.

---

## Tercera vuelta · `8f48d8ce` (B-47)

- Revisado: `git diff 845f4682 8f48d8ce` (7 commits). Código: `CU14ReversarTransaccion.java` (llama a
  `CU24RegistrarAsiento.reversar` antes del espejo y en la misma transacción; el espejo nace con
  `Vinculos(…, contraAsiento)`; payload del evento ampliado), `ReversoRepositorio.java` (lee `asiento_contable_id`),
  `sql/40_reglas/restricciones.sql` ← `docs/Restricciones.md` (R-AUD-15 `uq_asiento_contable_reversa_unica`, índice
  único parcial con nombre), pacto `nucleo-financiero-garantia-transaccion-reversada.json`, tests.
  `CU24RegistrarAsiento.reversar` no cambió (es el de `dev`).
- Todo re-ejecutado en esta sesión sobre `8f48d8ce` en un checkout detached; salidas en `evidencia/tercera-vuelta/`.

### Veredicto por pregunta de la orquestadora

| # | Pregunta | Veredicto | Evidencia |
|---|---|---|---|
| 1 | Rojo→verde con rol real (`SET LOCAL ROLE svc_nucleo_financiero`) | **PASS** — con el código previo al fix (mutante `contraAsiento = Optional.empty()`): **6 FAIL / 12**; con `8f48d8ce`: **12/12** | `S3-rojo-verde.txt` |
| 2 | Concurrencia de dos reversas de la misma transacción | **PASS** — `autorizar` serializa con `SELECT … FOR UPDATE` sobre la solicitud (`SolicitudReversoRepositorio.java:69`); la otra solicitud de la misma transacción la impide `uq_solicitud_reverso_viva`. Test de dos hilos: `OK` + `AP-CU14-05`, 1 contra-asiento, **5/5 corridas** independientes en verde | `S3-concurrencia-x5.txt` |
| 3 | ¿El contra-asiento cuadra línea por línea y en la misma moneda? | **PASS** — `CU24.reversar` intercambia debe↔haber cuenta por cuenta, copia la `moneda` de cada línea; el test compara `codigo|debe|haber|moneda` del inverso contra el original (`containsExactlyElementsOf`) y la consulta `CUADRE` da billeteras y cuentas del mayor en cero. Solo ejercitado en BOB (ver R7-17) | regresión |
| 4 | ¿Si CU-24 falla a mitad? | **PASS** — prueba temporal propia: un CU-24 que escribe el contra-asiento completo y después lanza. Resultado: `contra-asientos=0 · asientos nuevos=0 · movimientos contables nuevos=0 · transacciones REVERSO=0 · reverso_transaccion=0 · eventos nuevos=0 · solicitud=SOLICITADA`; después la **misma** solicitud se ejecuta bien (1 contra-asiento, espejo enlazado) | `S3-prueba-temporal.txt`, fuente en `CU14Rev7FallaAMitadTest.java.txt` (no commiteada en código) |
| 5 | ¿El evento es compatible con los consumidores? | **PASS** — único consumidor: `garantia` (`ConsumidorDeReversosKafka.java:50-63`) lee el árbol JSON y exige solo `transaccionOriginalId` y `transaccionReversoId`, sin rechazar claves desconocidas. Los campos nuevos son aditivos; `asientoContraId` es opcional y está declarado en `camposOpcionales`. Productor: `CUPactosDelRecargoTest.cumpleElPactoDeReverso` exige todos los `campos` del pacto (en verde). Consumidor: `ConsumidorDeReversosKafkaTest` **9/9** | `S3-regresion.txt` |
| 6 | ¿R-AUD-15 se aplica sobre datos existentes con duplicados? | **PASS con condición (declarada)** — base con el esquema de `845f4682` + 1 original y 2 inversos cuadrados del mismo original → `aplicar.sql` de `8f48d8ce` **falla** (`exit=3`, `could not create unique index … Key (asiento_reversa_id)=(…) is duplicated`) y, como corre en `BEGIN…COMMIT`, **no deja nada aplicado** (índice ausente). Sin duplicados aplica limpio. El REPORTE de EJEC-7 declara la consulta de detección previa (`GROUP BY asiento_reversa_id HAVING count(*) > 1`) | `S3-raud15-datos-existentes.txt` |
| 7 | Evidencia 91.6 | **PASS** — los 5 puntos están en el REPORTE (asientos pegados con debe/haber, idempotencia, cuadre con la consulta, reversa, redondeo no aplica) y los respaldan tests que reproduje en verde | REPORTE EJEC-7 §91.6 |
| 8 | Dos TEST_BUG «sin quitar aserciones» | **PASS** — `CUConsumoDeAportesTest`: la aserción anterior (`count(*) WHERE id = contra AND asiento_reversa_id = original` = 1) pasa a `count(*) WHERE asiento_reversa_id = original` = 1, que es **más estricta** (exactamente uno en total), y se agrega «el espejo apunta al contra-asiento». Los demás asserts (2 líneas del original, saldos del mayor ±500, billeteras 1000/0) siguen iguales. El otro TEST_BUG es del test nuevo (contexto `BACKOFFICE` en vez de `PARTICIPANTE`, el real del permiso) | `git diff 845f4682 8f48d8ce -- …/CUConsumoDeAportesTest.java` |
| 9 | Estado intermedio de `aportes` (98.4) | **PASS (declarado)** — REPORTE EJEC-7 «Estado intermedio declarado (regla 98.4)»: la obligación sigue `PAGADO` hasta que exista un consumidor (hoy ninguno). Billetera y mayor, que son la fuente del saldo, ya cuadran. La decisión de negocio queda pendiente (no se juzga como defecto) | REPORTE EJEC-7 H5 |
| 10 | Regresión y CI | **PASS** — nucleo-financiero test 109 · webTest 113 · integrationTest **523** = **745/745**, 0 skip; CI de Python (5, semillas, 6/6b/6c/6g/6d/6f/6j, 6i, postman, catálogo de operaciones, inventario, límites de contrato) exit 0 con el árbol limpio | `S3-regresion.txt`, `S3-ci-python.txt` |

### Hallazgos de la tercera vuelta

**R7-14 · Baja · La relación transacción↔asiento es 1:1 solo por construcción.** `transaccion_billetera.asiento_contable_id`
no tiene UNIQUE (`sql/10_tablas/10_billetera_custodia/transaccion_billetera.sql:14`). Hoy la cumplen los dos únicos escritores
(`ConsumoDeAportes.java:223` y CU-14). Si un camino futuro enlazara dos transacciones al mismo asiento, el reverso de una
revertiría el asiento entero en el mayor (sobre-reversa), y el de la otra chocaría con R-AUD-15. Corrección sugerida:
`CREATE UNIQUE INDEX uq_transaccion_billetera_asiento ON transaccion_billetera (asiento_contable_id) WHERE asiento_contable_id IS NOT NULL`
(verificando antes que no haya duplicados), o la precondición en CU-14.

**R7-15 · Info · Contra-asiento previo por otro camino.** Prueba temporal: si el asiento ya fue reversado por CU-24 directo, CU-14
falla con `IntegrityConstraintViolationException` por R-AUD-15, sin duplicar y con rollback completo (`REVERSO=0`). La capa
web lo traduce a `409 R-AUD-15` (`ManejadorGlobalDeErrores.java:146-155`). Pero la solicitud queda `SOLICITADA` sin poder
ejecutarse nunca, y la billetera sin reversar mientras el mayor sí lo está. EJEC-7 lo registra como hipotético (hoy no hay
ese cruce). Si aparece, CU-14 debería detectar el contra-asiento existente y enlazar el espejo a él.

**R7-16 · Info · R-AUD-15 en un despliegue con datos.** Si hay duplicados, aborta `aplicar.sql` entero (de forma atómica, sin
daño), pero no hay chequeo automático previo. La consulta está solo en el REPORTE. Conviene que el runbook de despliegue la corra antes.

**R7-17 · Info · Huecos de prueba declarados por EJEC-7:** reversa en USD (todo en BOB), restitución (AP-CU14-03) sobre una
original con asiento y reverso de un `REVERSO`. Ninguno está ejercitado; la lógica no depende de la moneda (copia la de cada línea).

### No cubierto (tercera vuelta)

- Despliegue en TEST y datos reales: no se verificó si hay reversos ejecutados sin contra-asiento (los que dejó EJEC-5) ni
  duplicados previos a R-AUD-15. Eso queda en el plan retroactivo de EJEC-7, que decide Pablo.
- El consumidor de `aportes` no existe; el estado intermedio está declarado.
- El flujo HTTP de punta a punta de CU-14 (se ejercitó por caso de uso con el rol real de la base).

---

## Cuarta pasada · `6e035c79`

- Revisado: `git diff 8f48d8ce 6e035c79` (código en `068f2338`): `CU14ReversarTransaccion.java` (adopta
  `reversos.contraAsientoDe(asiento)` si existe; si no, `CU24.reversar`), `ReversoRepositorio.contraAsientoDe`,
  `restricciones.sql` ← `docs/Restricciones.md` (bloques `DO` de chequeo previo para R-AUD-15 y R-BIL-33;
  `uq_transaccion_billetera_asiento` único parcial con nombre) y 5 tests nuevos en `CU14ContraAsientoTest` (11 en total).
- Reproducido sobre `6e035c79` en un checkout detached; salidas en `evidencia/cuarta-pasada/`.

| Hallazgo | Estado | Reproducción |
|---|---|---|
| R7-14 1:1 transacción↔asiento | **CERRADO** | `uq_transaccion_billetera_asiento` creado; su bloque `DO` corta con duplicados reales (`S4-do-duplicados.txt` caso 2: `R-BIL-33: 1 asiento(s) enlazados por más de una transacción…`, exit 3, 0 índices creados) |
| R7-15 adopción del contra-asiento previo | **CERRADO, con R7-18** | Prueba temporal adversarial (`CU14Rev7AdopcionTest.java.txt`, no commiteada). **A:** adopta el previo, 1 contra-asiento, **1** `REVERSO`; un segundo intento con otra solicitud → `AP-CU14-01`: no hay espejo duplicado. **B:** con T1 y T2, si T2 ya fue reversada por otro camino, el espejo de T1 apunta al contra **de T1** y no al de T2 (0 espejos apuntan al contra de T2): **no adopta el de otra transacción**. R-BIL-33 impide además que dos espejos compartan contra-asiento. **C:** ver R7-18 |
| R7-16 chequeo previo de duplicados | **CERRADO** | Con duplicados reales de los dos tipos: el caso 1 corta en R-AUD-15 y el caso 2 en R-BIL-33, cada uno con conteo y consulta, exit 3 y **0 índices aplicados** (aplicar.sql es atómico). Sin duplicados, aplica ×2 exit 0 con los dos índices |
| R7-17 USD, restitución con asiento, reverso de un REVERSO | **CERRADO** | `CU14ContraAsientoTest` **11/11** en verde (incluye `reversaEnDolares`, `restitucionConAsientoNoMueveNada`, `reversoDeUnReverso`) |
| Regresión `--rerun-tasks` | **PASS** | test 109 · webTest 113 · integrationTest **528** = **750/750**, 0 skip (`S4-regresion.txt`) |
| `ci_pasos.sh` (15 pasos de `ci.yml` y `boveda-y-esquema.yml`) | **PASS** | los 15 con exit 0, «FALLOS: ninguno», árbol limpio después (`S4-ci-pasos.txt`) |

### R7-18 · Baja · La adopción confía en que el contra-asiento previo es el inverso exacto, sin verificarlo

- Dónde: `CU14ReversarTransaccion.java` (bloque `contraAsiento = original.asientoId().map(asiento -> reversos.contraAsientoDe(dsl, asiento).orElseGet(…))`) y `ReversoRepositorio.contraAsientoDe`: elige el contra-asiento solo por `asiento_reversa_id`.
- Reproducción (caso C, base real, rol del servicio): un contra-asiento de **1.00** contra un original de **300.00**, escrito
  sin pasar por CU-24 → CU-14 lo **adopta** sin error: `solicitud EJECUTADA=1 · REVERSO=1`, pero en el mayor quedan **2
  cuentas** con neto ≠ 0 entre original y contra. Resultado: la billetera queda reversada entera, el mayor no, y el reverso figura como ejecutado.
- Alcance real: hoy todo escritor de `asiento_reversa_id` pasa por `CU24.reversar` (inverso exacto), y `ConsumoDeAsientos`
  además rechaza partidas que no son inversas (AP-CU24-05). Para llegar a esto hace falta escribir en la base sin pasar
  por el código. Por eso es Baja, como defensa en profundidad (regla 91.2: la invariante no vive en la base).
- Corrección: al adoptar, comparar las líneas del contra con el inverso del original (cuenta, debe↔haber, moneda), igual
  que AP-CU24-05; si no coincide, rechazar con un error de negocio en vez de marcar `EJECUTADA`.

### No cubierto (cuarta pasada)
- Datos reales de TEST (duplicados previos a R-AUD-15/R-BIL-33, reversos de EJEC-5 sin contra-asiento): solo se puede
  probar con acceso a TEST.
- La prueba con duplicados de R-BIL-33 insertó las transacciones sintéticas con `session_replication_role = replica`
  (simula datos heredados): no se probó qué camino real podría haberlas generado.

---

## Quinta pasada · EJEC-7b (`e950b783..16450ae1`)

- Alcance: R7-18 (CU-14 adopta solo el inverso exacto, AP-CU14-06) y B-10 (moneda en contratos de inversiones,
  garantía, tarifas, cumplimiento y organizador; 5 columnas `moneda CHAR(3) NULL` + CHECK de R-BIL-29). 120 archivos.
- Método: yo ejecuté esquema, mutantes, regresión y CI sobre `16450ae1` (checkout detached). La revisión estática de
  contratos la hicieron dos subagentes de solo lectura con lotes disjuntos (tarifas+garantía /
  cumplimiento+organizador+inversiones+R7-18). Re-verifiqué contra el código **cada Alta y cada Media que cito abajo**.
  Lo que quedó solo en el nivel de lectura de código se marca `PLAUSIBLE`.

### Lo ejecutado (evidencia en `evidencia/quinta-pasada/`)

| Verificación | Resultado |
|---|---|
| Esquema `e950b783` → `16450ae1`, aplicado ×2 | exit 0 / exit 0; las 5 columnas `CHAR(3) NULL`; 5 CHECK con nombre (`ck_<tabla>_moneda`) validadas; `generar_ddl.py` + `generar_semillas.py` → `git diff sql/` vacío (sin deriva). Mecanismo declarado: `COLUMNAS_AGREGADAS` + `docs/Restricciones.md` (`S5-esquema.txt`) |
| Filas viejas | `ADD COLUMN` deja NULL (mismo mecanismo probado con filas en las vueltas 1–4); todos los contratos que pueden traer NULL declaran `type: [string,'null']`. La base de prueba no tenía filas previas en estas 5 tablas |
| Bug 1 · garantía sumaba deudas de monedas distintas | **rojo→verde**: con el `SUM` viejo sin `GROUP BY`, 1 FAIL (`CU27ConsultarRestriccionTest.variasMonedas`); con `16450ae1`, 5/5 |
| Bug 2 · tarifas consolidaba monedas distintas | **rojo→verde**: sin AP-CU35-06 ni la guarda del repositorio, 2 FAIL (`CU35MonedaTest`: devengos BOB+USD; costo de proveedor USD); con `16450ae1`, 8/8 (`S5-rojo-verde-sumas.txt`) |
| Regresión `--rerun-tasks` de los 6 servicios | **2079/2079**, 0 skip: nucleo 109+113+529 · garantía 41+52+109 · tarifas 23+63+144 · cumplimiento 16+99+366 · organizador 15+51+124 · inversiones 36+37+152 (`S5-regresion.txt`) |
| `ci_pasos.sh` | 15/15 con exit 0, «FALLOS: ninguno», árbol limpio (`S5-ci-pasos.txt`) |
| Compatibilidad de contratos | Ningún campo quitado, renombrado ni con tipo cambiado; los `moneda` nuevos en **requests** son opcionales (`EntradaPublicacion`, `EntradaLiquidacion`, `EntradaEvaluacion`, `EntradaPruebaDeContinuidad`); los `required` nuevos van solo en respuestas; versiones subidas con changelog (garantía 1.4.0, tarifas/cumplimiento/organizador/inversiones 1.1.0). Excepciones: R7-20, R7-28 |
| Literales | El diff no agrega `"BOB"`/`Moneda.BOB` en `main`. `CU43RemitirReportes` usa `Moneda.USD` fijo, justificado: suma `monto_equivalente_usd` |

### Hallazgos

**R7-19 · Alta · INTRODUCIDA · Organizador: un límite nuevo sin moneda hereda la moneda guardada.**
`servicios/organizador/src/main/java/bo/aportaya/organizador/infraestructura/OrganizadorRepositorio.java:212-229`:
`if (moneda != null) set(moneda)`; si la evaluación (cliente 1.0.0) trae `limiteDeMontoDelNivel` sin moneda, el límite
**nuevo** queda atribuido a la moneda anterior (p. ej. USD) sin que nadie la haya declarado. El test
`CU92MonedaTest.sinMonedaNoTocaLaGuardada` (l.104-117) consagra justamente ese comportamiento. Es suponer la moneda de un
parámetro financiero (91.1.2, 00 §1.7). Corrección: si cambia el límite sin moneda, poner `moneda = NULL` («no
registrada»), o exigir la moneda cuando la ficha ya tiene una.

**R7-20 · Alta · existente, afirmación exagerada · El «bug corregido» de garantía no llega a quien lo consume.**
`RestriccionVigente.montoQueLaLevanta` sigue siendo la suma mezclada: el test lo espera así,
`CU27ConsultarRestriccionTest.java:138` → `745.50` = 700 BOB + 45.50 USD, y el contrato solo agrega «válido cuando
`moneda` no es null» (`garantia.yaml:104-105`). Su único consumidor, `grupos`, sigue leyéndolo
(`HechosPorHttp.java:223` → `MapeoDePostulacion.java:52` → `PrecondicionesDePostulacion.java:40`) y se lo muestra a
la persona en AP-CU68-01 sin moneda. El REPORTE de EJEC-7b dice «se corrigieron 2 bugs»; en garantía solo es cierto
para los campos nuevos. Que `grupos` adopte `porMoneda` figura como «Propuesta». Hace falta un ítem con dueño y fecha,
y deprecar el campo.

**R7-21 · Alta · existente, NO declarado · Otros caminos de garantía suman monedas distintas.**
`IndicadoresDeGarantiaRepositorio.java:23,35,46` (`SUM(monto_cubierto)`, `SUM(abono_recuperacion.monto)`, saldo de
todos los fondos) no agrupan por moneda, e `IndicadoresDeGarantia.java:71` etiqueta el total `Moneda.BOB`.
`ExpedienteRepositorio.java:272` también fija `Moneda.BOB` (`registro_incumplimiento` no tiene moneda). La pregunta «sin
otro camino que sume monedas distintas» da **FAIL** en garantía, aunque no lo introduce este diff.

**R7-22 · Alta · DECISION_REQUIRED no registrada · Un mes de tarifas con dos monedas no se puede cerrar nunca.**
AP-CU35-06 (`CU35CerrarLiquidacion.java:84-93`) rechaza el mes mezclado, y `liquidacion_ingresos` es una sola fila por
período: no hay manera de liquidar ese mes. Rechazar en vez de liquidar por moneda es una decisión de negocio que se
tomó sin registrarla como ambigüedad (en el REPORTE no figura en DECISION_REQUIRED). Hay que registrarla para Pablo.

**R7-23 · Media · Inversiones: la moneda de `valorCuota` sale de la posición, no de la cuota.**
`CU123Posiciones.java:189` usa `p.moneda()`, pero `valor_cuota` tiene su propia `moneda NOT NULL` que no se lee ni se
compara, y `CatalogoRepositorio.java:73,175` la escribe siempre `"BOB"` (esto ya estaba y está declarado). El contrato
1.1.0 promete «ISO-4217 de los precios por cuota». Hoy coincide solo porque todo es BOB.

**R7-24 · Media · Cumplimiento: `reclamo_cliente.moneda` no la escribe ningún camino de producción.**
`CU52AtenderReclamo.ingresar` no tiene llamador en `src/main` (el controlador solo invoca `responder`). En producción,
`ReclamoEnBandeja.moneda` es siempre null, aunque el contrato dice «la que CU-52 guardó».

**R7-25 · Media · PLAUSIBLE · Carrera en CU-35.** `monedasDelPeriodo` → `consolidar` → `costoDeProveedores` son lecturas
separadas en READ COMMITTED (`LiquidacionRepositorio.java:80-83,121-130`): un costo en USD que se inserta en el medio
se resta mezclado. No lo reproduje.

**R7-26 · Media · Conversión sin red sobre columnas fuente sin CHECK de dominio.** `Moneda.valueOf`/`MonedaEnum.fromValue`
sobre `deuda_participante.moneda` (`GestionRepositorio.java:51`), `tarifario.moneda_base` (`MapeoDeTarifarios`),
`posicion_inversion.moneda` y `limite_operativo_billetera.moneda` (`AdhesionController.java:177`): son `CHAR(3)` sin
CHECK BOB/USD, y un código fuera del enum da 500 en campos que ahora son `required`. Igual que R7-05b.

**R7-27 · Baja · R7-18: el rechazo se prueba con un solo caso** (importe distinto). La comparación
(`CU14ReversarTransaccion.adoptable`) es correcta como multiconjunto (cuenta, debe↔haber, moneda, cantidad de líneas),
pero faltan tests de moneda distinta, cuenta distinta y línea de más o de menos. Caso límite: un asiento simétrico es
su propio inverso.

**R7-28 · Baja · `nucleo-financiero.yaml` agrega AP-CU14-06 sin subir `info.version`** (sigue en 1.6.0) ni changelog (96.4.4).

**R7-29 · Baja · organizador:** el `400` nuevo (moneda que no coincide) no tiene schema; CU-92 descarta la `moneda`
recibida si no hay descenso de nivel. **tarifas:** ningún test cubre un cargo COBRADO en otra moneda que su devengo (la
rama `cargo_comision` del UNION se puede borrar sin rojo).

**R7-30 · Info · Importes con moneda NULL desde el primer día, declarados DECISION_REQUIRED:** el límite inicial del
organizador (CU-90) y el sandbox regulatorio. El evento `prueba_continuidad_registrada` lleva `perdidaBruta` sin
moneda si no llega en la entrada. Ambos son compatibles, pero la regla 91.1.2 sigue sin cumplirse mientras Pablo no decida.

### Cuenta (quinta pasada)
| Bloqueante | Alta | Media | Baja | Info |
|---|---|---|---|---|
| 0 | 4 (R7-19 introducida; R7-20/21 ya existían; R7-22 decisión no registrada) | 4 | 3 | 1 |

### No cubierto
- Las Medias de lectura de código (R7-25) no se ejecutaron; R7-19..24 y R7-26 se verificaron contra el código citado.
- Filas viejas reales en las 5 tablas (la base de prueba no tenía); consumidores de eventos sin test de contrato.
- Flutter/Angular, que consumen estos contratos, no se corrieron en esta pasada.
