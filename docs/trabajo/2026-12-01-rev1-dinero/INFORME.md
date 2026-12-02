# INFORME — REV1: revisión de EJEC1 (B-01 reembolso 0.00 · B-02 `clave_idempotencia`)

> **VEREDICTO GLOBAL: APROBADO CON OBSERVACIONES.** Hallazgos: **Bloqueante 0 · Alta 1 · Media 3 · Baja 5.**
> La Alta (R1-01) es **preexistente** (se reproduce igual en `origin/dev`): no la introdujo EJEC1, pero es una
> fuga de dinero real en un archivo que EJEC1 tocó y su REPORTE la tapa con un "cuadre" solo en serie.

- Fecha: 2026-12-01/02 · Revisora: sesión REV1 · Rama revisada: `claude/mvp-ejec1-dinero-idempotencia` @ `bf9f5616`
  contra `origin/dev` @ `da44e755` · Esta rama: `claude/mvp-rev1-dinero` (solo docs).
- Entorno: PostgreSQL 16 real (imagen `postgres:16` bajada de `mirror.gcr.io`), Testcontainers para las suites,
  y un contenedor propio en `127.0.0.1:5433` (base `pasanaku` = dev + EJEC1 aplicado dos veces; base `solodev` = solo dev).
- Nada de lo afirmado por la ejecutora se aceptó sin reproducirlo. Los tests temporales de esta revisión **no se
  commitearon en producto**: sus fuentes están en `evidencia/*.java.txt`.

## Veredicto por ítem

| Ítem | Veredicto | Evidencia (comando → salida) |
|---|---|---|
| **B-01** CU-19 `0.00` → 422 `AP-CU19-02` antes de la base; `-50.00` → 400 | **PASS** (con "no cubierto": el 422 HTTP de `0.00` no se observó por HTTP) | `regresion-resumen.txt`: `PASS CU19RechazosTest :: rechaza un reembolso de 0.00 con AP-CU19-02 antes de la base, sin escribir nada (B-01)` · `PASS … reembolso de Bs 0.01 … SOLICITADO con Bs 499.99` · `PASS PagosControllerWebTest$SegregacionDelReembolso :: … -50.00 es 400 con el error en el campo monto` |
| **B-02 `tarifas.devolucion_comision`** — idempotencia | **PASS** | `rev1-temporales-resumen.txt`: 8 hilos, misma clave → los 8 devuelven `81d318cd-…` (un solo id), 1 fila, 1 nota. SQL: 8 sesiones `INSERT … ON CONFLICT` → `ids devueltos: 1`, `filas con la clave: 1`; INSERT plano → `23505 … "uq_devolucion_comision_clave"` (`idempotencia-sql.txt`) |
| **B-02 `tarifas.devolucion_comision`** — tope R-TAR-11 bajo concurrencia | **FAIL (preexistente)** → R1-01 | 8 hilos con claves distintas, Bs 18 c/u sobre cobro de Bs 18: `REV1 filas=6 devuelto_centavos=10800 cobrado_centavos=1800`; idéntico en `origin/dev` |
| **B-02 `garantia.movimiento_fondo`** | **PASS** | 8 hilos, 8 `eventoId` del mismo recargo → `[DUPLICADO ×7, ANOTADO ×1]`, saldo 225.00, 1 movimiento; 8 hilos del mismo reverso → `[REVERTIDO ×1, DUPLICADO ×7]`, saldo 200.00, 1 ajuste; contraejemplo de colisión (dos recargos reales de Bs 25 iguales) → ambos `ANOTADO`, saldo 250.00 (`rev1-temporales-resumen.txt`) |
| **B-02 `garantia.abono_recuperacion`** (sin escritor) | **PASS** (solo guarda de base) | `PASS CU29RechazosTest :: rechaza por R-GAR-15 …`; índice presente (`esquema-aplicacion.txt`) |
| **B-02 `entregas.deduccion_entrega`** (sin escritor) | **PASS** (solo guarda de base) | `PASS CU22PozoYMercadoRechazosTest :: rechaza por R-DES-07 …`; índice presente |
| **B-02 `nucleo_financiero.retencion_saldo`** (sin columna, justificado) | **PASS** | `PASS CU13IdempotenciaTest` ×4, `CU11IdempotenciaTest` ×5 incl. concurrencia; la decisión se sostiene: los tres escritores ya son idempotentes aguas arriba |
| `aportes.reembolso` / `tarifas.devengo_comision` (ya resueltos en dev) | **PASS** | `PASS CU19IdempotenciaTest :: concurrencia: ocho envios simultaneos …` · `PASS CU31Test :: reintento …` / `concurrencia …` |
| **Regresión 5 servicios** (serie, Postgres real) | **PASS 1665/1665** | `regresion-resumen.txt`: aportes 363 · tarifas 196 · garantía 182 · nucleo-financiero 733 · entregas 191, todos `BUILD SUCCESSFUL`, 0 FAIL, 0 SKIP |
| **Esquema** (fuente única, generación, aplicación, deriva, roles) | **PASS** con R1-07 (Baja) | `esquema-generacion.txt`: `generar_ddl.py` + `extraer_sql.py` + `catalogo_de_datos.py --escribir` sobre copia limpia → `git status --porcelain` vacío (lo commiteado = lo que genera el modelo); `verificar_boveda` `TODO OK`, `verificar_criterios` exit 0. `esquema-aplicacion.txt`: dev → EJEC1 1.ª y 2.ª aplicación `exit=0`. `deriva.txt`: `DERIVA: 0`; control negativo propio (solo dev) → `DERIVA: 4` (las 4 columnas). `privilegios-rol.txt`: con `svc_garantia`/`svc_tarifas` el `ON CONFLICT DO NOTHING` funciona y `UPDATE` sigue denegado (append-only intacto) |
| **NULL en UNIQUE** (pregunta 5) | **Confirmado el riesgo** → R1-02 | `idempotencia-sql.txt`: 8 inserts simultáneos con clave `NULL` → `filas … con clave NULL: 8` |
| **Contrato OpenAPI** | **PASS** con R1-09 (preexistente) | Cambios solo en `description`/comentarios (`aportes.yaml` agrega 400 sin schema nuevo; `tarifas.yaml` describe R-TAR-18): compatible hacia atrás. Compila en la regresión (`generarApi` en el build) |
| **REPORTE de la ejecutora** | **PASS CON OBSERVACIONES** → R1-04 | Peldaño `TESTED` declarado y sostenible; avance 20/20 primero; "No cubierto" honesto salvo la afirmación de cuadre |
| **Desvíos de alcance** | **JUSTIFICADOS** | `diff-alcance.txt`: 10 archivos fuera del alcance de archivos: 4 `docs/CasosDeUso` + 3 `planes/` (solo citas `R-*` y cifra 194→198, exigidos por `verificar_boveda`/`verificar_criterios`, que dan exit 0) y 3 artefactos generados (`catalogo-datos.json`, `catalogo-de-datos.md`, `metadata_enriquecida.json`) cuya regeneración en copia limpia no deja diff |

## Hallazgos

### R1-01 · **Alta** · preexistente · CU-33 devuelve varias veces la misma comisión con claves distintas en paralelo
- Archivo: `servicios/tarifas/src/main/java/bo/aportaya/tarifas/aplicacion/CU33DevolverComision.java:67` (lee el
  devengo con `devengos.ver`, **sin `FOR UPDATE`**) y `:89` (el tope se calcula sobre una lectura no bloqueada);
  respaldo de base `sql/40_reglas/restricciones.sql:995` (`fn_tar_validar_devolucion`, mismo hueco bajo READ COMMITTED:
  cada transacción no ve las filas sin confirmar de las otras).
- Reproducción: `evidencia/CU33Rev1CarreraTest.java.txt` (copiar a `servicios/tarifas/src/test/java/bo/aportaya/tarifas/`)
  y `./gradlew :servicios:tarifas:integrationTest --tests '*CU33Rev1CarreraTest*'`. Salida:
  ```text
  REV1 filas=6 devuelto_centavos=10800 cobrado_centavos=1800
  FAIL CU33Rev1CarreraTest :: REV1 · carrera: 8 hilos, CLAVES DISTINTAS, Bs 18 cada una sobre un cobro de Bs 18 -> lo devuelto nunca supera lo cobrado
  ```
  En `origin/dev` @ `da44e755` (variante sin clave, `CU33Rev1CarreraTest-variante-dev.java.txt`): **la misma salida**
  (`filas=6 devuelto_centavos=10800`). Preexistente: EJEC1 no lo empeora (su candado es por `(devengo, clave)`), pero
  tampoco lo cierra.
- Impacto: Bs 108 devueltos sobre Bs 18 cobrados (regla 91.2: el tope vive en la base y aquí la base no lo sostiene en
  concurrencia). Un doble clic de dos operadores de soporte, o dos reclamos procedentes procesados a la vez, regala plata.
- Corrección sugerida (trabajo aparte): bloquear el devengo antes de calcular el tope (`devengos.bloquear(dsl, id)`, que
  ya existe con `FOR UPDATE` en `DevengoRepositorio.java:91`), y que `fn_tar_validar_devolucion` haga
  `SELECT … FROM devengo_comision WHERE id = NEW.devengo_id FOR UPDATE` antes de sumar, para que la base serialice aunque
  la app se saltee. Test de regresión: el de esta revisión, con la aserción `filas = 1`, `devuelto = cobrado`.

### R1-02 · **Media** · UNIQUE parcial + columna NULL: un escritor sin clave queda sin protección, sin que nada lo frene
- Archivos: `sql/40_reglas/restricciones.sql:1102, 2891, 2900, 3009` (`WHERE clave_idempotencia IS NOT NULL`) y
  `sql/15_infra/nulabilidad.sql` (las 4 columnas `DROP NOT NULL`).
- Reproducción (`evidencia/idempotencia-sql.txt`): 8 inserts simultáneos en `garantia.movimiento_fondo` con clave `NULL`
  → `filas movimiento_fondo con clave NULL: 8`. Además `CU33DevolverComision` no valida que `claveIdempotencia` venga
  no nula (hoy el controlador siempre la pasa, `ComisionesController.java:177`), y para `abono_recuperacion` y
  `deduccion_entrega` el escritor futuro puede omitirla sin que nada falle.
- Impacto: la regla 91.1.4 ("prohibida una operación de dinero sin `clave_idempotencia`") queda como convención del
  código, no como control de base (91.2.5: "que el código no lo haga no es un control").
- Corrección sugerida: `ALTER TABLE … ADD CONSTRAINT ck_<tabla>_clave CHECK (clave_idempotencia IS NOT NULL) NOT VALID`
  en las 4 tablas (obliga a toda fila nueva y deja las viejas sin validar), ajustando las semillas `61_dev`/`62_volumen`
  para que escriban una clave estable; más adelante `VALIDATE CONSTRAINT`. Y un `Objects.requireNonNull` (o
  `ErrorDeNegocio`) sobre la clave en `CU33DevolverComision`.

### R1-03 · **Media** · La clave de `movimiento_fondo` se deriva en el repositorio genérico y una colisión se traga en silencio
- Archivo: `servicios/garantia/src/main/java/bo/aportaya/garantia/infraestructura/FondoRepositorio.java:78-88`
  (`claveDeMovimiento = tipo|referencia_tipo|referencia_id`, `ON CONFLICT DO NOTHING` → `Optional.empty()`).
- Pregunta (4) — **contraejemplo buscado y NO encontrado para los escritores de hoy**: `aporte_aplicado` lleva una
  `transaccionId` nueva por aporte (`ConsumoDeAportes.java:198`, `UUID.randomUUID()`), el reverso es único por original
  (`uq_reverso_original`, `restricciones.sql:705`) y CU-29 ya era una sola vez por fondo
  (`uq_devolucion_fondo_participante`). Prueba: dos recargos reales iguales (Bs 25, mismo grupo) → ambos `ANOTADO`,
  saldo 250.00 (`rev1-temporales-resumen.txt`).
- Riesgo: el método es público y genérico para los 10 tipos de `ck_movimiento_fondo_tipo`. Un escritor futuro cuya
  `referencia_id` no identifique un único hecho (p. ej. `APORTE_PERIODICO` con `referencia_id` = participante, como
  hacen las semillas — la propia ejecutora lo anota en A3) recibiría `Optional.empty()` en el segundo periodo y, si no
  mira el resultado, perdería un movimiento real sin error.
- Corrección sugerida: que el llamador pase la clave explícita (no derivarla dentro del repositorio), o restringir
  `claveDeMovimiento` a los tipos validados y fallar con excepción en los demás; documentar el contrato en el
  Javadoc de `registrarMovimiento` ("vacío = el hecho ya estaba").

### R1-04 · **Media** · El REPORTE afirma un cuadre más fuerte que su evidencia
- Archivo: `docs/trabajo/2026-12-01-ejec1-dinero-idempotencia/REPORTE.md:70-72`: "dos parciales de Bs 9 sobre un
  cobro de Bs 18 entran justas **y ni un centavo más**". Solo se ejercitó en serie (`CU33Test.cuadre`); en paralelo
  entran Bs 108 (R1-01). Regla 30 / 91.6.3: el cuadre declarado debe decir "en serie" y llevar R1-01 a Riesgos.
- Además: "CU-19 lo rechaza con **422** `AP-CU19-02`" — lo observado es la excepción del caso de uso; el 422 sale por
  lectura del mapeo genérico `ManejadorGlobalDeErrores.java:56-61` (`ErrorDeNegocio` → `unprocessableEntity`), sin un
  web test de `0.00`. Va a "No cubierto".
- Corrección sugerida: corregir esas dos frases en el REPORTE de EJEC1 y sumar R1-01 a sus riesgos residuales.

### R1-05 · **Baja** · El reintento de CU-33 solo compara monto y `autorizadaPor`
- Archivo: `CU33DevolverComision.java:190`. La misma clave con otro `motivo`, `forma`, `detalle` o `reclamoId` devuelve la
  devolución anterior como éxito, sin avisar que el pedido era otro. CU-19 tiene el mismo criterio (preexistente).
- Corrección sugerida: comparar todos los campos del pedido (o un hash del cuerpo guardado con la clave) y responder
  `AP-CU33-01` ante cualquier diferencia.

### R1-06 · **Baja** · preexistente · `autorizadaPor` viene del cuerpo y ahora también discrimina el reintento
- Archivo: `ComisionesController.java:175` (`cuerpo.getAutorizadaPor()`), no `sesion.actual().usuarioId()`. Regla
  90.1.7 (no confiar en campos del cliente). Fuera del alcance de EJEC1; se anota.

### R1-07 · **Baja** · Reversibilidad y bloqueo del índice no declarados
- El cambio es aditivo y compatible hacia atrás (columna NULL + índice parcial: el código viejo inserta sin clave y
  sigue funcionando; verificado con la 1.ª aplicación sobre la base de dev), pero el PLAN/REPORTE de EJEC1 no declara la
  vuelta atrás (`DROP INDEX uq_*_clave; ALTER TABLE … DROP COLUMN clave_idempotencia`) ni el orden de despliegue
  (esquema antes que código: el código nuevo falla contra la base vieja). Los `CREATE UNIQUE INDEX` corren dentro del
  `BEGIN` de `aplicar.sql`, sin `CONCURRENTLY` (patrón del repo; regla 97.3.3), sobre `movimiento_fondo`, que tiene
  tráfico. Corrección: declararlo en el REPORTE.

### R1-08 · **Baja** · Códigos de error sobrecargados
- `CU29DevolverFondo.java:132` usa `AP-CU29-01` ("otro proceso movió el fondo primero: reintentá") para "el fondo ya se
  devolvió": el cliente no puede distinguir reintentable de definitivo. `AP-CU19-02` ya cubría 4 significados y suma un
  quinto (patrón preexistente). Corrección: código propio o `detalle` con motivo estable.

### R1-09 · **Baja** · preexistente · 201 en el código, 200 en el contrato
- `ComisionesController.java:186` responde `201`; `tarifas.yaml` declara solo `200` para `devolverComision` (y el
  reintento también responde 201). Declarado por la ejecutora como preexistente; se confirma.

## Observaciones sin hallazgo

- `garantia.movimiento_fondo` no tiene columna `moneda` (regla 91.1.2): preexistente, la moneda sale del fondo.
- `CU33Test.reintento` cambió de aserción: **no se debilitó**; se agregaron mismo id/nota/flag con la misma clave y se
  conservó el rechazo "excede lo cobrado" con otra clave (revisado en el diff).
- `retencion_saldo` sin columna: decisión aceptada (los 18 tests de sus escritores pasan en la regresión reproducida).

## Evidencia (índice de `evidencia/`)

| Archivo | Qué contiene |
|---|---|
| `diff-alcance.txt` | 56 archivos del diff clasificados EN ALCANCE / DESVÍO |
| `regresion.txt`, `gradle-<servicio>.log`, `regresion-resumen.txt` | Regresión en serie de los 5 servicios y extracto de los dirigidos |
| `intento1-entorno/` | Primer intento: `generateJooq` falló por la clave de la base viva (ENVIRONMENT, no producto); se relanzó con `BD_CLAVE_ADMIN` |
| `esquema-generacion.txt` | Regeneración desde el modelo sin diff + gates de bóveda |
| `esquema-aplicacion.txt` | dev → EJEC1 ×2, columnas e índices |
| `deriva.txt` | `DERIVA: 0` y control negativo `DERIVA: 4` |
| `idempotencia-sql.txt` | 8 sesiones concurrentes por SQL, 23505, NULL ×8 |
| `privilegios-rol.txt` | `ON CONFLICT` con roles `svc_*`, `UPDATE` denegado |
| `rev1-temporales.log`, `rev1-temporales-resumen.txt` | Tests temporales de 8 hilos (garantía, CU-33) y carrera en dev |
| `*.java.txt` | Fuentes de los tests temporales (no commiteados en producto) |

## No cubierto por esta revisión

- Camino HTTP de punta a punta (servicio levantado) de CU-19 `0.00` y de CU-33 con `Idempotency-Key` real.
- Kafka real y caída del dependido (`nucleo-financiero` apagado) para `IngresoAlFondo` (regla 98.8.4).
- Asientos en el mayor: EJEC1 no toca `asiento_contable`; no se verificó el consumo de `tarifas.comision_devuelta` en
  `nucleo-financiero` ante las 6 devoluciones de R1-01 (probablemente 6 asientos, sin verificar).
