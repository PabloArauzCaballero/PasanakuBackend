# Reporte — EJEC1: reembolso con monto no positivo (B-01) y `clave_idempotencia` en tablas de dinero (B-02)

> **AVANCE: 20 / 20 — 100,0 %.**

- Fecha: 2026-12-01 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mvp-ejec1-dinero-idempotencia` (base `dev` @ `da44e755`)
- Peldaño de evidencia alcanzado: `TESTED` en backend (tests dirigidos + regresión de los 5 servicios contra PostgreSQL real, gates de bóveda y deriva en verde). No `VERIFIED`: no se ejercitó el camino HTTP de punta a punta con el servicio levantado ni Kafka real, ni la caída del dependido (regla 98.8.4); ver No cubierto
- Base de datos de las pruebas: PostgreSQL 16 real (Testcontainers `postgres:16` con `sql/aplicar.sql` de esta rama;
  la imagen se bajó de `mirror.gcr.io` porque Docker Hub respondía 429). Esquema aplicado además a mano en un
  `postgres:16` en el puerto 5433 (base de `dev` migrada con esta rama).

## Resumen en una línea por ítem del encargo

| Ítem | Estado real en `dev` | Qué se hizo |
|---|---|---|
| B-01 `-50.00` | Ya resuelto (F1.L1.M01): 400 `AP-VAL-01` | Re-ejecutado en verde; documentado el 400 en `aportes.yaml` |
| B-01 `0.00` | **Hueco**: pasaba el patrón y moría en `ck_reembolso_monto` como 422 genérico `AP-BD-03` | CU-19 lo rechaza con 422 `AP-CU19-02` antes de la base |
| `aportes.reembolso` | Ya resuelto (F1.L1.M09): columna, `uq_reembolso_clave`, CU-19 | Re-ejecutado en verde (serie y 8 hilos) |
| `tarifas.devengo_comision` | Ya resuelto: `NOT NULL` + `uq_devengo_idem` + CU-31 | Re-ejecutado en verde |
| `nucleo_financiero.retencion_saldo` | Sin columna, pero sus 3 escritores son idempotentes aguas arriba | Demostrado con tests, **sin** agregar columna |
| `tarifas.devolucion_comision` | **Faltaba**; el controlador descartaba el `Idempotency-Key` | Columna + `uq_devolucion_comision_clave` + CU-33 + captura (mismo id) |
| `garantia.movimiento_fondo` | **Faltaba**; dedupe solo por `eventoId`: el mismo recargo con otro `eventoId` acreditaba dos veces (rojo reproducido) | Columna + `uq_movimiento_fondo_clave` + clave derivada del hecho + captura |
| `garantia.abono_recuperacion` | Faltaba; **sin escritor** en el código | Columna + `uq_abono_recuperacion_clave` (guarda de esquema) |
| `entregas.deduccion_entrega` | Faltaba; **sin escritor** en el código (A6) | Columna + `uq_deduccion_entrega_clave` (guarda de esquema) |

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
   comisión: dos parciales de Bs 9 sobre un cobro de Bs 18 entran justas y ni un centavo más (`CU33Test.cuadre`).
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

## Riesgos residuales y deuda

- **Columna NULL**: un escritor futuro que no pase la clave no queda protegido por el UNIQUE parcial. Hoy todos los
  escritores existentes la escriben. Pasar a `NOT NULL` exige migrar/etiquetar las filas de semillas (`61_dev`,
  `62_volumen`): trabajo aparte.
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
- **A4** · El reintento de CU-33 responde con `disponibleRestante` de **hoy**, no el de la primera respuesta (mismo
  criterio que CU-19).
- **Decisión** · `retencion_saldo` no lleva columna: sus tres escritores ya son idempotentes por índices únicos aguas
  arriba (`uq_respuesta_idempotente_…`, `uq_retiro_idem`, `uq_bloqueo_oficio`), demostrado con 18 tests.
