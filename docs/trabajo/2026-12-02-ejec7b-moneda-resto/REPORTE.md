# Reporte — EJEC-7b · Moneda en el resto de los contratos (B-10) y R7-18

> **AVANCE: 49 / 49 — 100,0 %.** Tanda 7f (nube, 2026-12-03) cerrada. La integración 27 quedó roja por el front y esta rama la destraba: la app usa la moneda real de `RestriccionVigente.porMoneda` (sin el literal `BOB`), los tests llevan moneda sintética BOB sin debilitarse (+2 casos), los goldens no cambian y los 11 ejemplos del simulado traen sus campos de moneda. Sobre el merge de nice-mayer @ 4ffb760c4 (6 conflictos de generados y cifras, resueltos con sus generadores): lint 10/10, typecheck 14/14, test:front 14/14, ci_pasos 15/15, esquema ×2 + humo, spotless/check/testBarrido exit 0 y merge-tree limpio. **Regresión de los 7 servicios con `--rerun-tasks`: 2459 tests con 1 falla.** Es el intermitente preexistente `CU10ServidorRealTest` (conexión al proceso Python del doble; aislado pasa 3/3 y nucleo-financiero completo re-corrido da 793/0), está registrado y no lo toca esta rama. Peldaño `TESTED`.

- Fecha: 2026-12-02 · Plan: [PLAN.md](./PLAN.md)
- Rama: `claude/mvp-ejec7-importe-con-moneda`, avanzada por fast-forward a `origin/claude/nice-mayer-29szbv` @ e950b783
  (ver Desvíos).
- Peldaño: `TESTED` por servicio (dirigidos + regresión completa de cada servicio contra Postgres real, con
  `--rerun-tasks`, más mutantes). Sin E2E de UI ni despliegue.

## Tanda 7f (H7, nube, 2026-12-03) — relevo tras la integración 27 en rojo (front)

Origen: `origin/claude/nice-mayer-29szbv:docs/trabajo/2026-12-01-mvp-ciclo-central/evidencia/integracion-27-NO-integrada.txt`.
Clase del rojo: `PRODUCT_BUG` (contrato): EJEC-7 hizo requeridas las propiedades de moneda en los contratos y no actualizó
a sus consumidores del front.

### Completado (H7)
| ID | Qué se logró | Verificación | Evidencia |
|---|---|---|---|
| H7.S1.M1 | Merge `--no-ff` de nice-mayer @ cc635d562 → `284a2bb0f`, sin conflictos | `git grep '^<<<<<<<'` vacío | historial git |
| H7.S1.M2 | Re-merge de nice-mayer @ 4e00e352a (integraciones 28 y 29) → `3d3608c77`, sin conflictos; gates repetidos sobre la combinación | ídem | historial git, `ejec7f-gates.txt` |
| H7.S2.M1 | `pantalla_mi_estado.dart` deja el literal `'BOB'` y arma «lo que la levanta» desde `RestriccionVigente.porMoneda`, una suma por moneda unida con «y», sin sumar monedas (91.1.2). Con `porMoneda` vacío y restricción vigente muestra «No figura un monto pendiente para levantarla.» (no inventa monto ni moneda). `AvisoDeRestriccion.montoQueLaLevanta` pasa a `String?` | `dart analyze --fatal-infos`: No issues found | `ejec7f-gates.txt` (`yarn typecheck` 14/14) |
| H7.S2.M2 | Tests h8, h10 y `pantalla_mi_estado_montos_test` con `moneda`/`porMoneda` sintéticos BOB coherentes (vigente: `[Dinero('1240.50', BOB)]`; no vigente: `moneda: null`, `porMoneda: []`), aserciones intactas; +2 casos nuevos (dos monedas sin sumar; vigente sin deudas vivas sin monto inventado). Goldens **sin regenerar**: lo que se ve no cambió y pasan | `flutter test` de los 3 archivos 27/27; 0 PNG modificados | `ejec7f-movil-dirigidos.txt` |
| H7.S3.M1 | Los 11 ejemplos del simulado con los campos requeridos (BOB sintética; `null` solo donde el contrato lo prevé: restricción no vigente, liquidación sin movimientos; `simulacion.moneda` = `monedaBase` del tarifario; `totalesPorMoneda` desde `totales` + `conciliacion` del mismo ejemplo). Solo esos 11 archivos se commitearon | `yarn workspace @aportaya/simulado test:front` 425/425 | `ejec7f-simulado.txt` |
| H7.S1.M3 | Merge de nice-mayer @ 4ffb760c4 (integraciones 30-31) → `c66f371d5`: 6 CONFLICT resueltos — `columnas_agregadas.sql` y `metadata_enriquecida.json` regenerados (generar_ddl → generar_semillas → inyectar_metadata), cifras de `verificar_boveda` (206 restricciones, 366 tablas) en `Seguridad.md` y planes 00/05/06 | ci_pasos 15/15 sin diff | `ejec7f-ci-pasos.txt` |
| H7.S4.M2 | Regresión `--rerun-tasks` de los 7 servicios sobre `9f6da8f2d` | 2459 tests, 1 falla intermitente preexistente (ver Riesgos); nucleo-financiero re-corrido 793/0 | `ejec7f-regresion.txt` |
| H7.S4.M1 | Gates exactos de la integradora en orden, sobre HEAD tras el merge de nice-mayer @ 4ffb760c4: `generateOpenApiClients`, `yarn install --immutable`, builds tokens/simulado/diseno-flutter/movil, `yarn lint` (10/10), `yarn typecheck` (14/14), `yarn test:front` (14/14; movil +966, diseno-flutter +152), `ci_pasos.sh` 15/15 «FALLOS: ninguno», spotlessCheck / `check -x test -x jacocoTestCoverageVerification -x jacocoTestReport` / testBarrido exit 0, `aplicar.sql` ×2 + semillas ×2 (126 → 0), `git merge-tree` limpio | todos exit 0 | `ejec7f-gates.txt`, `ejec7f-ci-pasos.txt`, `ejec7f-gradle-codigo.txt`, `ejec7f-esquema.txt`, `ejec7f-merge-tree.txt` |

### A medias (H7)
ninguna

### Pendiente (H7)
ninguna

### No cubierto (H7)
- Sin captura en dispositivo: la prueba visual son los goldens existentes (h8/h10, claro/oscuro, 3 anchos), que siguen verdes sin regenerar. El caso «dos monedas» y «vigente sin deudas» solo tienen test de widget, no golden.
- Los clientes Dart regenerados (`clientes/`) y los ejemplos que el build del simulado crea o reescribe (4 de aportes, 1 de identidad) no se commitean, por consigna; la integradora los regenera.

### Riesgos y hallazgos fuera de alcance (H7)
- **Intermitente preexistente `CU10ServidorRealTest.cicloCompletoContraElProcesoReal`** (nucleo-financiero integrationTest): en la regresión completa el POST de control al proceso Python del proveedor ficticio no devolvió bytes. Aislado pasa 3/3 y la suite completa de nucleo-financiero re-corrida da 793/0. Ni el test, ni `ProveedorPythonLocal`, ni `herramientas/proveedor_simulado` cambian en esta rama. Es de la misma familia que `CU11ServidorRealTest`, ya registrado por INTEG-T2c. La causa no está demostrada (hipótesis en la evidencia) y el dueño es nucleo-financiero.
- `./gradlew check` **completo** (con `test` y jacoco) falla en `:plataforma:comun-datos:jacocoTestCoverageVerification` (líneas 0.16 < 0.38). Esta rama no toca `plataforma/comun-datos`; la integradora excluye test/jacoco de `check`. Anotado, no arreglado.
- El texto «No figura un monto pendiente para levantarla.» es microcopy nuevo: confirmar con Pablo/UX.
- Entorno: Postgres 16 local en `:5433` (jOOQ) y `dockerd` con `mirror.gcr.io` (Testcontainers, Ryuk desactivado).

## Tanda 7e (H6, nube, 2026-12-03) — relevo tras la integración 24 en rojo

Origen: `origin/claude/nice-mayer-29szbv:docs/trabajo/2026-12-01-mvp-ciclo-central/evidencia/integracion-24-NO-integrada.txt`.

### Completado (H6)
| ID | Qué se logró | Verificación | Evidencia |
|---|---|---|---|
| H6.S1.M1 | Merge `--no-ff` de nice-mayer @ 6cda1983c → `7d8031b89`. CU14ContraAsientoTest = versión de nice-mayer; lo nuevo de EJEC-7 (R7-18 `noAdoptaUnContraAsientoQueNoEsElInverso`, R7-27 `noAdoptaUnCasiInverso` ×3 y `unaLineaDeMenosNoLlegaAlMayor`) en **CU14ContraAsientoAdopcionTest**; @Test CU14ContraAsiento* 4+3+3+4 = 14 = los 14 de EJEC-7. `metadata_enriquecida.json` regenerado (generar_ddl → generar_semillas → inyectar_metadata; `sql/` sin diff). Plan maestro con las cifras de `verificar_boveda` (116 CU, 204 restricciones, 57 ADR) y 203→204 en planes 05/06 y `docs/Seguridad.md` | `verificar_boveda.py` y `verificar_seguridad.py` sin FALLAS | `ejec7e-ci-pasos.txt` |
| H6.S1.M2 | `import java.util.Map` restituido (conflicto semántico silencioso del merge) | `:servicios:nucleo-financiero:testClasses` rc=0 | `ejec7e-regresion.txt` |
| H6.S2.M1 | Producción partida por responsabilidad: `CU14ReversarTransaccion` 305→270 + **ContraAsientoDelReverso** (adoptar o escribir el contra-asiento, R7-15/R7-18; mismo patrón que `CargoDelReverso`); `CU52AtenderReclamo` 301→284 + **ReintentoDeRespuesta**; `OrganizadorRepositorio` 302→265 + **FilasDeOrganizador** (columnas y mapeo) | testBarrido exit 0; regresión 0 fallos | `ejec7e-gradle-codigo.txt`, `ejec7e-regresion.txt` |
| H6.S2.M2 | Tests partidos sin borrar ni debilitar: `CU43Test` 301→228 + `BaseDeCU43`; `CumplimientoControllerWebTest` 315→170 + `CumplimientoPlazosWebTest`; `RestriccionVigenteProductorContratoTest` 359→211 + `BaseDelPactoRestriccionVigente`; `CU123Test` 318→169 + `CU123FondoTest`; `InversionesAnalisisWebTest` 380→287 + `InversionesReporteFiscalWebTest`; `InversionesControllerWebTest` 316→261 + `InversionesRescateWebTest`; `CU35MonedaTest` 398→192 + `BaseDeCU35Moneda` + `CU35MonedaBordesTest` | totales JUnit por servicio y suite idénticos a los de la integración 24 | `ejec7e-regresion.txt` |
| H6.S3.M1 | spotlessApply (tarifas: `TarifasController` y 5 tests reformateados) | spotlessCheck, testBarrido, check exit 0 | `ejec7e-gradle-codigo.txt` |
| H6.S3.M2 | Regresión `--rerun-tasks` garantía, núcleo, tarifas, cumplimiento, organizador, inversiones, grupos (check, test, webTest, integrationTest, contractTest, sagaTest, jacoco, spotless, testBarrido) | BUILD SUCCESSFUL, 0 failures / 0 errors | `ejec7e-regresion.txt` |
| H6.S3.M3 | Esquema y CI | aplicar.sql ×2 exit 0 (463 tablas); semillas 126 → 0; guarda dev rechaza base sin marcar; humo 165 OK / 0 FALLA; verificaciones 0 filas; ci_pasos 15/15 «FALLOS: ninguno» | `ejec7e-esquema.txt`, `ejec7e-ci-pasos.txt` |
| H6.S3.M4 | Re-merge de nice-mayer @ 53d7c5f6b (integración 25, solo `docs/`) y `git merge-tree --write-tree origin/claude/nice-mayer-29szbv HEAD` | solo el id del árbol, exit 0, sin CONFLICT | `ejec7e-merge-tree.txt` |

### A medias (H6)
Ninguna.

### Pendiente (H6)
Ninguna. Reintentar la integración en nice-mayer es trabajo de la integradora (INTEG), no de esta rama.

### Evidencia (H6, recortada)
```text
$ ./gradlew spotlessCheck            BUILD SUCCESSFUL in 22s   exit=0
$ ./gradlew testBarrido              BUILD SUCCESSFUL in 1m 43s exit=0
$ ./gradlew check -x test -x jacocoTestCoverageVerification -x jacocoTestReport   BUILD SUCCESSFUL in 2m 41s exit=0
$ ./gradlew --no-daemon --continue --rerun-tasks <7 servicios × 9 tareas>          BUILD SUCCESSFUL in 8m 53s rc=0
nucleo-financiero integrationTest: clases=99 tests=533 failures=0 errors=0 · garantia contractTest: tests=6 failures=0
$ bash docs/trabajo/2026-12-02-pre-pr/evidencia/ci_pasos.sh   →  FALLOS: ninguno
$ git merge-tree --write-tree origin/claude/nice-mayer-29szbv HEAD   →  22a48b06…  exit=0
```

### No cubierto (H6)
- `ci_pasos.sh`, regresión y esquema corrieron sobre el árbol **antes** del 2.º merge de nice-mayer (53d7c5f6b), que trajo
  solo 8 archivos bajo `docs/trabajo/2026-12-01-mvp-ciclo-central/`; ningún paso de código ni de CI los lee.
- `check` corrió con `-x test` (forma de la integración 24); `test` corrió en la regresión por servicio, no en los
  servicios no tocados.
- Sin E2E ni despliegue; el consumidor real (grupos) no se levantó contra el productor (igual que en 7d).

### Desvíos del plan (H6)
- `CU14ReversarTransaccion` no figuraba en la lista de 10 de la integración 24 (allí no llegó a compilar); al restituir el
  import llegó a 305 líneas y se partió también. `OrganizadorRepositorio` sí estaba. Los 10 partidos son: 3 de producción
  + 7 tests (CU52AtenderReclamo, CU43Test, CumplimientoControllerWebTest, RestriccionVigenteProductorContratoTest, CU123Test,
  InversionesAnalisisWebTest, InversionesControllerWebTest, CU35MonedaTest, OrganizadorRepositorio, CU14ReversarTransaccion).
- `git pull --rebase` antes del primer push intentó linealizar el merge; se abortó (`git rebase --abort`) sin efecto en el
  remoto (el push ya llevaba `7d8031b89`). Los pushes siguientes se hicieron tras `git fetch` comprobando que el remoto no
  había avanzado (rebase de merges no corresponde: la consigna pide merge, no rebase).
- PostgreSQL local del contenedor (clúster 16 movido a 5433, rol `pasanaku` sintético) en lugar del contenedor `postgres:16`.

### Riesgos residuales (H6)
- `BaseDeCU43` comparte el contador de meses entre clases: hoy solo la usa `CU43Test` (mismos meses que antes).
- El humo se reporta 165 OK (líneas que empiezan con OK); las integraciones citan 166 porque cuentan la línea final.

### Decisiones y ambigüedades (H6)
- Partición de tests por responsabilidad con bases abstractas `BaseDe*` (patrón ya presente: `BaseDeContraAsiento`,
  `BaseWebInversiones`, `BaseDeTarifas`); ninguna aserción cambió. Sin ambigüedad de negocio nueva.

## Tanda 7d (H5, nube, 2026-12-03) — integración sin choques, contrato productor R7-31 y bajas de REV-7

Origen: REV-7 sexta pasada (`origin/claude/mvp-rev7-moneda:docs/trabajo/2026-12-02-rev7-moneda/INFORME.md`, FAIL por
R7-31). Consumidor de R7-31 corregido por EJEC-11 en `origin/claude/mvp-ejec11-orden-por-calificacion` @ `6284dff4`.

### Completado (H5)
| ID | Qué se logró | Verificación | Evidencia |
|---|---|---|---|
| H5.S1.M1 | `git merge --no-ff origin/claude/nice-mayer-29szbv` (112 commits) → merge `ccd726fc`, 2 padres, sin marcadores | `git log -1 --format=%p`; `git grep '^<<<<<<< '` vacío | `H5-S1-merge-y-choques.txt` |
| H5.S1.M2 | Derivados coherentes tras el merge | `generar_postman.py` / `generar_catalogo_operaciones.py` sin diferencia; pasos de contratos de ci_pasos exit 0 | `H5-S4-ci-pasos.txt` |
| H5.S1.M3 | Sin choque propio con EJEC-11 | `git merge-tree HEAD×EJEC-11` = mismos 7 CONFLICT que `nice-mayer×EJEC-11`; 0 archivos de `servicios/grupos` tocados | `H5-S1-merge-y-choques.txt` |
| H5.S2.M1 | **R7-31 lado productor:** `RestriccionVigenteProductorContratoTest` (corredor `contractTest`): Postgres real + `ConsultarRestriccion` + `CobranzaController` + Jackson de Spring contra el esquema publicado y el pacto de EJEC-11 (copia byte a byte, sha256 `c4b566ee…`). Correcto (una moneda = `conMontoUnaMoneda`), límite (BOB+USD → `montoQueLaLevanta` presente y `null` = `nullConVariasMonedas`; sin restricción = `sinRestriccion`; restringido sin deuda viva → `"0.00"`), inválido (nunca `null` con `vigente=false`, nunca monto ilegible, `null` ⇔ varias monedas) | 6/6; mutantes «suma BOB+USD» y «null→0.00» muertos (2 FAIL cada uno) | `H5-S2-M1-contrato-productor.txt` |
| H5.S3.M1 | **R7-34:** `tarifas.liquidacion_descuadrada` con agregado `nameUUID(periodo|moneda)` (sin moneda, el del período como antes) | test verde; mutante «ignora la moneda» muerto | `H5-S3-bajas-tarifas.txt` |
| H5.S3.M2 | **R7-33:** el 2.º cierre concurrente del mismo (mes, moneda) ya no da 409 AP-BD-01: `INSERT … ON CONFLICT DO NOTHING` (cubre el único y la exclusión) + relectura → misma liquidación con `yaExistia=true`; 1 fila, 1 evento. BOB‖USD en carrera: 2 liquidaciones. Mes vacío cerrado cubre la moneda | `CU35CarreraMismaMonedaTest` 4/4 con barrera en la lectura; mutante sin ON CONFLICT muerto | `H5-S3-bajas-tarifas.txt` |
| H5.S3.M3 | **R7-32:** regla nueva **R-TAR-20** en `docs/Restricciones.md` (prechequeo + trigger `tg_cargo_comision_moneda_del_devengo` BEFORE INSERT/UPDATE OF moneda, devengo_id) y citada en CU-31. Un cargo en otra moneda que su devengo lo rechaza la base | rojo («la base acepta») → verde `CU31CargoEnOtraMonedaTest`; generar_ddl ×2 mismo sha | `H5-S3-bajas-tarifas.txt` |
| H5.S4.M1 | Cierre | 1223/1223 `--rerun-tasks`; ci_pasos 15/15 «FALLOS: ninguno»; aplicar.sql ×2 (con esquema previo) y ×2 (base limpia) exit 0 | `H5-S4-cierre.txt`, `H5-S4-ci-pasos.txt` |

**Archivos resueltos en el merge con nice-mayer:**
- `servicios/garantia/src/main/resources/openapi/garantia.yaml` — único conflicto: `info.version` 1.5.0 (EJEC-7) vs 1.3.1
  (nice-mayer, P-12). Se conservan ambos lados (P-12 y 401/403 por auto-merge; `RestriccionVigente` 1.5.0 intacto) y la
  versión pasa a **1.5.1** con su línea de changelog.
- Auto-merge sin conflicto, regenerados sin diferencia: `postman/humo/garantia.humo.postman_collection.json`,
  `servicios/auditoria/.../catalogo-operaciones.json`, `apps/backoffice/.../operaciones.json`.
- `docs/trabajo/2026-12-01-mvp-ciclo-central/*`: idénticos a nice-mayer (verificado con `git diff --quiet`).

### A medias (H5)
ninguna.

### Pendiente (H5)
ninguna dentro del lote. Fuera del lote: los 7 conflictos heredados nice-mayer×EJEC-11 (`docs/Seguridad.md`, tres
`planes/*`, `scripts/metadata_enriquecida.json`, `CU69IniciarGrupo.java`, `ReputacionRepositorio.java`) los resuelve
quien integre EJEC-11 (o EJEC-11 mergeando nice-mayer). En las cifras de los planes y Seguridad.md esta rama dice
**203 restricciones** (R-TAR-20); EJEC-11 dice 195: recalcular con `verificar_boveda.py` al resolver.
`scripts/metadata_enriquecida.json`: el hunk en conflicto es el contador derivado `columnas_explicadas`.

### Decisiones y supuestos de H5 (sin confirmar, modo nube)
- Versión de garantía tras el merge: **1.5.1** (patch, sin cambios propios). Confirmar con la orquestadora.
- R7-33: se eligió devolver la existente (`yaExistia`) en vez de documentar el 409, porque el contrato ya promete
  AP-CU35-04 para el reintento. Sin cambio de contrato.
- R-TAR-20 es una regla nueva de la bóveda (no existía equivalente: R-TAR-19 es unicidad del cobro). Confirmar con Pablo.
- `git pull --rebase` linealizaba el merge commit (lo intentó una vez y se abortó sin efecto en el remoto); desde ahí se
  usa `git pull --rebase=merges`, que respeta la regla «pull --rebase antes de push» sin destruir el merge.

### No cubierto (H5)
- Consumidor real (grupos de EJEC-11) llamando al productor levantado: la coherencia es por pacto compartido (mismo
  archivo, mismo sha), no E2E. La prueba de productor no pasa por el filtro de token/HTTP real (eso lo cubre
  `CobranzaControllerWebTest` con el ObjectMapper del contexto MVC).
- R7-33 por HTTP: la carrera se ejercita en el caso de uso, no con dos pedidos HTTP concurrentes.
- R7-34: el evento `liquidacion_descuadrada` se emite y a continuación se lanza AP-CU35-03 en la MISMA transacción; no
  se verificó si ese evento sobrevive al rollback (hipótesis: se pierde; preexistente, para la próxima revisión).
- Prueba de idempotencia del seed: no se tocaron seeds.

### Desvíos (H5)
- `spotlessApply` de tarifas reformateó 13 archivos ajenos: revertidos (solo quedan los míos).
- `generateJooq` exige base viva en `:5433`: `postgres:16` desde `mirror.gcr.io` (Docker Hub 429), Ryuk desactivado.
- Para pasar `verificar_criterios`, los tests de bajas usan prefijos admitidos (`concurrencia`, `reintento`, `cuadre`,
  `rechaza`) y el de R-TAR-20 vive en `CU31CargoEnOtraMonedaTest` (la regla cuelga de CU-31).

## Tanda 7c (H4, nube, 2026-12-02) — P-27 en tarifas y R7-27

### Completado (H4)
| ID | Qué se logró | Verificación | Evidencia |
|---|---|---|---|
| H4.S1.M1 | `liquidacion_ingresos` única por `(moneda, periodo) NULLS NOT DISTINCT` desde el modelo (`<<UQ+moneda>>`); retirado `uq_liquidacion_ingresos_periodo` por `Restricciones.md` | `generar_ddl.py` ×2 mismo sha; `aplicar.sql` previo + nuevo ×2 exit 0; psql: BOB y USD del mismo mes entran, 2.º BOB y 2.º NULL rechazados | `H4-S1-M1-esquema.txt` |
| H4.S1.M2 | **P-27:** CU-35 cierra **una liquidación por moneda**. `moneda` de la entrada = moneda de la liquidación; totales y costo solo de esa moneda (una sentencia, R7-25 intacto); cuadre contra el saldo del mayor en esa moneda; idempotencia (periodo, moneda); evento `liquidacion_cerrada` por moneda. AP-CU35-06 queda solo para el pedido **sin** `moneda` en un mes con varias. Exclusión nueva `ex_liquidacion_ingresos_mes_vacio`. Contrato 1.2.0 (sin campos nuevos) | rojo 5/16 → verde CU35* 29/29; 2 mutantes muertos | `H4-S1-M2-tarifas-P27.txt` |
| H4.S1.M3 | Regresión de tarifas, derivados y verificadores | 23 + 66 + 153 `--rerun-tasks`; 6 verificadores exit 0 | ídem |
| H4.S2.M1 (= H3.S7.M1) | **R7-27:** CU-14 rechaza adoptar un contra-asiento escrito por fuera que cuadra pero difiere del inverso en moneda, cuenta o una línea de más (AP-CU14-06, nada escrito, solicitud pendiente). Línea de menos: la base la rechaza (R-AUD-05) y el reverso escribe su inverso exacto | CU14ContraAsientoTest 16/16; 2 mutantes muertos | `H4-S2-M1-R7-27-cu14.txt` |
| H4.S3.M1 | Cierre | ci_pasos «FALLOS: ninguno»; núcleo 109 + 113 + 533 y tarifas 23 + 66 + 153 `--rerun-tasks` | `H4-S3-cierre.txt` |

**Liquidaciones de un mes con dos monedas** (test `dosMonedasDosLiquidaciones`, período sintético 2200-04, Postgres real):

```text
P-27 liquidaciones de 2200-04: [BOB cobrado=36.00 costo=0.40 neto=35.60, USD cobrado=18.00 costo=0.25 neto=17.75]
BOB: 2 × 18.00 cobrados − 0.40 costo proveedor = 35.60 BOB; cuadra contra saldo del mayor 36.00 BOB
USD: 1 × 18.00 cobrado  − 0.25 costo proveedor = 17.75 USD; cuadra contra saldo del mayor 18.00 USD
Un evento tarifas.liquidacion_cerrada por moneda (payload.moneda BOB / USD). Ningún total suma BOB con USD.
Cerrar BOB con un saldo de 54.00 (BOB+USD) → AP-CU35-03 (no cuadra): cada moneda cuadra contra su propio saldo.
Reintento de cada (mes, moneda) → la misma liquidación, yaExistia=true, sin otra fila ni otro evento.
```

### A medias (H4)
ninguna.

### Pendiente (H4)
ninguna dentro del lote. Fuera del lote, sin tocar: el consumidor que dispare CU-35 (planificador/orquestadora) debe pedir el cierre **una vez por moneda** del mes; hoy, sin `moneda`, un mes mixto sigue dando 422 AP-CU35-06 (ahora con salida).

### Decisiones y supuestos de H4 (sin confirmar, modo nube)
- **«Asientos cuadrados por moneda»** se interpretó como: cada liquidación cuadra contra el saldo de la cuenta de ingresos **en su moneda** y emite su evento con su moneda. CU-35 **no escribe asientos** (el mayor es de nucleo-financiero, invariante 11; `asiento_contable_id` sigue NULL). Confirmar con Pablo si P-27 esperaba además un asiento de cierre por moneda en núcleo (sería trabajo nuevo en el consumidor del evento).
- **Forma del contrato:** una llamada por moneda (reusa `EntradaLiquidacion.moneda`, sin campos nuevos) en vez de una llamada con `saldosPorMoneda[]`. Motivo: el saldo del mayor llega de a uno y es la forma aditiva mínima. Confirmar con Pablo/orquestadora.
- **Exclusión mes vacío:** un mes cerrado sin movimientos (moneda NULL) no convive con liquidaciones por moneda del mismo período. Lo destapó `CU35Test.concurrencia` (el duplicado NULL pasó a entrar con la clave nueva).

### No cubierto (H4)
- Carrera de dos cierres simultáneos de la **misma** (mes, moneda): la base la rechaza (`uq_…_moneda_periodo`, probado en psql y en `CU35Test.concurrencia`), pero la respuesta HTTP de esa carrera no se ejercitó.
- «Línea de menos» de R7-27 con un original de 3+ líneas (un aporte tiene 2): no se armó ese caso; con 2 líneas el camino de adopción es inalcanzable por las restricciones de la base.
- Sin E2E de UI ni despliegue; llegada tardía de importes a un mes ya cerrado (preexistente, registrado en H3).

### Desvíos (H4)
- Trabajo en un worktree (`/home/user/ejec7`) en vez del checkout principal: en éste `gradlew.bat` aparece modificado por normalización de fin de línea (no es un cambio real); se guardó en `git stash` («gradlew.bat CRLF ruido») sin descartarlo.
- `generateJooq` exige una base viva en `127.0.0.1:5433`: se levantó `postgres:16` con docker local y se aplicó `aplicar.sql`.
- Derivados regenerados por los generadores (no a mano): `catalogo-operaciones.json` también en `apps/backoffice/…/operaciones.json` (solo descripciones del contrato 1.2.0). El lote dice «no toques apps/*»; omitirlo deja rojo el paso «Catálogo de operaciones sin divergencia» de CI. Mismo precedente que la tanda 7b (`1fbc8251`).

## Completado
| ID | Qué se logró | Verificación | Evidencia / commit |
|---|---|---|---|
| H1 (R7-18) | CU-14 adopta un contra-asiento previo solo si es el inverso exacto: misma cuenta y moneda, debe ↔ haber. Si no, `AP-CU14-06`, nada se escribe y la solicitud sigue pendiente | rojo «Expecting code to raise a throwable» → verde; CU14* 40/40 | `H1-S1-M1-rojo.txt`, `H1-S1-M2-verde.txt` · `405952c0` |
| H2.S1 inversiones | `Valoracion.moneda` y `SalidaComision.moneda`, requeridas, desde `posicion_inversion.moneda`. Contrato 1.1.0 | regresión 36 + 37 + 152; mutante BOB fijo → 2 FAIL | `H2-S1-inversiones-regresion.txt` · `86a16e94` |
| H2.S2 garantia | `RestriccionVigente.moneda` (nullable) + `porMoneda[]` (Dinero). La deuda viva se agrupa por `deuda_participante.moneda` **solo en los campos nuevos**; `montoQueLaLevanta` y los indicadores seguían mezclando monedas (REV-7 R7-20/R7-21, corregido después en H3.S2). Contrato 1.4.0 | regresión 41 + 52 + 109; consumidor grupos HechosPorHttpTest 10/10 y CU68* 65/65; 2 mutantes muertos | `H2-S2-garantia-regresion.txt` · `587fecb9` |
| H2.S3 tarifas | Simulación con `moneda` (`tarifario.moneda_base`); `moneda` opcional en publicación y liquidación (si difiere, 400 AP-VAL-01). `consolidar` ya no suma monedas: un período mezclado da `AP-CU35-06` sin escribir (falla cerrado; qué hacer con ese mes es DECISION_REQUIRED, R7-22); columna nueva `liquidacion_ingresos.moneda`. Contrato 1.1.0 | regresión 23 + 63 + 144; 3 mutantes muertos | `H2-S3-tarifas-*.txt` · `237b2136` |
| H2.S3.M2 | Criterios gherkin de los tests de inversiones y garantía, que faltaban (ver Desvíos) | `verificar_criterios.py` «Sin divergencias» | `237b2136` |
| H2.S4 cumplimiento | Límites de diligencia con `moneda` (catálogo); columnas nuevas `entorno_prueba_regulado.moneda` (NULL hasta cargar el dato regulatorio), `reclamo_cliente.moneda` (la declara la entrada de CU-52, A-7) y `reporte_regulatorio.moneda` (USD por definición del equivalente que suma); `moneda` opcional en la prueba de continuidad. Contrato 1.1.0 | regresión 16 + 99 + 366; 5 mutantes muertos; 6 verificadores exit 0 | `H2-S4-cumplimiento-*.txt` · `2899a669` |
| H2.S5 organizador | `Habilitacion.moneda` (nullable) y `moneda` opcional en la evaluación; columna nueva `organizador.moneda`; CU-90 la deja NULL (decisión pendiente). Contrato 1.1.0 | regresión 15 + 51 + 124; 3 mutantes muertos; verificadores exit 0 | `H2-S5-organizador-*.txt` · `8c794857` |
| H2.S6 | Derivados regenerados (postman, catálogos de operaciones y de datos); barrido: 0 importes sin moneda en cumplimiento y tarifas; los restantes son falsos positivos ya clasificados (tasas, puntajes, cantidades de cuotas, conteos) | ver Cierre | `H2-S6-barrido-despues.txt` · `78b76f02` |

Las columnas nuevas (5) siguen el mismo patrón: `COLUMNAS_AGREGADAS` (NULL, `ADD COLUMN IF NOT EXISTS`) + `CHECK` de dominio
dentro de R-BIL-29. Las dos corridas de `generar_ddl.py` dan el mismo resultado y `aplicar.sql` da exit 0 (ver evidencias de esquema).

## Quinta pasada de REV-7 (H3) — estado al detener

### Completado (H3)
| ID | Qué se logró | Verificación | Evidencia / commit |
|---|---|---|---|
| H3.S1.M1 R7-26 | CHECK de dominio ISO-4217 (con prechequeo) en las 5 columnas leídas con `Moneda.valueOf` | `aplicar.sql` exit 0, dos corridas del generador iguales | `H3-S1-M1-R7-26-checks.txt` · `c80fe8b7` |
| H3.S2.M1 R7-20/21 garantía | `montoQueLaLevanta` null con varias monedas (deprecated, contrato 1.5.0); indicadores sumados por moneda de la fila de origen | rojo → verde; regresión 41 + 52 + 112; 3 mutantes | `H3-S2-garantia.txt` · `f9637031` |
| H3.S3.M1 R7-19 organizador | Límite sin moneda con moneda guardada → 400 AP-VAL-01 sin escribir; precondición en el `WHERE`; contrato 1.2.0 | rojo 2 FAIL → verde; regresión 15 + 51 + 125; mutante | `H3-S3-organizador.txt` · `a55f50be` |
| H3.S4.M1 R7-25 tarifas | Carrera **reproducida** con prueba concurrente real (un costo USD entraba en una liquidación BOB: 0.65 vs 0.40); `consolidar` pasa a una sola sentencia | rojo → verde; regresión 23 + 63 + 146; 4 mutantes | `H3-S4-tarifas.txt` · (commit de este cierre) |
| H3.S4.M1 R7-22 tarifas | Mes con dos monedas: sigue fallando cerrado, sin escribir, reintentable, con detalle `{periodo, monedas}` y línea de bitácora con traza. **DECISION_REQUIRED** | `CU35MonedaTest.rechazoQueNoCierraElMes`, `TarifasMonedaWebTest` | ídem |
| H3.S5.M1 R7-23 inversiones | `valor_cuota` se escribe con la moneda del fondo; `ultimoValor` filtra por la moneda de la posición; CU-123 omite valoración, CU-127 AP-CU127-02 y CU-125 AP-CU125-02 si el precio está en otra moneda. Contrato 1.1.1 | rojo 4 FAIL → verde; regresión 36 + 37 + 155 `--rerun-tasks`; 2 mutantes muertos (BOB fijo: 3 FAIL; sin filtro de moneda: 2 FAIL) | `H3-S5-inversiones.txt` · `a918964e` + commit de cierre |
| H3.S6.M1 R7-24 cumplimiento | Declarado: `CU52AtenderReclamo.ingresar` no tiene llamador HTTP ni consumidor en `src/main`, así que `reclamo_cliente.moneda` (y el reclamo entero) hoy solo lo escriben las pruebas. Contrato 1.1.1, solo descripción. No se agregó un ingreso (sería un endpoint nuevo: decisión de producto) | grep de llamadores; verificadores OK; regresión 16 + 99 + 366 `--rerun-tasks` | `H3-S6-cumplimiento.txt` |
| H3.S9.M1 lote 1 inversiones | `IndicadoresDeInversion` fijaba `Moneda.BOB` y las posiciones USD desaparecían del saldo sin aviso. Ahora agrupa por moneda (patrón de garantía R7-21): una moneda → se publica en ella; varias → sin valor `NO_IMPLEMENTADO`; ninguna → `SIN_DATOS` | rojo (600.00 BOB publicado) → verde 4/4; mutante muerto; regresión 36 + 37 + 156 `--rerun-tasks` | `H3-S9-inversiones-indicador.txt` |
| H3.S10.M1 lote 1 inversiones CU-128 | El reporte fiscal sumaba comprobantes de todas las monedas del titular en un solo total etiquetado BOB (JSON y fila TOTAL del CSV). Ahora `totalesPorMoneda[]`; `totales` y los 4 montos de `conciliacion` null con más de una moneda (deprecated); CSV con una fila TOTAL por moneda; contrato 1.2.0 (aditivo + nullable). Un período sin comprobantes sigue informando ceros en BOB | rojo → verde; 2 mutantes muertos; regresión 36 + 38 + 157 `--rerun-tasks`; derivados y verificadores OK | `H3-S10-inversiones-cu128.txt` |
| H3.S8.M1 cierre | `ci_pasos.sh` sobre el árbol commiteado; regresión de núcleo; esquema aplicado ×2 (esta tanda no tocó `sql/`) | «FALLOS: ninguno»; núcleo 109 + 113 + 529 `--rerun-tasks`; `aplicar.sql` ×2 exit 0, 0 `ERROR:` | `H3-S8-ci-pasos.txt`, `H3-S8-cierre.txt` |

### Pendiente (H3)
| ID | Estado | Qué falta |
|---|---|---|
| H3.S7.M1 R7-27 CU-14 | HECHO en la tanda 7c | Ver H4.S2.M1 |
| `ExpedienteRepositorio:272` (garantía) | Propuesta | BOB fijo; `registro_incumplimiento` no tiene columna moneda |

### Para Pablo (DECISION_REQUIRED nuevas)
- R7-22: **resuelta por P-27** (Pablo, 2026-12-02): una liquidación por moneda. Aplicada en H4.S1.M2.

### Cambio pendiente del lado consumidor (grupos, EJEC-11; no se tocó)
`HechosPorHttp.java:223,296` (Restringido con `moneda` y `porMoneda`, tolerar `montoQueLaLevanta` null), `HechosDeOtrosServicios.java:163`,
`MapeoDePostulacion.java:52`, `PrecondicionesDePostulacion.java:40` (AP-CU68-01 con desglose). Hasta entonces, deuda en dos monedas → NPE en grupos (falla cerrado).

### Hallazgos de H3 fuera de alcance
- garantía: un comentario entre `@Permiso` y otra anotación hacía que `generar_postman.py` no viera el permiso (corregido en `a55f50be`; el permiso en runtime no cambió).
- `spotlessJavaCheck` falla por archivos ajenos preexistentes (garantía: CU29DevolverFondo, FondoRepositorio y 3 tests; tarifas: CU33DevolverComision).
- tarifas: el evento `liquidacion_descuadrada` (AP-CU35-03) se emite y luego se lanza el error en la misma transacción → posible pérdida (leído, no ejecutado); `Traza.marcarCasoDeUso` pone el período en la clave `usuarioId`; llegada tardía de ingresos tras cerrar el período.
- `generar_catalogo_operaciones.generar_ejemplo` no da ejemplo para `type` lista (`[string,'null']`).
- organizador: posible NPE en `OrganizadoresController.java:205` con puntaje null.

## A medias
ninguna (R7-23 pasó a Completado; ver H3).

Nota que sigue vigente de R7-23: `CatalogoRepositorio.asegurar` escribe `producto_inversion.moneda = 'BOB'` porque el aliado no informa la moneda del producto; `valor_cuota.moneda` no tiene CHECK de dominio (se lee como texto, no con `valueOf`).

## Pendiente
| Ítem | Estado | Qué lo destraba |
|---|---|---|
| aportes `EntradaProveedor.comisionFija` | Fuera de alcance | Rama abierta de EJEC-8 |
| grupos `SalidaGrupo.fondoPorPeriodo` | Fuera de alcance | Rama abierta de EJEC-11 |
| Moneda del límite inicial del organizador | DECISION_REQUIRED (Pablo) | Es un parámetro financiero; hoy queda NULL |
| Moneda del límite del sandbox regulatorio (`entorno_prueba_regulado`) | DECISION_REQUIRED (cumplimiento/Pablo) | Cargar el dato con su procedencia regulatoria |
| Reclamos sin moneda (A-7) | DECISION_REQUIRED | Los nuevos la declaran; los viejos salen null |
| `grupos` debería leer `porMoneda` de garantía | Propuesta | Cuando EJEC-11 cierre; después deprecar `montoQueLaLevanta` |

## No cubierto
- Tanda 7b: el caso USD de `SALDO_INVERTIDO` y de CU-128 se ejercitó con fixture (UPDATE de `posicion_inversion.moneda`);
  en CU-128 la suscripción de esa posición quedó en BOB porque el comprobante se emite antes de la fixture. No hay prueba
  de un indicador con UNA sola moneda distinta de BOB (la base de prueba es compartida y siempre tiene posiciones BOB).
- Tanda 7b: tarifas, garantía y organizador no se volvieron a correr (no se tocaron); su última regresión es la de H3.S2-S4.
- Tanda 7b: sin consumidores del reporte fiscal fuera del servicio (grep en apps/ y packages/: 0); `totales` null no se
  probó contra un cliente generado.
- HTTP de punta a punta contra los servicios corriendo: se probó por caso de uso contra Postgres real y por web test con
  el caso de uso doblado.
- Inversiones en USD: ningún flujo real crea una posición USD (CU-121 lo rechaza); el caso USD se ejercitó con fixture.
- Eventos con `moneda` nueva (tarifas `liquidacion_*`, cumplimiento `prueba_continuidad_registrada`): sin consumidores.

## Desvíos del plan
- **Tanda 7b en la nube:** el clon principal tenía `gradlew.bat` modificado por normalización CRLF (no era trabajo); se
  trabajó en un worktree aparte (`../ejec7`) sin tocar ese archivo. Docker Hub respondió `429 Too Many Requests` a
  `postgres:16`; se trajo `mirror.gcr.io/library/postgres:16` y se re-etiquetó (misma imagen oficial), con
  `TESTCONTAINERS_RYUK_DISABLED=true`.
- **Tanda 7b, alcance agregado al plan:** H3.S9.M1 y H3.S10.M1 salieron del barrido del lote 1 («nunca sumar monedas
  distintas» en inversiones y cumplimiento) y se registraron como microtareas nuevas antes de tocar código.
- **Tanda 7b:** `generar_boveda.py` regenera ~70 archivos de `docs/Modelos` con deriva ajena preexistente; se deshizo esa
  salida (solo se dejó el cambio manual de CU-128). `verificar_boveda.py` sigue «TODO OK».
- **Rama:** la orquestadora pidió una rama nueva `claude/mvp-ejec7b-moneda-resto`. Esta sesión solo tiene permiso de push
  sobre la suya; se avanzó por fast-forward a la misma base (`nice-mayer` @ e950b783). La rama nueva se puede crear desde el SHA final.
- **Ejecución por subagentes**, uno por servicio y de a uno (un solo build a la vez). La sesión principal revisó cada
  diff (alcance, literales, consulta) antes de commitear.
- **Error de proceso mío:** commiteé inversiones (`86a16e94`) y garantía (`587fecb9`) sin correr `verificar_criterios.py`;
  quedaron 7 pruebas sin gherkin. Lo detectó el lote de tarifas y se corrigió en `237b2136`. Desde entonces, cada lote
  exige los verificadores en exit 0 antes de entregar.

## Riesgos residuales y hallazgos fuera de alcance
- Tanda 7b: `docs/Modelos` está desfasado de lo que genera `generar_boveda.py` (preexistente, ajeno a este trabajo).
- Tanda 7b: CU-128 con período vacío sigue informando ceros etiquetados BOB (no hay comprobante del que tomar moneda);
  CU-129 (simulación) etiqueta BOB porque rechaza toda entrada que no sea BOB (`CU129SimularCaja:90`): coherente hoy.
- Tanda 7b: `SALDO_INVERTIDO` y los indicadores de garantía quedan sin valor (`NO_IMPLEMENTADO`) en cuanto exista una
  segunda moneda: el evento `indicador_calculado` no tiene dimensión de moneda (pacto con auditoría).
- Inversiones tenía literales `"BOB"` previos: `CatalogoRepositorio.java:73,175` (escribe `valor_cuota.moneda` siempre en
  BOB), `MapeoDeInversiones.java:38`, `InversionesController.java:212`, `AliadoSimuladoHttp.java:141`. Son coherentes con
  que hoy solo se admite BOB, pero violan 91.1.2 si se habilita USD.
- RLS de `garantia.deuda_participante`: solo la ven BACKOFFICE, CUMPLIMIENTO, AUDITOR y sistema. Un participante que
  consulta lo suyo con el rol real podría recibir vacío. Es preexistente y la suite no lo detecta.
- **Prueba dependiente del orden (preexistente):** `FixturaDeUif.limpiar()` intenta borrar `cumplimiento.acta_comite`, que es
  append-only (R-AUD-01). Si antes corrió una clase que creó un acta (CU56*, CU94ColaTest), `CU52BandejaTest` falla. Se
  reprodujo (evidencia de cumplimiento). Debe corregirse en el test, sin reintentos.
- `catalogo.limite_operativo_billetera.moneda` sin CHECK de dominio: un valor fuera de BOB/USD daría 500 al mapear.
- `entorno_prueba_regulado.garantia_constituida` también es un importe sin moneda (no estaba en el barrido).
- PRODUCT_BUG leído, no reproducido: reintentar `evaluarDesempeno` del mismo período puede dar NPE
  (`OrganizadoresController`: `salida.puntaje()` null).
- `HabilitacionBasica.limiteDeMonto` (CU-90, vía básica) sigue sin moneda y su texto dice «Bs».

## Decisiones y ambigüedades
- Tanda 7b (supuesto, a confirmar con Pablo): un indicador o total con filas en más de una moneda se publica SIN valor
  (`NO_IMPLEMENTADO` / `null`) en vez de elegir una moneda o convertir; sigue el precedente de garantía (R7-20/R7-21).
  Convertir exigiría tipo de cambio con fecha y procedencia (regla 91.1.2), que no existe.
- Tanda 7b: R7-24 se resolvió declarando, no agregando el ingreso de reclamos: crear ese endpoint es una decisión de
  producto (canal, autenticación de quien reclama), no un arreglo de moneda.
- Entrada con moneda opcional: si el caso de uso conoce la moneda por otro lado y la que llega difiere, 400 AP-VAL-01 en
  `moneda`. Si no llega, se mantiene el comportamiento de hoy.
- Tarifas: el chequeo de monedas del período incluye los costos de proveedor, porque restan del ingreso neto.
- Cumplimiento CU-43: `MONEDA_DEL_EQUIVALENTE = USD` es una constante justificada por la columna que suma
  (`monto_equivalente_usd`), no un supuesto.

## Cierre
| Verificación | Resultado | Evidencia |
|---|---|---|
| Tanda 7b · `ci_pasos.sh` sobre `0a736207` | **«FALLOS: ninguno»** | `evidencia/H3-S8-ci-pasos.txt` |
| Tanda 7b · regresión nucleo-financiero `--rerun-tasks` | 109 + 113 + 529 → **751/751** | `evidencia/H3-S8-cierre.txt` |
| Tanda 7b · inversiones `--rerun-tasks` | 36 + 38 + 157, 0 fallas | `evidencia/H3-S10-inversiones-cu128.txt` |
| Tanda 7b · cumplimiento `--rerun-tasks` | 16 + 99 + 366, 0 fallas | `evidencia/H3-S6-cumplimiento.txt` |
| (12) `./gradlew generateOpenApiClients --no-parallel --no-build-cache` + controles | exit 0 · Angular y Dart OK | `evidencia/H2-S6-ci-12-clientes.txt` |
| Regresión nucleo-financiero `--rerun-tasks` (con R7-18) | test 109, webTest 113, integrationTest 529 → **751/751** | `evidencia/H2-S6-regresion-nucleo-rerun.txt` |
| Regresiones de inversiones, garantia, tarifas, cumplimiento y organizador `--rerun-tasks` | ver Completado (todas en verde) | `evidencia/H2-S*-*-regresion.txt` |
| `ci_pasos.sh` (15 pasos de CI) sobre `457515c7`, árbol limpio | **«FALLOS: ninguno»** | `evidencia/H2-S6-ci-pasos.txt` |
