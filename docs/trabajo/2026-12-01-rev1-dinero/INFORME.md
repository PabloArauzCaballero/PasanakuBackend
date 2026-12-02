# INFORME — REV1: revisión de EJEC1 (B-01 reembolso 0.00 · B-02 `clave_idempotencia`)

> **CUARTA PASADA (EJEC1 @ `58739ac5`): APROBADO.** No queda nada de severidad Media o superior: R3-02, R3-03 y R3-05
> **cerrados y reproducidos**. CI replicada `FALLOS: ninguno`; regresión `--rerun-tasks` 1714/1714. Quedan: Baja R3-04
> (registrada), R1-08b (registrada), R4-01 (Baja, nueva) y la **decisión P-12** (quién resuelve el descargo), que deja hoy
> `resolverDescargo` sin un rol que pueda usarlo en producción. § Cuarta pasada.
>
> TERCERA VUELTA, ADENDA (EJEC1 @ `2598aa18`): APROBADO CON OBSERVACIONES.** R3-01 **cerrado**: la CI replicada da
> `FALLOS: ninguno` (16/16) y aportes/tarifas/garantía con `--rerun-tasks` dan 775/775. Quedan abiertas: Media 2 (R3-02, R3-03) · Baja 2 (R3-04, R3-05).
>
> TERCERA VUELTA (EJEC1 @ `f87d0c42`): RECHAZADO por R3-01 (la CI quedaba en rojo:
> `verificar_seguridad.py`, 2 fallas introducidas por EJEC1); todo lo demás pasaba con observaciones. R2-01, R2-03 y R2-04
> **cerrados y reproducidos**. Nuevos: Bloqueante 1 · Media 2 · Baja 2. Regresión (`--rerun-tasks`) 1699/1699. § Tercera vuelta.
>
> **SEGUNDA VUELTA (EJEC1 @ `8f47afcd`): APROBADO CON OBSERVACIONES.** R1-01…R1-05 y R1-08 **cerrados y reproducidos**;
> R1-06, R1-07 (declarado) y R1-09 registrados, no corregidos. Nuevos: **Alta 1 (R2-01, preexistente) · Media 1 (R2-02,
> preexistente, fuera del alcance) · Baja 2.** Regresión 1678/1678. Detalle en § Segunda vuelta (al final).
>
> Primera vuelta (EJEC1 @ `bf9f5616`): APROBADO CON OBSERVACIONES · Bloqueante 0 · Alta 1 · Media 3 · Baja 5.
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


---

# Segunda vuelta — EJEC1 @ `8f47afcd` (cambios desde `bf9f5616`)

- Fecha: 2026-12-02 · Cambios revisados: `git diff bf9f5616..8f47afcd` (67 archivos; código en `tarifas` CU-33/CU-31,
  `garantia` CU-25/CU-29/IngresoAlFondo/FondoRepositorio, `restricciones.sql`, semillas `seeders/` → `sql/61_dev`, `sql/62_volumen`).
- Entorno: PostgreSQL 16 en :5433 con cuatro bases: `pasanaku` (dev → 8f47afcd ×2), `semillas` (8f47afcd limpio + semillas ×2),
  `antes` (solo dev + semillas) y `resembrar` (dev sembrado → 8f47afcd re-sembrado). Evidencia en `evidencia2/`.

## Veredicto por ítem

| Ítem | Veredicto | Evidencia |
|---|---|---|
| **R1-01** tope de devolución en concurrencia | **CERRADO · PASS** | Caso de uso con **`svc_tarifas`**, 16 hilos de claves distintas, Bs 18 c/u sobre Bs 18 → `REV2 filas=1 devuelto_centavos=1800`, 15 × «excede lo cobrado» (`rev2-temporales-resumen.txt`). **Sin la app**: 8 sesiones `psql` como `svc_tarifas` con INSERT directo → ANTES (dev) `filas=8 devuelto=84.00 cobrado=10.50`; DESPUÉS `filas=1 devuelto=10.50` y 7 × `R-TAR-11` (`r101-carrera-sql.txt`). Además `CU33TopeConcurrenteTest` PASS 2/2 en la regresión |
| R1-01 · ¿misma clave en ambos lados? | **Sí** | `DevolucionRepositorio.java:45` `"tarifas.devolucion_comision|devengo|" + devengoId` y `restricciones.sql:1003` `'tarifas.devolucion_comision|devengo|' || NEW.devengo_id::text`, ambos `hashtextextended(…, 0)`: hash idéntico `7958445811117624934` (UUID en minúsculas y en mayúsculas casteado) |
| R1-01 · ¿camino de escritura que no lo tome? | **No encontrado** | El único escritor de `devolucion_comision` es `DevolucionRepositorio.registrar` (CU-33, que toma el candado antes de leer); cualquier otro (script, servicio, SQL directo) pasa por `tg_devolucion_maxima` `BEFORE INSERT OR UPDATE`, que lo toma antes de sumar: demostrado con el INSERT directo de arriba |
| **R1-02** clave obligatoria | **CERRADO · PASS** con R2-03 (Baja) | 4 `CHECK … NOT VALID` presentes (`esquema-aplicacion.txt`); fila nueva sin clave con `svc_garantia` → `violates check constraint "ck_movimiento_fondo_clave"`; base limpia: semillas mínimos/dev/volumen ×2 exit 0 → 91 + 13 filas, **0 sin clave**; `VALIDATE` pasa (`semillas.txt`). `EntradaDevolucion` rechaza clave nula (`CU33IdempotenciaTest :: rechaza una devolucion sin clave…` PASS) |
| **R1-03** clave de `movimiento_fondo` | **CERRADO · PASS** | La da el llamador (`IngresoAlFondo.claveDelRecargo/claveDelReverso`, CU-29); null/blanco → `IllegalArgumentException`; `FondoRepositorioTest` PASS 3/3 incl. «misma referencia en dos periodos con claves distintas son DOS movimientos». Mis 8 hilos re-corridos sobre 8f47afcd: recargo `ANOTADO ×1`, reverso `REVERTIDO ×1`, dos recargos reales iguales → ambos `ANOTADO` |
| **R1-04** reporte | **CERRADO · PASS** | Web test `0.00 → 422 AP-CU19-02` PASS (MockMvc, caso de uso mockeado: se declara así); el «cuadre» quedó en el peldaño real |
| **R1-05** reintento campo por campo | **CERRADO · PASS** | `CU33IdempotenciaTest :: rechaza la misma clave con otro motivo, forma, detalle o reclamo` PASS |
| R1-06 / R1-07 / R1-09 | **Registrados, no corregidos** (aceptable: Baja) | R1-07 ahora declarado en su REPORTE § Reversibilidad y despliegue |
| R1-08 | **Parcial** | CU-29 agrega `detalle.motivo = FONDO_YA_DEVUELTO`; `AP-CU19-02` sigue sobrecargado (registrado) |
| **EJ1-N1** barrido FOR UPDATE vs privilegio | **PASS en el alcance** · R2-02 fuera | Barrido **propio** (`evidencia2/barrido_rev1.py`: 16 servicios + `plataforma`, privilegio **y** política RLS de UPDATE, porque con RLS un `FOR UPDATE` sin política devuelve 0 filas sin error): en los 5 servicios → **12 candados, todos OK**, coincide con el de EJEC1; `tarifas` ya no tiene ninguno; `plataforma/Relevo` OK sobre los 15 `evento_dominio`. Funciones de la base con candado de fila (todas las de `pg_proc`, no solo `restricciones.sql`): 7, **todas `security_definer=true`** (`barrido-independiente.txt`) |
| **CU-31** R-TAR-19 | **PASS** | `uq_cargo_comision_cobrado` presente; `CU31RolRealTest` (8 hilos, `svc_tarifas`) → 1 COBRADO, 7 rechazos de negocio; `CU31RechazosTest :: rechaza por R-TAR-19 … aunque se saltee el caso de uso` PASS |
| **CU-25** `resolverDescargo` | **PASS** con R2-04 (Baja) | `CU25RolRealTest` (4 hilos, `svc_garantia`) → 1 transición; además `resolverDescargo` lleva la precondición en el `UPDATE … WHERE estado IN ('PRESENTADO','EN_ANALISIS')` |
| **Esquema** | **PASS** | Copia limpia de 8f47afcd: `generar_ddl`, `extraer_sql` (199 restricciones), `catalogo_de_datos`, `generar_semillas`, `generar_volumen_dev` (con Faker del `requirements-volumen.txt`) → `git status` vacío; `verificar_boveda` `TODO OK`; `verificar_criterios` sin divergencias; deriva `0` y control negativo `4`; dev → 8f47afcd 1.ª y 2.ª aplicación exit 0 (`esquema-*.txt`) |
| **Regresión 5 servicios** | **PASS 1678/1678** | aportes 364 · tarifas 203 · garantía 187 · nucleo-financiero 733 · entregas 191, `BUILD SUCCESSFUL` ×5, 0 FAIL, 0 SKIP (`evidencia2/regresion-resumen.txt`) |

## Hallazgos nuevos

### R2-01 · **Alta** · preexistente · CU-33 devuelve la plata SIN nota de crédito cuando el rol de la sesión no es BACKOFFICE/CUMPLIMIENTO/AUDITOR
- Archivos: `DevolucionRepositorio.java:150` (`facturaDe` lee `tarifas.factura_electronica`), política
  `pol_factura_electronica_titular` = `fn_seg_rol_privilegiado() OR fn_seg_es_sistema()` (solo `app.rol` ∈ BACKOFFICE,
  CUMPLIMIENTO, AUDITOR o sistema; tabla con `FORCE ROW LEVEL SECURITY`), y `CU33DevolverComision.java:~138`
  (`if (factura.isPresent())` emite la nota; si no, sigue sin error).
- Reproducción (`evidencia2/CU33Rev2RolTest.java.txt`, con `SET LOCAL ROLE svc_tarifas`):
  ```text
  REV2 rol=BACKOFFICE          … notaCreditoId=5c37b623-… filas=1 notas=1   PASS
  REV2 rol=RESPONSABLE_RIESGOS … notaCreditoId=null        filas=1 notas=0   FAIL [devolucion de un devengo FACTURADO sin nota de credito (R-TAR-10)]
  ```
- Por qué es Alta: en las semillas el **único** rol con `REVERSO_AUTORIZAR` (el permiso de `@Permiso` en
  `ComisionesController.devolverComision`) es `RESPONSABLE_RIESGOS` (`sql/60_semillas/10-roles-y-permisos.sql:147`), y el
  `app.rol` sale del reclamo `rol` del token (`SesionDeLaPeticion.java:75`, `Datos.java:50`). Con esa configuración, toda
  devolución de una comisión facturada sale con la plata devuelta, `estado = EJECUTADA` y **sin el papel** (R-TAR-10:
  "la plata y el papel van atados"). No da error: lo único visible es `notaCreditoId = null` en la respuesta. La
  correspondencia rol → `app.rol` se leyó en el código; no se probó con un token real.
- Preexistente: `facturaDe`, la política y `fn_seg_rol_privilegiado` no cambian en `origin/dev..8f47afcd` (`rev2-rol-nota-resumen.txt`).
- Corrección sugerida (trabajo aparte): leer la factura como sistema (`fn_seg_es_sistema` vía `Datos` en modo sistema
  para esa lectura) o sumar el rol al predicado de la política. Y que el caso de uso **falle** si el devengo tiene factura y
  no la puede leer, en lugar de seguir: comparar contra un `EXISTS` hecho con privilegio, o exigir la nota cuando el
  devengo figura como facturado. Test: el de esta revisión, con `notas = 1` para todo rol que tenga `REVERSO_AUTORIZAR`.

### R2-02 · **Media** · preexistente · fuera del alcance de EJEC1 · ERP: dos `FOR UPDATE` sin privilegio con el rol real
- `servicios/erp/.../CobranzasRepositorio.java:63` (`erp.cuenta_por_cobrar`) y `ComprasRepositorio.java:181`
  (`erp.factura_proveedor`): `svc_erp` no tiene UPDATE. Reproducido: `SET LOCAL ROLE svc_erp; SELECT … FOR UPDATE` →
  `ERROR: permission denied for table cuenta_por_cobrar` / `factura_proveedor` (`barrido-erp-42501.txt`). En producción
  esas operaciones fallan con 42501 (misma clase que EJ1-N1). Corrección: candado consultivo como en CU-31/CU-25.
- No cubierto del barrido extendido: 16 candados de `auditoria`, `cumplimiento`, `grupos`, `identidad`, `inversiones` y
  `publicidad` cuya tabla la heurística no resolvió (listados en `barrido-independiente.txt`); fuera del alcance de EJEC1.

### R2-03 · **Baja** · `VALIDATE CONSTRAINT` no pasa en un entorno ya sembrado, y `aplicar.sql` deshace el VALIDATE
- Base `resembrar` (sembrada con dev, migrada y re-sembrada con 8f47afcd): las 91 + 13 filas viejas quedan con clave NULL
  (la re-siembra no duplica, bien, pero tampoco completa) y `VALIDATE CONSTRAINT ck_movimiento_fondo_clave` /
  `ck_deduccion_entrega_clave` → `is violated by some row` (`semillas.txt`). Su REPORTE dice «`VALIDATE CONSTRAINT`
  pasaría»: solo es cierto en una base limpia. Además, `restricciones.sql` hace `DROP CONSTRAINT IF EXISTS` + `ADD … NOT VALID`
  en cada aplicación: un `VALIDATE` hecho a mano se pierde en la siguiente. Corrección: migración de datos que asigne clave
  a las filas viejas (p. ej. `'legado|' || id`) antes de contraer, y escribir el `CHECK` sin `NOT VALID` cuando eso esté hecho.

### R2-04 · **Baja** · preexistente · CU-25 `presentarDescargo` no toma el candado del expediente
- `CU25DeclararIncumplimiento.java:156-178`: lee con `ver`, comprueba `descargoDe` y luego inserta. No hay UNIQUE sobre
  `descargo_participante(registro_id)` (solo la PK). Dos presentaciones simultáneas pueden dejar dos descargos
  `PRESENTADO` del mismo expediente. **Por lectura, no reproducido.** Corrección: `expedientes.bloquear` también acá, o
  `UNIQUE (registro_id) WHERE estado <> 'RETIRADO'`.

## No cubierto (segunda vuelta)
- R2-01 con un token real de `RESPONSABLE_RIESGOS` por HTTP (se simuló el `app.rol` en el `ContextoSesion`).
- R2-04 no se reprodujo.
- HTTP de punta a punta, Kafka real y caída de servicios dependientes (igual que en la primera vuelta).


---

# Tercera vuelta — EJEC1 @ `f87d0c42` (cambios desde `8f47afcd`: `8b7fe366`, `574909b3`, `f87d0c42`)

- Fecha: 2026-12-02 · Entorno: PostgreSQL 16 en :5433 (`pasanaku` = dev + semillas → f87d0c42 ×2; `r203` = f87d0c42 limpio + semillas). Evidencia en `evidencia3/`.

## Veredicto por ítem

| Ítem | Veredicto | Evidencia |
|---|---|---|
| **CI replicada** (`ci_pasos.sh` de `origin/claude/mvp-ejec7-importe-con-moneda`, sobre copia limpia de f87d0c42) | **FAIL** → R3-01 | `FALLOS: [6b · verificar_seguridad.py]`; los otros 15 pasos `exit=0` y el árbol queda limpio (`ci_pasos.txt`). En `origin/dev` el mismo script: `0 bloquean … exit=0` (`ci-verificar-seguridad.txt`) |
| **Regresión 5 servicios** `--rerun-tasks` | **PASS 1699/1699** | aportes 378 · tarifas 206 · garantía 191 · nucleo-financiero 733 · entregas 191 (`regresion-resumen.txt`) |
| **R2-01 / B-23** nota de crédito según rol | **CERRADO · PASS** | Mi `CU33Rev2RolTest` (el que daba `notas=0`) sobre f87d0c42: `rol=RESPONSABLE_RIESGOS … notaCreditoId=ff6ba865-… notas=1` PASS 3/3 (`rev3-temporales-resumen.txt`). Suyos: `CU33RolRealTest` 2/2 (con factura → nota; sin factura → `AP-CU33-03` y no escribe) y `ComisionesControllerWebTest :: el rol del token … llega intacto al ContextoSesion` PASS |
| R2-01 · ¿`facturaDe` como sistema abre otras facturas? | **No** | `DevolucionRepositorio.facturaDe` envuelve **una** consulta `WHERE devengo_id = ?` con `fetchOptional` dentro de `Datos.comoSistema` (preexistente en dev, usado ya por `grupos`); el rol vuelve al de la sesión al salir, también ante excepción (`Datos.java:65-89`). Único llamador: CU-33, detrás de `@Permiso("REVERSO_AUTORIZAR")`. `CU32` usa otro `facturaDe` (de `FacturaRepositorio`), sin cambios |
| R2-01 · sin factura → `AP-CU33-03` | **PASS** (decisión pendiente A5) | El chequeo está antes de `registrar` (`CU33DevolverComision.java:104-111`). Cambia la semántica (antes devolvía sin nota): la ejecutora lo registró como **A5, a confirmar con Pablo** |
| **R2-04** `presentarDescargo` con candado | **CERRADO · PASS** | `CU25RolRealTest :: cuatro presentaciones simultaneas … dejan UN descargo` PASS |
| **R2-03** CHECK que no deshace un VALIDATE | **CERRADO · PASS** | `r203-validate.txt`: 4 × `f` → `VALIDATE` → 4 × `t` → re-aplicar `aplicar.sql` exit 0 → **siguen 4 × `t`** |
| R1-08 | **Parcial** (sin cambios desde la 2.ª vuelta) | `AP-CU19-02` sigue sobrecargado; registrado |
| **B-36** el imputado lee su expediente | **PASS** con R3-03 y R3-04 | Con `svc_garantia` y `app.usuario_id = imputado`: ve su expediente; **0** expedientes ajenos; otro usuario ve **0** del imputado; INSERT directo → `new row violates row-level security policy for table "registro_incumplimiento"` (`b36-rls-expediente.txt`). Tests suyos `CU25RolRealTest` 6/6 PASS, incluido `AP-CU25-05` |
| **B-39** lectura de obligaciones | **PASS** con R3-02 y R3-05 | Obligación ajena o inexistente → vacío (404); listado de participación ajena **con** obligaciones → 404; cursor `(vencimiento, id)` sin repetir ni saltar; `fecha_vencimiento` es `NOT NULL`, así que el cursor no pierde filas con NULL; límite 1..60 y cursor incompleto → 400; 401/403 (`regresion-resumen.txt`). El IDOR clásico sobre `{id}` no filtra datos |
| B-39 · ¿quién puede ver las obligaciones de OTRO? | **Nadie** por estas rutas | Solo la persona de la sesión (la pertenencia la afirma `grupos` con el token). Organizador y backoffice reciben 404: si soporte necesita verlas, es una **decisión de negocio** (otra ruta, otro permiso), no un defecto |
| **Esquema** | **PASS** | dev → f87d0c42 1.ª y 2.ª aplicación exit 0; paso 5 de la CI (`generar_ddl` sin diff), 6i (catálogo al día), `contratos` (Postman y catálogo de operaciones sin divergencia) en verde |

## Hallazgos nuevos

### R3-01 · **Bloqueante** · la CI queda en rojo: `verificar_seguridad.py` falla con 2 FALLAS introducidas por EJEC1
```text
FALLA · docs/Seguridad.md dice 194 restricciones y son 199
FALLA · patrones prohibidos: [CU33TopeConcurrenteTest.java:67, CU33IdempotenciaTest.java:98,
        CU21ObligacionesDelParticipanteTest.java:179, CU25RolRealTest.java:90, :265, :266 — SQL concatenado (prohibición 2)]
2 FALLAS · exit=1          (en origin/dev: 0 bloquean, exit=0)
```
- Origen (`git blame`): `7d7fea4c` (1.ª entrega), `ea2be2aa`, `8f47afcd`, `574909b3` y `f87d0c42`. Las 5 restricciones nuevas (198 → 199 desde
  R-TAR-19) no se reflejaron en `docs/Seguridad.md:273`. `CU25RolRealTest.java:265` concatena de verdad un UUID dentro de
  un `set_config(...)`; los demás concatenan literales en varias líneas, pero el gate los rechaza igual.
- **Omisión mía:** en la 1.ª y la 2.ª vuelta no corrí este gate. La falla ya existía en `bf9f5616` y `8f47afcd`, y no la reporté.
- Corrección: actualizar la cifra en `docs/Seguridad.md`, y pasar esas consultas a parámetros ligados (`?` / `DSL.val`) o
  a un solo literal. Re-correr `ci_pasos.sh` hasta `FALLOS: ninguno`.

### R3-02 · **Media** · B-39: el listado responde distinto según exista la participación ajena (oráculo de existencia)
- `PertenenciaDelParticipante.java:57`: si el participante no tiene obligaciones (o no existe), `participanteEsDelUsuario`
  responde `true` (`orElse(true)`) **sin preguntar a `grupos`**, y la web contesta **200 con página vacía**. Lo ajeno **con**
  obligaciones contesta **404**. Reproducido con el rol real (`evidencia3/cu21-rev3-agregado.java.txt`):
  ```text
  REV3 inexistente -> PRESENTE (la web responde 200) items=0
  REV3 ajena SIN obligaciones -> 200 · ajena CON obligaciones -> 404
  ```
  Contradice lo declarado («ajeno/inexistente → 404 sin cuerpo», F1.L1.M07 «sin confirmar que existe»): un 404 confirma
  que ese `participanteId` existe, es de otra persona y tiene obligaciones. No filtra importes, y los ids son UUID (difícil de
  explotar), pero es la respuesta que el requisito prohíbe.
- Corrección: preguntar a `grupos` la pertenencia de la participación aunque no tenga obligaciones (ruta de pertenencia sin
  periodo) y devolver 404 si no es de la sesión; o responder 404 también a la participación propia sin obligaciones. Test:
  los dos de esta revisión.

### R3-03 · **Media** · preexistente · el descargo y su historial no tienen RLS: «no resolverse a sí mismo» vive solo en la app
- `garantia.descargo_participante`, `historial_estado_incumplimiento` y `evidencia_incumplimiento`: `relrowsecurity = f`,
  sin política. Con `svc_garantia` y el contexto del **imputado**: `UPDATE descargo_participante SET estado='ACEPTADO',
  resuelto_por=<imputado>` → `UPDATE 1`, y lee los descargos de **todos** los expedientes (`descargos_visibles_total = 2`)
  (`b36-rls-expediente.txt`). La protección `AP-CU25-05` es un `if` del caso de uso (regla 91.2.5: «que el código no lo haga
  no es un control»; 91.4: debido proceso). B-36 cerró la tabla madre, no las hijas.
- Corrección: RLS en las tres tablas hijas por `registro_id → registro_incumplimiento.usuario_id` (lectura del titular sobre
  su expediente, escritura de resolución solo para privilegiados o sistema), y un `CHECK`/trigger `resuelto_por <> imputado`.

### R3-04 · **Baja** · B-36: la política es por fila y el imputado ve columnas internas del expediente
- Con su contexto, el imputado lee `reportado_por` (**quién lo denunció**, cuando `origen_deteccion = REPORTE_DE_PARTICIPANTE`),
  `responsable_gestion` y `resumen_resolucion` (en la prueba: «NOTA INTERNA: el gestor sospecha fraude…» → visible)
  (`b36-rls-expediente.txt`). Hoy **ningún endpoint** devuelve esas columnas (`grep` en `servicios/garantia`: solo se escriben),
  así que el riesgo es latente: la próxima consulta que haga `SELECT *` bajo el contexto del titular las entrega. Que el
  imputado conozca a su denunciante es además una decisión de negocio (represalias vs. derecho de defensa).
- Corrección: exponer al titular una vista con solo las columnas que necesita para el descargo, o documentar y testear la
  respuesta mínima (regla 90.1.8).

### R3-05 · **Baja** · B-39: el doble de `grupos` cubre el puerto, no la caída real del adaptador
- El doble de `CU21ObligacionesDelParticipanteTest` devuelve `Optional.empty()` para la caída. El adaptador real
  (`HechosDeGruposPorHttp` → `ClienteConCircuito.protegida`, `aportes/.../clientes/ClienteConCircuito.java:106-119`) no tiene
  test en `aportes`. Leyendo el código: red, timeout, circuito abierto y 4xx → vacío → `AP-CU21-07` (bien); **5xx →
  `ErrorDeDominio` → 422 `AP-DOM-01` con el mensaje «El servicio grupos respondio 503…»** (no es `AP-CU21-07`, y nombra el
  servicio interno); un cuerpo ilegible es una `RestClientException` que no se captura → 500. En todos los casos falla
  cerrado (no muestra nada), pero el contrato de error no es estable. **Por lectura, no reproducido.**
- Corrección: test del adaptador contra un servidor simulado (200 / 4xx / 5xx / timeout / cuerpo roto), y mapear todo lo que
  no es 200 a `AP-CU21-07`.

## No cubierto (tercera vuelta)
- R3-05 no se reprodujo con un servidor simulado.
- `grupos` real para la pertenencia de B-39 (la ejecutora lo declara pendiente: regla 65).
- El backfill de `clave_idempotencia` en entornos ya sembrados (A6 de la ejecutora): no ejecutado por mí.
- Igual que antes: HTTP de punta a punta, Kafka y caída de servicios dependientes.


## Adenda de la tercera vuelta — EJEC1 @ `2598aa18` (`11214d92` + `2598aa18` sobre `f87d0c42`)

| Ítem | Veredicto | Evidencia (`evidencia3b/`) |
|---|---|---|
| **R3-01** CI replicada | **CERRADO · PASS** | `ci_pasos.sh` sobre una copia limpia de 2598aa18: los 16 pasos dan `exit=0`, incluido `6b · verificar_seguridad.py`, y `FALLOS: ninguno`; el árbol queda limpio (`ci_pasos.txt`) |
| Cambios | Revisados | Solo tests y `docs/Seguridad.md:273` (194 → 199). Las 6 líneas pasaron a text blocks; el UUID de `CU25RolRealTest` ahora viaja como bind `?`. **La aserción no cambió** (`contains("row-level security")`): no se debilitó. No hay cambios en `src/main`, `sql/`, `nucleo-financiero` ni `entregas` |
| Regresión de los servicios tocados | **PASS 775/775** | `--rerun-tasks`: aportes 378 · tarifas 206 · garantía 191, `BUILD SUCCESSFUL` ×3; los tests reescritos pasan (`regresion-resumen.txt`). nucleo-financiero (733) y entregas (191) no cambian desde f87d0c42: rigen sus 1699/1699 de `evidencia3/` |
| Esquema | PASS | 1.ª y 2.ª aplicación exit 0 (`esquema-aplicacion.txt`) |

Siguen abiertos (sin cambios en esta adenda): **R3-02** (Media, oráculo del listado B-39), **R3-03** (Media,
preexistente, descargo sin RLS), **R3-04** y **R3-05** (Baja), A5 y A6 pendientes de Pablo.


---

# Cuarta pasada — EJEC1 @ `58739ac5` (cambios desde `2598aa18`: `266fd42e`, `ce42a7bf`, `58739ac5`)

- Entorno: PostgreSQL 16 en :5433 (dev + semillas → 58739ac5, aplicado 2 veces con exit 0). Evidencia en `evidencia4/`.
- **Corrección de la tercera vuelta:** `ci_pasos.sh` tiene **15** pasos, no 16 (conté como paso un encabezado que imprime
  `verificar_maqueta.py`). Lo que reporté como «16/16» y «los otros 15» son 15/15 y «los otros 14».

| Ítem | Veredicto | Evidencia |
|---|---|---|
| **CI replicada** | **PASS** | `ci_pasos.sh` sobre una copia limpia de 58739ac5: 15/15 `exit=0`, `FALLOS: ninguno`, árbol limpio (`ci_pasos.txt`) |
| **Regresión 5 servicios** `--rerun-tasks` | **PASS 1714/1714** | aportes 390 · tarifas 206 · garantía 194 · nucleo-financiero 733 · entregas 191 (`regresion-resumen.txt`) |
| **R3-03 / B-45** RLS del descargo, historial y evidencia (R-GAR-16) | **CERRADO · PASS** | Con `svc_garantia` (`r303-descargo-rls.txt`): **mi UPDATE a ACEPTADO de la tercera vuelta → `UPDATE 0`**, el descargo sigue `PRESENTADO`; el imputado lo ve (1) y presenta (INSERT `PRESENTADO` → 1); no puede insertarlo `ACEPTADO` ni escribir el historial (`violates row-level security policy`); otro participante ve 0. **El resolutor legítimo para la RLS (BACKOFFICE) resuelve → `UPDATE 1`**; BACKOFFICE poniendo al imputado como resolutor → `R-GAR-16: el imputado no puede resolver su propio descargo`. Tests suyos `CU25RolRealTest` (R3-03) PASS |
| **R3-02 / B-46** listado estricto | **CERRADO · PASS** | Mis dos tests de la tercera vuelta, re-corridos sin cambios: `inexistente -> VACIO (404)` y `ajena SIN obligaciones -> 404 · ajena CON obligaciones -> 404`, 2/2 PASS (`rev4-r302-resumen.txt`). La propia participación sin obligaciones también da 404: queda declarado en el contrato (`aportes.yaml`) y como R3-02b en su REPORTE |
| **R3-05** adaptador real de `grupos` | **CERRADO · PASS** | `HechosDeGruposPorHttpTest` 9/9 (200, «no es del usuario», 4xx, **5xx → vacío y no `AP-DOM-01`**, **cuerpo roto, vacío o incompleto → vacío**, apagado, lento con timeout, circuito abierto tras 5xx, campos de más). `Respuesta` con `Boolean`: un campo ausente no se completa con `false` |
| R3-04 · R1-08b | **Registrados** (Baja) | Sin cambios de código; constan en su REPORTE |

## Hallazgo nuevo

### R4-01 · **Baja** · el trigger de R-GAR-16 solo frena si su función la posee un rol que saltea la RLS
- `fn_gar_descargo_no_autoresuelto` es `SECURITY DEFINER` y lee `registro_incumplimiento`, que tiene `FORCE ROW LEVEL SECURITY`
  con políticas `TO rol_aplicacion`. En esta base el dueño es `pasanaku` (`rolsuper = t`, `rolbypassrls = t`) y funciona.
  Lo probé con un dueño **sin** superusuario ni BYPASSRLS, en una transacción que se deshace: la lectura devuelve NULL y
  BACKOFFICE registra al imputado como resolutor → **`UPDATE 1`** (`r303-descargo-rls.txt`, final). El repo no fija el dueño
  (`OWNER TO`), así que depende de con qué usuario se ejecute `aplicar.sql` en cada entorno.
- Corrección: fijar `ALTER FUNCTION … OWNER TO` un rol con BYPASSRLS (o darle a ese dueño una política de lectura) y un
  test que afirme `rolbypassrls` del dueño. Mientras tanto la RLS de UPDATE sigue impidiendo que el imputado se resuelva a
  sí mismo; el trigger es la segunda barrera, contra un rol privilegiado.

## Decisión pendiente que hay que mirar (no es un hallazgo de EJEC1)

**P-12 — quién resuelve el descargo.** `resolverDescargo` exige `GRUPO_ADMINISTRAR`, que en las semillas solo tiene
`ORGANIZADOR` (`10-roles-y-permisos.sql:165`). Con `app.rol = ORGANIZADOR`: expediente visible **0**, descargo visible
**0**, `UPDATE` **0** (`r303-descargo-rls.txt` § 3). Los roles que la RLS deja resolver (BACKOFFICE, CUMPLIMIENTO, AUDITOR)
no tienen `GRUPO_ADMINISTRAR`. Así, **en producción ningún rol puede usar `resolverDescargo` de punta a punta**, y un
descargo presentado no se resuelve nunca: eso afecta el debido proceso (regla 91.4). Ya era así antes, porque
`registro_incumplimiento` negaba al organizador, y B-45 lo extiende a las tablas hijas. La ejecutora lo declaró
`DECISION_REQUIRED`. Hay que decidirlo antes de exponer el flujo: dar `INCUMPLIMIENTO_RESOLVER` a un rol privilegiado y
cambiar el `@Permiso`, o abrir la RLS al organizador del grupo.

## No cubierto (cuarta pasada)
- `grupos` real (la pertenencia sigue contra el doble y el adaptador contra un servidor simulado).
- El dueño de las funciones en los entornos reales (R4-01).
- HTTP de punta a punta y Kafka.
