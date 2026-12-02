# PASS — Informe REV-13 — step-up v2 emitido por `identidad` (EJEC-13) · 4.ª pasada (H7) @90d0c019: 0 Alta · 0 Media · 2 Baja

> **4.ª PASADA (H7, @90d0c019): PASS** · Alta 0 · Media 0 · Baja 2 (B8 y B9 siguen abiertos; B6 cerrado en el contrato).
> La excepción sin monto queda cerrada a `(VERIFICAR_CUENTA_DESTINO, aportaya-entregas)` y se reprodujo (sección 8).
>
> **3.ª PASADA (@7d01687a): PASS** · Alta 0 · Media 0 · Baja 3 (B6 sigue abierto, de EJEC-10; B8 y B9 nuevos). B5 y B7
> quedaron cerrados y se reprodujo cada cierre (sección 7).
>
> **2.ª PASADA (@0acace0b): PASS** · Bloqueante 0 · Alta 0 · Media 0 · Baja 3 (+1 nota de contrato para EJEC-10). Los 6
> hallazgos de la 1.ª pasada quedaron cerrados y se reprodujo cada cierre (sección 6).
>
> 1.ª pasada (@50cb13bb): PASS con observaciones · Bloqueante 0 · Alta 0 · Media 2 · Baja 4.

- Fecha: 2026-12-02 · Revisora: REV-13 (solo lectura del código ajeno; este archivo es lo único que escribe)
- Objeto: `origin/claude/mvp-ejec13-stepup-v2` @ `50cb13bb` (más `5276ce54`, que solo agrega una nota al REPORTE).
- Consumidores contra los que se probó: `origin/claude/mvp-ejec10-entregas-stepup` @ `ced6d9ea` (la última de esa rama
  a la fecha), **clases reales** `entregas.infraestructura.EvidenciaDeStepUpJwt` + `EvidenciaStepUpRepositorio` + CU22/CU28,
  y `nucleofinanciero.infraestructura.EvidenciaDeOperadorJwt`. No la copia de EJEC-13.
- Peldaño que esta revisión respalda para EJEC-13: **`TESTED`** en identidad, y **`VERIFIED` del camino entregas a nivel de caso de uso**
  (firmante real de identidad → JWKS por HTTP → verificador real de entregas → `jti` consumido en la tabla real con el rol
  `svc_entregas` y RLS, en PostgreSQL por Testcontainers). **No** `REGRESSION_VERIFIED` del sistema: no se levantaron los
  servicios por HTTP ni se integró la rama de EJEC-10 a la común (ver "No cubierto").

## 1. Qué se reprodujo (no se le creyó al REPORTE)

| # | Qué | Comando | Resultado |
|---|---|---|---|
| R1 | Regresión de identidad | `./gradlew :servicios:identidad:check :servicios:identidad:integrationTest --rerun-tasks --continue` | `BUILD SUCCESSFUL in 4m 11s` · test 172 · webTest 231 · integrationTest 324 · 0 fallos, 0 omitidas. **Coincide** con el REPORTE. |
| R2 | CI de bóveda y contratos | `bash docs/trabajo/2026-12-01-ejec7-importe-con-moneda/evidencia/ci_pasos.sh` | 15 pasos `exit=0`, **`FALLOS: ninguno`**; árbol limpio después. **Coincide.** |
| R3 | Ataque del lado identidad (caso de uso real, emisor real; factor y base como dobles) | `gradlew :servicios:identidad:test --tests "*Rev13AtaqueTest"` | 7/7 sondas ejecutadas; hallazgos M1 y B1–B3 salen de acá |
| R4 | Ataque de la capa web (controlador + contrato OpenAPI reales; caso de uso mockeado) | `gradlew :servicios:identidad:webTest --tests "*Rev13SesionesWebTest"` | 16 cuerpos; hallazgos M1 y B2 |
| R5 | **Contrato contra el consumidor REAL de entregas**, con BD real | (worktree de EJEC-10) `BD_URL_ADMIN=…/pasanaku10 ./gradlew :servicios:entregas:integrationTest --tests "*CU22Rev13IdentidadRealTest"` | `BUILD SUCCESSFUL` · 7/7 PASS |
| R6 | **Contrato contra el verificador REAL de núcleo** | (worktree de EJEC-10) `./gradlew :servicios:nucleo-financiero:test --tests "*EvidenciaRev13IdentidadRealTest"` | 1/1 PASS (la matriz entera en un caso) |
| R7 | Merge de prueba EJEC-13 + EJEC-10 | `git merge-tree --write-tree --name-only 50cb13bb origin/claude/mvp-ejec10-entregas-stepup` | Hay conflictos (planes/05, planes/06, `generar_ddl.py`, `metadata_enriquecida.json`, `catalogo-datos.json`, `nucleo-financiero.yaml`, `columnas_agregadas.sql`), y **ninguno** es un archivo que toque EJEC-13: vienen de que EJEC-10 diverge de la rama común. |

Entorno: contenedor de la sesión, PostgreSQL 16 en `127.0.0.1:5433` (base `pasanaku` con el `sql/aplicar.sql` de EJEC-13 y
base `pasanaku10` con el de EJEC-10, ambos `exit=0`) para `generateJooq`; `dockerd` para Testcontainers. Datos sintéticos
(UUID aleatorios, montos inventados). Las pruebas R3–R6 **no se commitearon** en ninguna rama: el código va en el Anexo A
para que se puedan repetir. Para R5/R6 las clases compiladas de identidad (`50cb13bb`) se pusieron en el classpath de
prueba de entregas y núcleo con un `testImplementation(files(...))` temporal en el worktree; por eso en R6 el
`ArquitecturaTest.ningunImportCruzado` de núcleo falla (efecto del arnés, no del producto), y el worktree se descartó.

### 1.1 Matriz de ataque y resultado

| Ataque pedido | Dónde | Resultado observado | Veredicto |
|---|---|---|---|
| Replay secuencial (mismo `jti`) | R5 `correctoYReplay` | 2.º uso de la evidencia de EMITIR en otra orden → `ErrorDeNegocio`; consumos quedan en 2 | PASS |
| Replay **concurrente** del `jti` contra la tabla real | R5 `replayConcurrenteDelJti` | 8 transacciones simultáneas (`svc_entregas` + contexto RLS) → **1** fila, 1 ganador | PASS |
| Replay concurrente del acto completo | R5 `replayConcurrenteDelActo` | 4 hilos `autorizar` con la misma evidencia → 1 AUTORIZADA, 1 consumo | PASS |
| Verificar el mismo desafío en paralelo (identidad) | R3 `verificarConcurrente` | 16 hilos → **1** evidencia (`ConcurrentHashMap.remove` atómico) | PASS |
| Registro anti-replay transaccional, no `SELECT` previo | lectura + R5 | `INSERT … ON CONFLICT (jti) DO NOTHING` sobre `UNIQUE` (`uq_evidencia_step_up_entrega_jti`), dentro de la transacción del CU; identidad: `uq_evidencia_step_up_consumida_jti` | PASS |
| Evidencia de un usuario usada por otro | R5 `matrizNegativa`, R6 | AP-CU22-14 / `Optional.empty()`, nada consumido | PASS |
| Cambiar recurso / monto (±0.01) / moneda / acto / `aud` | R5, R6 | todos rechazados; la buena sigue valiendo | PASS |
| Payload alterado con firma original (`6000.00`→`1.00`) | R5 `algoritmoYClave` | rechazado | PASS |
| `alg: none` · HS256 usando el JWKS como secreto · mismo `kid` con otra clave RSA | R5 `algoritmoYClave` | los tres rechazados por el `NimbusJwtDecoder.withJwkSetUri` (RS256) | PASS |
| Monto: coma, exponente, signo (`+`, `-`, `-0.00`), 1 y 3 decimales, `.50`, `1.`, 13 dígitos, espacios, `\n` final, dígitos Unicode (fullwidth, árabe), `NaN`, `Infinity`, `0x…` | R3 `formatosDeMonto`, R4 | 20/20 rechazados en dominio; en web 400 `AP-VAL-01` | PASS |
| Ceros a la izquierda `000000000001.50` | R3, R4, R5 | se acepta y **se firma normalizado** (`"1.50"`); entregas real lo acepta contra 6000.00 | PASS (límite) |
| Monto como **número** JSON | R4 | `6000.00` (número) → **201**; `6000` y `1e3` → 400 | ver **B2** |
| Claims parciales (todo-o-nada) | R3 `parcialesTodoONada`, R4 | 1, 4 de 5, y cada uno solo → AP-CU04-12; `monto:null` → 422 | PASS |
| Propósito ≠ ADMIN con atadura | R3, R4 | `RETIRO`, `CAMBIO_CUENTA`, `null`, `admin` → AP-CU04-12 | PASS |
| **Un no-ADMIN (PARTICIPANTE) pidiendo acto de operador** | R3, R4 | **201 y evidencia firmada** `aud=aportaya-entregas, proposito=ADMIN, acto=AUTORIZAR_ENTREGA, sub=participante` | **M1** |
| Mezcla v1/v2 en convivencia | R5, R6, regresión | v1 de identidad rechazada por entregas (con su `aud` y con la de entregas) y por núcleo; v2 rechazada por el gobierno de identidad (`EvidenciaDeStepUpJwtTest.invalidas`, en R1) | PASS |
| Vigencia > 5 min por configuración | R3 `vigencias` | PT5M+1 ms, PT5M+1 ns, PT1H, 0 y −1 s no arrancan; PT1S sí | PASS |
| Evidencia v2 aceptada por endpoints de identidad | R1 (test de EJEC-13) + lectura `EvidenciaDeStepUpJwt.java:78` | `!jwt.hasClaim("acto")` → rechazada; es el único consumidor de evidencia en identidad | PASS |
| PII en logs | lectura del diff | el diff no agrega ninguna línea de log; el único `warn` existente loguea `JwtException.getMessage()` (motivo, sin JWT) | PASS |

## 2. Hallazgos

### M1 (Media) — `identidad` firma evidencia de **operador** para un PARTICIPANTE

- Dónde: `CU04StepUp.abrir` (`servicios/identidad/src/main/java/bo/aportaya/identidad/aplicacion/CU04StepUp.java:86-112`)
  y `SesionesController.abrirDesafioDeStepUp` (`…/web/SesionesController.java:130-145`). El único filtro es el de la
  ruta (participante **o** backoffice: `SesionesStepUpWebTest.otroRolNoAbreElDesafio` solo excluye a ANUNCIANTE).
  `AtaduraDeEvidencia.de` exige `proposito = ADMIN`, pero nadie exige que **quien pide** sea operador.
- Reproducción (R3 `participantePideActoDeOperador`, R4):
  ```text
  REV13 participante ADMIN v2 -> aud=[aportaya-entregas] proposito=ADMIN acto=AUTORIZAR_ENTREGA sub==participante true
  REV13-WEB PARTICIPANTE {<base>,"monto":"6000.00"} -> 201
  ```
- Por qué importa: el contrato §v2 la llama "evidencia de **OPERADOR**" y `identidad` es la autoridad que la firma
  (regla 90.1.2/90.1.4: rol **y** función en el servidor, defensa en profundidad entre servicios, regla 98.6.1). Hoy la
  única barrera es el consumidor. En entregas real esa barrera existe pero cae **por RLS** con un error de base
  (R5 sonda: `DataAccessException … new row violates row-level security policy for table "evidencia_step_up_entrega"`),
  no por una regla de negocio. Es preexistente para v1 `ADMIN`, pero v2 es precisamente la evidencia que autoriza mover
  plata, y EJEC-13 la amplió sin cerrar el hueco. No es Alta porque en entregas (ejercitado) la RLS la frena; en núcleo
  no ejercité el caso de uso con un participante (queda en "No cubierto"), así que la protección de ese lado es
  supuesta, no observada.
- Arreglo sugerido: en `CU04StepUp.abrir`, `proposito = ADMIN` (con o sin atadura) solo para roles de backoffice
  (los mismos que usa el gobierno de identidad), 403 `AP-SEG-01` en otro caso; prueba negativa web + caso de uso.

### M2 (Media) — La colección de humo de identidad quedó con un "caso válido" inválido por construcción

- Dónde: `postman/humo/identidad.humo.postman_collection.json`, ítem `abrirDesafioDeStepUp · 1 · valido` (regenerado por
  `generar_postman.py` a partir del OpenAPI 1.1.0). Cuerpo: `"proposito": "RETIRO"` **más** los cinco campos de atadura y
  `"recurso": "{{recurso}}"` (variable vacía en la colección). El script espera `201`.
- Lo que contesta el servicio a ese cuerpo (R4, mismo cuerpo con recurso válido): `422 AP-CU04-12`; con `recurso` vacío,
  400. O sea que el humo de identidad pasa de verde (antes `{"proposito":"RETIRO"}`) a **rojo determinista** en cuanto se
  corra contra TEST. `ci_pasos.sh` no lo detecta porque solo compara que el generado coincida con lo commiteado.
- Arreglo sugerido: un `example` en `EntradaDesafioDeStepUp` (el generador lo respeta, `scripts/generar_postman.py:133-137`)
  con un cuerpo v1 (`{"proposito":"RETIRO"}`) o v2 coherente (`ADMIN` + atadura), y regenerar.

### B1 (Baja) — `AtaduraDeEvidencia` se puede construir sin validar

- El Javadoc dice "Se construye solo por `de`", pero es un `record` con constructor canónico público y sin constructor
  compacto. R3 `constructorDelRecordSinValidar`:
  ```text
  REV13 record sin validar -> aud=[aportaya-nucleo-financiero] acto=AUTORIZAR_ENTREGA monto=1000 proposito=RETIRO
  ```
  (acto de entregas con audiencia de núcleo, monto sin dos decimales, propósito RETIRO: todo firmado). Hoy solo se llega
  desde código (el controlador usa `de`), por eso Baja. Arreglo: mover las validaciones a un constructor compacto, o
  revalidar en `EmisorDeAcceso.emitirEvidencia`.

### B2 (Baja) — `monto` acepta un **número** JSON aunque el contrato dice `type: string`

- R4: `{"monto": 6000.00}` (número) → **201**; Jackson convierte el token a la cadena `"6000.00"` y pasa el patrón.
  No hay pérdida de precisión en identidad (se toma el texto del token), pero el contrato y la regla 91.1.1 piden cadena;
  un cliente que mande `6000.1` como número recibe 400 y otro que mande `6000.10` recibe 201. Arreglo: desactivar la
  coerción escalar→String para ese DTO (o `MapperFeature.ALLOW_COERCION_OF_SCALARS=false`) y prueba web.

### B3 (Baja, preexistente) — Otro usuario que conoce el `desafioId` lo quema

- `CU04StepUp.verificar` hace `abiertos.remove(desafioId)` **antes** de comparar el dueño. R3:
  `REV13 desafio de A presentado por B -> el duenio YA NO puede verificar: AP-CU04-08`. Requiere adivinar un UUID v4, por
  eso Baja; no es de EJEC-13 pero ahora alcanza a la firma de entregas. Arreglo: `abiertos.remove(id, a)` solo si el
  dueño coincide (`computeIfPresent`).

### B4 (Baja, declarado por EJEC-13 como A1) — Sin rastro en identidad de qué evidencia v2 se emitió

- Regla 90.2.7 / 96.8.3: la emisión de una prueba que autoriza mover plata no deja bitácora en identidad; el rastro existe
  solo del lado consumidor (`evidencia_step_up_entrega` con usuario/entrega/acto). EJEC-13 lo declaró como riesgo y
  ambigüedad A1 con a quién confirmar; lo dejo registrado como Baja para que no se pierda.

### Notas para EJEC-10 (no cuentan para este veredicto)

- N1: con un contexto PARTICIPANTE, `CU22LiquidarEntrega.autorizar` termina en `DataAccessException` (violación de RLS) y
  no en un `ErrorDeNegocio`/403: el control existe, pero el error llega como 500 si la ruta no lo filtra antes.
- N2: la recomendación de EJEC-13 de fijar la audiencia de entregas como constante (hoy `aportaya.step-up.audiencia`)
  la comparto: una mala configuración igual a la de núcleo reabriría el reuso entre los dos servicios.

## 3. Verificación de afirmaciones del REPORTE de EJEC-13

| Afirmación | Estado |
|---|---|
| AVANCE 10/10, regresión 172/231/324 | Reproducido (R1) |
| `ci_pasos` FALLOS: ninguno | Reproducido (R2) |
| Matriz de contrato verde contra la copia | La copia (`VerificadoresDeReferencia`) es fiel al código de `ced6d9ea` (comparada línea a línea) y **además** la matriz pasa contra las clases reales (R5/R6). |
| "Solo `ADMIN`" | Cierto para el **propósito**; falso si se lee como rol de quien pide (M1). |
| "La evidencia nunca se loguea" | Cierto en el diff. |
| Desvíos (reformateo de `CU135QuitarPermisoRolRealTest`, generados) | Comprobados: solo formato y salidas de generadores; `ci_pasos` confirma que no divergen. |
| Peldaño `TESTED` | Correcto y honesto. Con R5 el camino entregas sube a `VERIFIED` a nivel caso de uso, no de servicio desplegado. |

## 4. No cubierto

- Servicios **levantados** (identidad, entregas, núcleo) hablando por HTTP con su `JwtDecoder` de Spring (con
  `ValidadorDeRevocacion`); el JWKS sí se sirvió por HTTP, pero desde un servidor de prueba.
- Núcleo a nivel de caso de uso (CU-11 aprobación con su tabla `evidencia_mfa_consumida`): solo el verificador real.
- Integración de las dos ramas en la común (R7 muestra conflictos ajenos a EJEC-13 que alguien tiene que resolver).
- Front/portal de backoffice (todavía no manda los campos v2).
- Desafíos en memoria con más de una réplica (riesgo heredado, declarado por EJEC-13).
- Colección de humo corrida contra TEST (M2 se dedujo de su cuerpo + R4, no se corrió Newman).

## 5. Procesos y estado al cerrar

- PostgreSQL 16 en 5433 (bases `pasanaku` y `pasanaku10`) y `dockerd`: se detienen al cerrar la sesión.
- Worktree `/tmp/claude-0/ejec10` (rama de EJEC-10 con las pruebas temporales): eliminado; la rama de EJEC-10 no se tocó.
- Rama `claude/mvp-ejec13-stepup-v2`: solo se agrega este archivo.

## Anexo A — pruebas de la revisora (no commiteadas)

<details><summary>Fragmentos clave (código completo en el historial de la sesión de REV-13)</summary>

```java
// identidad · Rev13AtaqueTest (test, @Timeout(120)): CU04StepUp real + EmisorDeAcceso real; factor y Datos mockeados.
var ctx = ContextoSesion.de(a, "PARTICIPANTE", traza);
var d = stepUp.abrir("ADMIN", AtaduraDeEvidencia.de("ADMIN","aportaya-entregas","AUTORIZAR_ENTREGA", E, "6000.00","BOB"), ctx);
stepUp.verificar(d.id(), "123456", ctx);              // -> evidencia firmada (M1)
// 16 hilos verificar(d.id()) -> exactamente 1 evidencia
// new AtaduraDeEvidencia("aportaya-nucleo-financiero","AUTORIZAR_ENTREGA", r, new BigDecimal("1E+3"), BOB) -> firmada (B1)

// entregas · CU22Rev13IdentidadRealTest extends BaseDeStepUp (integrationTest, PostgreSQL real, rol svc_entregas)
identidad = new EmisorDeAcceso("", "");                // firmante REAL de identidad @50cb13bb
// JWKS de identidad servido por com.sun.net.httpserver; NimbusJwtDecoder.withJwkSetUri(uri)
var validador = new EvidenciaDeStepUpJwt(decodificador, "aportaya-entregas");          // REAL de EJEC-10
var exigida = new ExigenciaDeStepUp(validador, new EvidenciaStepUpRepositorio(), "2020-01-01T00:00:00Z");
// replay concurrente: 8 x comoServicio(() -> datos.conContexto(op, d -> repo.consumir(d, jti, ...))) -> 1 true, 1 fila
// alg none (PlainJWT), HS256 con el JWKS como secreto, mismo kid con otra RSA, payload alterado -> AP-CU22-14

// nucleo · EvidenciaRev13IdentidadRealTest: EvidenciaDeOperadorJwt REAL con el JWKS de identidad por HTTP.
```
</details>

## Nota sobre el candado `blocker_gate.py` (regla 65)

Al cerrar el turno el candado sigue avisando: hay 15 microtareas `EN CURSO` en
`docs/trabajo/2026-12-01-mvp-ciclo-central/PLAN.md` (H2.S1.M1, M3, M5, M6, M7, M9, M10, M11, M13, M16 y 5 más).
Ese plan es de la **orquestadora**. Esta revisión es de solo lectura y no le corresponde ni editarlo ni decidir si esas
microtareas se cierran contra un doble o quedan como `DECISION_REQUIRED`. No se usó `PASANAKU_BLOCKER_GATE_OFF`.
El aviso es el mismo que registró EJEC-13 en su REPORTE (commit `5276ce54`). Para que el candado deje cerrar, la
orquestadora tiene que poner al día su plan.


---

## 6. Segunda pasada — `claude/mvp-ejec13-stepup-v2` @ `0acace0b` (incluye `4a36dd74`)

Pedido de la orquestadora: reproducir cada cierre; ejercitar de punta a punta el salto outbox → auditoría → bitácora;
comprobar que el evento no lleva PII ni token, que una configuración faltante hace fallar el arranque y que el arreglo de
CU01 no debilita la aserción; revisar `ANULAR_DESEMBOLSO` y la lista de actos; `ci_pasos` y regresión con `--rerun-tasks`.
Consumidores: `origin/claude/mvp-ejec10-entregas-stepup` @ `4f630e5b` (la cabeza a la fecha). Sus verificadores
(`EvidenciaDeStepUpJwt` de entregas y `EvidenciaDeOperadorJwt` de núcleo) **no cambiaron** desde `ced6d9ea`:
`git diff ced6d9ea 4f630e5b --stat` sobre los dos archivos sale vacío.

### 6.1 Reproducido

| # | Qué | Comando | Resultado |
|---|---|---|---|
| P1 | Regresión de identidad | `./gradlew :servicios:identidad:check :servicios:identidad:integrationTest --rerun-tasks --continue` | `BUILD SUCCESSFUL in 3m 5s` · test 187 · webTest 234 · integrationTest 327 · barrido 3 · 0 fallos. **Coincide** con el REPORTE (H5.S1.M4). |
| P2 | `ci_pasos.sh` sobre el árbol @0acace0b | `bash docs/trabajo/2026-12-01-ejec7-importe-con-moneda/evidencia/ci_pasos.sh` | 15 × `exit=0`, **`FALLOS: ninguno`**, árbol limpio |
| P3 | Sondas de dominio | `gradlew :servicios:identidad:test --tests "*Rev13Pasada2Test"` | 4/4 (B1, B3, matriz de gobierno, fecha de corte) |
| P4 | Sonda web con el módulo de monto estricto real | `gradlew :servicios:identidad:webTest --tests "*Rev13Pasada2WebTest"` | 13 cuerpos (abajo) |
| P5 | **Punta a punta del rastro** | `gradlew :servicios:identidad:integrationTest --tests "*CU04Rev13RastroE2ETest"` (clases de auditoría en el classpath, temporal) | PASS (abajo) |
| P6 | **Ventana de `ANULAR_DESEMBOLSO`** contra entregas real | (worktree de EJEC-10 @4f630e5b) `./gradlew :servicios:entregas:integrationTest --tests "*CU28Rev13VentanaAnulacionTest"` | `BUILD SUCCESSFUL`; se reproduce (ver B6) |
| P7 | Merge de prueba con EJEC-10 @4f630e5b | `git merge-tree --write-tree --name-only HEAD origin/claude/mvp-ejec10-entregas-stepup` | 10 conflictos, **ninguno** en un archivo que haya tocado EJEC-13 (`git diff --name-only af395159 HEAD` no incluye ninguno) |

### 6.2 Cierres de la 1.ª pasada

| Hallazgo | Cierre declarado | Reproducción | Veredicto |
|---|---|---|---|
| M1 participante con evidencia de operador | 403 en el controlador si `proposito=ADMIN` y el rol no es `BACKOFFICE` (`SesionesController.java:137-141`) | P4: `PARTICIPANTE` con atadura de entregas → **403 AP-SEG-01**; `PARTICIPANTE {"proposito":"ADMIN"}` (v1) → **403**; `PARTICIPANTE {"proposito":"RETIRO"}` → 201 (lo suyo sigue andando). El test de EJEC-13 `participanteNoPideNingunActo` (24 actos) corre en P1. | CERRADO |
| M2 humo inválido | `example` en el contrato; humo regenerado | `postman/humo/identidad.humo…json` «1 · valido» = `{"proposito":"RETIRO"}` → 201 en P4; «2 · limite» acepta `[201,400,403,404,409,422]` y su cuerpo da 422. `ci_pasos` confirma que el generado coincide. | CERRADO |
| B1 record sin validar | invariantes en el constructor compacto | P3: **11/11** records incoherentes no se construyen (exponente, signo, 1 decimal, sin recurso, audiencia cruzada, acto de gobierno con monto, alta con recurso, acto de gobierno sin recurso, acto de dinero con audiencia de identidad, audiencia nula) | CERRADO |
| B2 monto como número | `ModuloDeMontoEstricto` (mixin solo para `EntradaDesafioDeStepUp.monto`) | P4: número, booleano, objeto y arreglo → **400 AP-VAL-02**; cadena → 201. En contexto real lo cubre `ArranqueEntradaMalFormadaTest.montoNumericoEnElContextoReal` (P1). | CERRADO |
| B3 tercero quema el desafío | `get` + `remove(id, a)` solo si es el dueño | P3: B presenta el desafío de A → rechazo; **A verifica después**; un 2.º intento de A → rechazo (un solo uso) | CERRADO |
| B4 sin rastro de emisión | evento `identidad.usuario_interno_step_up_emitido` por outbox, en la transacción de `verificar` | P5 de punta a punta (abajo) | CERRADO, con la observación B5 |

### 6.3 Punta a punta del rastro (P5)

Cadena ejercitada, todo real salvo el factor TOTP y la lectura del factor activo (dobles declarados):
`CU04StepUp.verificar` con `SET LOCAL ROLE svc_identidad` → fila en `identidad.evento_dominio` → `Relevo("identidad")`
real → **Kafka real** (Testcontainers) → suscripción con el **`PATRON` real** de `ConsumidorDeCambiosDeAccesoKafka` (lo leí
por reflexión, no lo copié) → `alRecibir` real → `RegistroDeCambiosDeAcceso` real con `SET LOCAL ROLE svc_auditoria` →
`comun.bitacora_evento`.

```text
REV13-E2E 1 outbox: evento=486ca1cf-…
REV13-E2E 2 relevo: estado=PUBLICADO
REV13-E2E 3 kafka: tema=aportaya.identidad.usuario_interno_step_up_emitido clave=agregado ok
REV13-E2E 3 carga={"jti": "89e0…", "acto": "ANULAR_DESEMBOLSO", "accion": "STEP_UP_EMITIDO", "motivo": "", "origen": "PANEL_ADMIN",
  "actorId": "<uuid>", "version": "1", "actorRol": "BACKOFFICE", "contrato": "v2", "expiraEn": "…", "audiencia": "aportaya-entregas",
  "desafioId": "<uuid>", "recursoId": "<uuid>", "afectadoId": "<uuid>", "ocurridoEn": "…"}
REV13-E2E 4 bitacora: filas=1 entidad=usuario_interno accion=ACTUALIZACION actor==operador true origen=PANEL_ADMIN
```

- Sin PII ni token: la carga lleva solo identificadores (UUID), el rol, el acto y la audiencia. La prueba aserta que ni el
  mensaje de Kafka ni `valor_nuevo` contienen el JWT, `"monto"`, `"moneda"`, `6000.00` ni `BOB`. El `jti` no es un
  secreto: sin el JWT firmado no sirve para nada.
- Idempotencia del consumidor: el mismo registro de Kafka entregado **dos veces** deja **1** fila.
- Lo que no se ejercitó: el `@KafkaListener` levantado por Spring (se llamó `alRecibir` con el registro leído del broker
  real) y el relevo corriendo como `svc_identidad` (corrió con la conexión dueña del contenedor, como en
  `OutboxE2ETest`).

### 6.4 Fecha de corte de la v1: una configuración **faltante** no hace fallar el arranque

- `application.yml:78`: `v1-hasta: ${IDENTIDAD_STEP_UP_V1_HASTA:2026-12-15T00:00:00Z}`. P3 resuelve ese placeholder con el
  `Environment` de Spring:
  ```text
  REV13-P2 config: sin variable -> '2026-12-15T00:00:00Z' (arranca); variable vacia -> '' (no arranca)
  ```
  Constructor (`EvidenciaDeStepUpJwt`): `null`, `""`, `"  "`, sin zona (`2026-12-15T00:00:00`), solo fecha y texto
  ilegible → `IllegalStateException` (P3).
- Entonces lo que pidió verificar la orquestadora ("config faltante → no arranca") **no se cumple**: si falta la
  variable, el servicio arranca con 2026-12-15. Ver **B7**.

### 6.5 CU01 — el arreglo no debilita la aserción

- El cambio es solo el **dato de entrada**: la clave `"clave-fuerte-2026"` pasa a `"clave-fuerte-sin-cifras"`
  (`CU01VerificacionCorreoTest.java:182-187`). No se tocó ninguna aserción ni `PoliticaDeClave`.
- La causa cierra con el código: `PoliticaDeClave.java:41` rechaza la clave que contiene los 4 últimos caracteres del
  teléfono o del documento. Los dos salen de dígitos de un sufijo aleatorio (`Integer.toUnsignedString(sufijo.hashCode())`).
  Una clave sin cifras no puede contener 4 dígitos, así que el choque ya no puede pasar. CU01 corre en P1 en verde.

### 6.6 `ANULAR_DESEMBOLSO` y la lista de actos

- Identidad firma `ANULAR_DESEMBOLSO` solo con `aud=aportaya-entregas`; para `aportaya-identidad` → 422 AP-CU04-12 (P4).
  La lista de actos de dinero de identidad coincide con `ExigenciaDeStepUp.Acto` de entregas @4f630e5b (`AUTORIZAR_ENTREGA`,
  `EMITIR_DESEMBOLSO`, `ANULAR_DESEMBOLSO`) y con `StepUpDeAprobacion` de núcleo (`APROBAR_RETIRO`/`RECHAZAR_RETIRO`).
- `ActosDeDineroDeLosConsumidoresTest` compara contra una lista **copiada** en `VerificadoresDeReferencia` y no contra
  los enums reales: si EJEC-10 agrega un acto, la prueba sigue verde hasta que alguien actualice la copia. Es una
  limitación declarada (no puede depender del módulo ajeno); hoy los dos lados coinciden, lo verifiqué a mano.
- **Pregunta de la orquestadora (orden A vs. orden B):** se reproduce. Ver **B6**.

### 6.7 Hallazgos de la 2.ª pasada

#### B5 (Baja) — En la bitácora, la emisión queda como `ACTUALIZACION` de `usuario_interno`

- `ConsumidorDeCambiosDeAccesoKafka.accionDe` clasifica `usuario_interno_step_up_emitido` como `ACTUALIZACION`. Leyendo
  `comun.bitacora_evento` filtrado por acción, parece que se modificó el operador, cuando lo que pasó fue que pidió una
  prueba de MFA. El dato correcto está, pero dentro de `valor_nuevo.carga.accion = STEP_UP_EMITIDO`. Además
  `entidad_id` es el **usuario** del operador (`agregado = ctx.usuarioId()`), igual que en los otros `usuario_interno_*`.
  Arreglo sugerido: una acción de catálogo propia, decidida por
  el dueño de auditoría.

#### B6 (Baja · contrato de EJEC-10) — La evidencia de `ANULAR_DESEMBOLSO` sirve para otra orden de la misma entrega

- El contrato ata la anulación a la **entrega** y al **monto de la orden**, no a la orden (`step-up-jwt.md:74`;
  `CU28AnularOrden.java:95-102` pasa `orden.entregaId()` y `orden.monto()`). Identidad firma lo que el contrato dice.
- P6, contra entregas real, con firmante de identidad real, base real y rol `svc_entregas`:
  ```text
  REV13-VENTANA A=CANCELADA                     # A la anuló P con su propia evidencia
  REV13-VENTANA B CANCELADA con la evidencia pedida para A · B=CANCELADA
  ```
  El escenario: O pide la evidencia para anular A y no la usa. P anula A. La cuenta se vuelve a verificar, se emite B
  (misma entrega, mismo neto) y B queda RETENIDA. O anula B con la evidencia que pidió para A, sin un segundo factor
  nuevo.
- Por qué es Baja:
  - El índice `uq_orden_desembolso_viva_por_entrega` impide dos órdenes vivas de la misma entrega, así que A y B nunca
    están RETENIDAS a la vez.
  - La ventana es la vigencia de la evidencia (≤ 5 min) y el `jti` es de un solo uso.
  - Anular no mueve plata: es la acción protectora, y la entrega queda libre para emitir de nuevo.
  - O pasó un MFA para anular una orden de **esa** entrega por **ese** monto.
- Arreglo (decisión del dueño del contrato, EJEC-10): `recurso` = el id de la **orden** para `ANULAR_DESEMBOLSO`, o un
  claim `orden` adicional. Identidad no necesita cambiar nada más que la tabla de actos si se hace.

#### B7 (Baja) — "Fecha de corte obligatoria" no es lo que hace la configuración

- El Javadoc de `EvidenciaDeStepUpJwt` dice que la fecha es "obligatoria y validada al arrancar". El runbook dice
  "Vacía, sin zona o ilegible: identidad no arranca". Pero con la variable **ausente** el placeholder cae en
  `2026-12-15T00:00:00Z` (§6.4) y el servicio arranca.
- No es un secreto, así que la regla 90.3.4 no aplica literalmente. El valor efectivo además se loguea en INFO, por lo
  que no es silencioso.
- Riesgo: un entorno sin la variable usa una fecha de repositorio que solo Pablo debería fijar (P-18). Y como no hay tope
  en el código, una fecha lejana (`2099-…`) deja la v1 viva sin límite. Eso último es una decisión registrada, no un
  defecto.
- Arreglo: o se quita el valor por omisión (`${IDENTIDAD_STEP_UP_V1_HASTA}`) para que falte = no arranca, o se corrige el
  texto del Javadoc y del runbook para decir que hay un valor de partida.

### 6.8 No cubierto (2.ª pasada)

- El `@KafkaListener` de auditoría arrancado por Spring, y el relevo con el rol `svc_identidad` (§6.3).
- Arranque real del proceso de identidad sin la variable (se demostró con la resolución del placeholder y el
  constructor, no levantando el `bootJar`).
- Núcleo a nivel de caso de uso, servicios levantados por HTTP y portal de backoffice (igual que en la 1.ª pasada).
- La ventana B6 con el doble del proveedor de pagos de EJEC-10 (`PROVEEDOR_QUE_NO_SE_LLAMA`): la anulación de una orden
  que ya llegó al proveedor (`ANULACION_PENDIENTE`) no se probó.

### 6.9 Estado al cerrar

- Pruebas temporales de la revisora: no commiteadas. Se borraron del árbol, se restauró `servicios/identidad/build.gradle.kts`
  y se eliminó el worktree de EJEC-10. `git status` quedó limpio antes de este commit.
- PostgreSQL (5433) y `dockerd`: se detienen al cerrar.

## 7. Tercera pasada — `claude/mvp-ejec13-stepup-v2` @ `7d01687a`

Objeto: lo nuevo desde la 2.ª pasada (`git diff 0acace0b 7d01687a`): **B5** (`ConsumidorDeCambiosDeAccesoKafka.accionDe`
clasifica `*_step_up_emitido` como `INICIO_SESION`) y **B7** (`application.yml:78` pasa a `${IDENTIDAD_STEP_UP_V1_HASTA}`
sin valor por omisión; compose de Coolify, `generar_compose.py`, Javadoc, runbook y `despliegue/TEST.md`). En el código
de producción de identidad lo único que cambió fuera de `application.yml` es el Javadoc de `EvidenciaDeStepUpJwt`; el
contrato aud+acto+recurso+monto, el replay (`jti` UNIQUE), la vigencia y la matriz de autorización negativa no se
tocaron desde `0acace0b` y quedan cubiertos por la regresión re-corrida (P8).

Entorno de la revisora (sesión de nube): PostgreSQL 16 en `127.0.0.1:5433` (`sql/aplicar.sql` exit 0), `dockerd` para
Testcontainers, worktree limpio en `7d01687a`. Datos sintéticos; ningún dato de persona.

### 7.1 Reproducido

| # | Qué | Comando | Resultado |
|---|---|---|---|
| P8 | Regresión de identidad + unitarios de auditoría | `./gradlew --no-daemon :servicios:identidad:check :servicios:identidad:integrationTest :servicios:auditoria:test --rerun-tasks --continue` | `BUILD SUCCESSFUL in 4m 11s` · identidad test 187 · webTest 234 · integrationTest 329 · barrido 3 · auditoría test 66 · **0 fallos, 0 skipped**. Coincide con el REPORTE (H6.S3.M1). |
| P9 | `ci_pasos.sh` sobre el árbol @7d01687a | `bash docs/trabajo/2026-12-01-ejec7-importe-con-moneda/evidencia/ci_pasos.sh` | 15 × `exit=0`, **`FALLOS: ninguno`**; `git status` limpio después (incluye `6h · limites Compose`: el compose de Coolify regenerado coincide) |
| P10 | B7 — `ArranqueSinV1HastaTest` | incluido en P8 | 2/2: sin la variable → no levanta, causa raíz nombra la variable; control con la variable → levanta |
| P11 | **Mutación de B7**: se volvió a poner `${IDENTIDAD_STEP_UP_V1_HASTA:2026-12-15T00:00:00Z}` (temporal, revertido) | `./gradlew :servicios:identidad:integrationTest --tests "*ArranqueSinV1HastaTest"` | `2 tests completed, 1 failed` — `Expecting value to be false but was true` (`ArranqueSinV1HastaTest.java:33`). **La prueba detecta la regresión**; no es decorativa. Árbol restaurado (`git status` limpio). |
| P12 | B5 — clasificación | incluido en P8 (`ConsumidorDeCambiosDeAccesoTest` 8/8, `emisionDeStepUp`) | `INICIO_SESION`, entidad `usuario_interno`, `carga.accion=STEP_UP_EMITIDO`; vecinos `_actualizado`→ACTUALIZACION y `_suspendido`→CAMBIO_ESTADO sin cambio |
| P13 | B5 — el valor entra en la tabla real | `psql` (BEGIN … ROLLBACK): `INSERT INTO comun.bitacora_evento (…, accion='INICIO_SESION', origen='PANEL_ADMIN', entidad='usuario_interno' …)` | `INSERT 0 1` → `ROLLBACK`. `ck_bitacora_evento_accion` (`sql/10_tablas/09_auditoria_reportes/bitacora_evento.sql:30`) lo acepta. |
| P14 | B7 en compose: ¿qué ve identidad si la variable falta en Coolify? | `env -u IDENTIDAD_STEP_UP_V1_HASTA docker compose -f c.yml config` con la misma línea que `docker-compose.coolify.yml:450` | `The "IDENTIDAD_STEP_UP_V1_HASTA" variable is not set. Defaulting to a blank string.` → `IDENTIDAD_STEP_UP_V1_HASTA: ""`. Identidad recibe **vacía**, no ausente (ver B8). |

### 7.2 Cierres de la 2.ª pasada

| Hallazgo | Cierre declarado | Reproducción | Veredicto |
|---|---|---|---|
| B5 emisión como `ACTUALIZACION` | `accionDe`: `*_step_up_emitido` → `INICIO_SESION` (`ConsumidorDeCambiosDeAccesoKafka.java:141-143`) | P12 + P13. `INICIO_SESION` no lo escribe hoy ningún otro productor (`grep -rn INICIO_SESION` en `servicios/`: solo este consumidor), así que no se mezcla con inicios de sesión reales. | CERRADO. La elección de `INICIO_SESION` frente a una acción nueva sigue siendo una ambigüedad **declarada** por EJEC-13 (confirmar con el dueño de auditoría); no se cuenta como hallazgo. |
| B7 fecha "obligatoria" con valor por omisión | `application.yml:78` sin omisión; compose de Coolify la declara; dev en `DE_DESARROLLO` | P10 + P11 + P14: falta → el servicio no arranca, por el placeholder (proceso suelto) o por el constructor (`EvidenciaDeStepUpJwt.java:77-80`, vacía bajo compose). Falla cerrado en los dos caminos. | CERRADO, con la observación B8 sobre el texto |
| B6 evidencia de `ANULAR_DESEMBOLSO` reusable para otra orden de la misma entrega | no se tocó (EJEC-13 lo excluye: contrato de EJEC-10) | sin cambios en `servicios/entregas` ni en la tabla de actos | **ABIERTO**, sigue Baja, dueño EJEC-10 |

`H6.S2.M2` DESCARTADO ("tercer bajo que no sea B6"): coincido con la lectura de EJEC-13; la 2.ª pasada tenía exactamente
B5, B6 y B7.

### 7.3 Hallazgos de la 3.ª pasada

#### B8 (Baja) — El runbook y `TEST.md` describen mal qué pasa en Coolify cuando falta la variable

- `despliegue/TEST.md:469` dice «ausente: «Could not resolve placeholder 'IDENTIDAD_STEP_UP_V1_HASTA'»», y la tabla de
  síntomas de `docs/operacion/step-up-gobierno-identidad.md:48` atribuye ese mensaje a «variable ausente en el entorno
  (p. ej. no cargada en Coolify)».
- Bajo compose (que es como corre TEST), `${IDENTIDAD_STEP_UP_V1_HASTA}` sin valor se interpola como **cadena vacía**
  (P14). Spring recibe `""`, el placeholder se resuelve, y quien corta el arranque es el constructor:
  `aportaya.step-up.gobierno.v1-hasta es obligatoria (IDENTIDAD_STEP_UP_V1_HASTA)`. El mensaje de placeholder solo
  aparece con el proceso suelto (`java -jar` o la prueba P10).
- Impacto: quien busque en los logs de TEST el texto del runbook no lo encuentra. **No** debilita el control: el servicio
  igual no arranca. Por eso Baja.
- Cómo reproducir: P14, o levantar identidad con `docker-compose.coolify.yml` sin la variable y mirar el log.
- Arreglo: en las dos tablas, para Coolify/compose poner «sin cargar (queda vacía): `v1-hasta es obligatoria`», y dejar
  el mensaje de placeholder solo para el proceso suelto.

#### B9 (Baja · amplía una falla anterior) — El ensayo de arranque D3 no genera la variable nueva

- `despliegue/ensayos/arranque/lib.sh:31-60` (`generar_entorno`) arma el `.env` sintético con el que
  `arranque_completo.sh` levanta `docker-compose.coolify.yml`. No incluye `IDENTIDAD_STEP_UP_V1_HASTA`, y
  `servicios.override.yml:55-57` solo le pone memoria y JVM a identidad. Con B7, en ese ensayo identidad no arranca.
- Viene de antes: ese mismo generador tampoco trae `MFA_LLAVES` ni `MFA_LLAVE_VIGENTE`, obligatorias desde F1.S3.M2
  (2026-11-21, `c21797e99`). El último cambio de `lib.sh` es del 2026-11-23 (`67ab49f20`). Así que el ensayo D3 ya
  estaba roto para identidad. B7 le agrega una variable faltante más, y EJEC-13 no la sumó a la lista que se actualiza
  cuando aparece una variable obligatoria (`TEST.md` sí, el ensayo no).
- Severidad: Baja. Es un banco de ensayo, no un entorno. El defecto de fondo es anterior y no es de este trabajo.
- Evidencia: **lectura + P14** (con la variable sin valor, compose la pasa vacía). **No** corrí `arranque_completo.sh`:
  levanta toda la pila y excede esta revisión. Peldaño de este hallazgo: `DISCOVERED`.
- Arreglo: en `generar_entorno`/`completar_entorno`, agregar `IDENTIDAD_STEP_UP_V1_HASTA=2026-12-15T00:00:00Z`
  (sintético) y las dos de MFA (llave `openssl rand -hex 32`, vigente `1`).

#### Riesgo operativo declarado (no es hallazgo)

TEST hoy corre sin la variable, con el valor por omisión que se quitó. Si se promueve esta rama a TEST sin cargar antes
`IDENTIDAD_STEP_UP_V1_HASTA` en Coolify, identidad entra en `restarting`. Como va en la primera ola, **ningún otro
servicio valida tokens**. EJEC-13 lo declara en el REPORTE («A medias», nota) y en `TEST.md:469`. Es el mismo patrón
que `MFA_LLAVES`. Quien promueva tiene que cargar la fecha (la decide Pablo, P-18) **antes** del deploy.

### 7.4 Seguridad, secretos y PII (sobre lo nuevo)

- La fecha de corte no es un secreto. El constructor la incluye en el mensaje de error y en el INFO de arranque
  (`EvidenciaDeStepUpJwt.java:86,88`), y eso es correcto.
- B5 no cambia qué se copia a `valor_nuevo`. La prueba `limite: datos de contacto o secretos que llegaran en la carga no
  se copian a la bitacora` sigue en verde (P8). La carga del evento de emisión ya se había comprobado sin JWT, monto ni
  moneda en la 2.ª pasada (§6.3), y ese productor no cambió.
- `generar_compose.py:695`: el regex nuevo (`[A-Z][A-Z0-9_]*`) toma variables con dígitos. P9 (`6h`) muestra que el
  compose de Coolify regenerado es idéntico al commiteado, o sea que no apareció ninguna otra variable nueva sin valor.

### 7.5 No cubierto (3.ª pasada)

- No corrí el ensayo D3 (`arranque_completo.sh`) ni levanté la imagen de identidad bajo compose. El mensaje real de B8
  en un contenedor se deduce de P14 más el constructor; no lo vi en un log de contenedor.
- La emisión de punta a punta outbox → Kafka → bitácora **no** se re-ejecutó con `INICIO_SESION`. Se cubrió por partes:
  la clasificación (P12) y la inserción en la tabla real con el CHECK (P13). El camino completo es el de §6.3, que no
  cambió salvo la constante.
- B6, núcleo a nivel de caso de uso y los servicios por HTTP: igual que en las pasadas anteriores.

### 7.6 Estado al cerrar

- La revisora no tocó código de producción ni la rama de EJEC-13. La mutación de P11 se revirtió (`git checkout --`) y
  `git status` quedó limpio. Este archivo es lo único que se commitea, en `claude/mvp-rev13-stepup-v2`.
- PostgreSQL (5433, `/var/lib/pg16rev13`) y `dockerd` se detienen al cerrar. Gradle corrió con `--no-daemon`.

## 8. Cuarta pasada — H7 (`claude/mvp-ejec13-stepup-v2` @ `90d0c019`)

Objeto: `git diff origin/claude/nice-mayer-29szbv...origin/claude/mvp-ejec13-stepup-v2` (commits `86eac10a`…`90d0c019`,
solo H7): `AtaduraDeEvidencia` con la lista blanca `ACTOS_SIN_DINERO`, OpenAPI identidad 1.2.0, recurso de
`ANULAR_DESEMBOLSO` = la orden (R10-31), catálogo de operaciones regenerado, y las pruebas
`StepUpV2SinDineroTest`, `StepUpV2ContratoVerificarCuentaTest`, `ActosDeDineroDeLosConsumidoresTest`, `SesionesStepUpV2WebTest`.
Consumidor contrastado: `origin/claude/mvp-ejec10-entregas-stepup` @ `d555a895` (tip a la fecha).

**Veredicto: PASS** · Alta 0 · Media 0 · Baja 2 (B8, B9 heredadas, sin tocar por H7). Peldaño que respalda: `TESTED` en
identidad + contrato productor contra la copia de referencia del verificador de entregas (byte-equivalente al real, ver P20).

### 8.1 Reproducido

| # | Qué | Comando | Resultado |
|---|---|---|---|
| P15 | Base para jOOQ | PostgreSQL 16 local en `127.0.0.1:5433`, `psql -f sql/aplicar.sql` (árbol @90d0c019) | `aplicar exit=0` |
| P16 | Regresión de identidad | `./gradlew :servicios:identidad:check :servicios:identidad:integrationTest --rerun-tasks --continue` | `exit=0` · test **195** · webTest **237** · integrationTest **329** · testBarrido 3 · 0 fallos, 0 errores, 0 omitidas |
| P17 | CI de bóveda y contratos | `bash docs/trabajo/2026-12-01-ejec7-importe-con-moneda/evidencia/ci_pasos.sh` | 15 × `exit=0`, **`FALLOS: ninguno`** (incluye «Catálogo de operaciones sin divergencia» y «Postman sin divergencia»); árbol limpio |
| P18 | Sondas de la revisora (no commiteadas, Anexo B) | `gradlew :servicios:identidad:test --tests '*Rev13Pasada4Test'` | **3/3 PASS** (tras corregir un `TEST_BUG` propio, ver P19) |
| P19 | `TEST_BUG` de la sonda | 1.ª corrida: `vencimiento()` esperaba que un desafío abierto con vigencia de evidencia 1 s no se pudiera verificar a los 1,2 s | Falso: el desafío vive `VIDA_DEL_DESAFIO = 5 min` (`CU04StepUp.java:46`), independiente de la vigencia de la evidencia. Se quitó esa aserción; la de vencimiento de la **evidencia** se mantuvo y pasa. No es hallazgo. |
| P20 | Copia de referencia vs consumidor real | `diff` del cuerpo de `atada` de `entregas/.../EvidenciaDeStepUpJwt.java` @d555a895 contra `VerificadoresDeReferencia.Entregas.atada` @90d0c019; `git diff --quiet f72f4580 d555a895 -- EvidenciaDeStepUpJwt.java ExigenciaDeStepUp.java` | Solo difiere el corte de línea de un comentario; el verificador y `ExigenciaDeStepUp` **no cambiaron** de `f72f4580` al tip. `validar` coincide (iss, aud ⊇ `aportaya-entregas`, sub, `proposito=ADMIN`, `acr=mfa`, `exp` sin margen, jti UUID). |

### 8.2 Matriz de ataque pedida

| Ataque | Dónde | Resultado | Veredicto |
|---|---|---|---|
| La excepción sin monto se extiende a otros actos de entregas (`AUTORIZAR_ENTREGA`, `EMITIR_DESEMBOLSO`, **`ANULAR_DESEMBOLSO`**) | P18 `excepcionNoSeExtiende` (por `de` y por **constructor**: sin monto, solo monto, solo moneda, sin recurso), `StepUpV2SinDineroTest.excepcionCerrada`, web `p25IncoherenteEs422` | todos `AP-CU04-12`; web 422 | PASS |
| … a núcleo (`APROBAR_RETIRO`, `RECHAZAR_RETIRO`) sin monto | P18, `StepUpV2SinDineroTest` | `AP-CU04-12` (dominio y constructor) | PASS |
| `VERIFICAR_CUENTA_DESTINO` en otra audiencia (núcleo, `aportaya-identidad` de gobierno, `"aportaya-entregas "` con espacio) o acto con espacio/minúsculas | P18, `StepUpV2SinDineroTest`, web | rechazado (422/400) | PASS |
| La lista blanca se puede ampliar en runtime | P18: `actosSinDinero().put(...)` | `UnsupportedOperationException` (`Map.of`) | PASS |
| Invariante B1 (constructor) para todo lo demás | lectura `AtaduraDeEvidencia.java` (constructor: gobierno → sin dinero → rama de dinero con recurso+monto `^\d{1,12}\.\d{2}$`+moneda) + P18 | un record de dinero sin monto/moneda/recurso no se construye; ANULAR con monto+moneda sigue firmándose | PASS |
| Acto sin monto **con** monto (`0.00`+BOB, solo monto, solo moneda, `monto:""`) | `StepUpV2SinDineroTest`, P18, web | `AP-CU04-12` / 422; por constructor también | PASS |
| Recurso vacío, `" "`, ausente, no canónico (`1-1-1-1-1`, UUID en mayúsculas), no-UUID | `StepUpV2SinDineroTest.invalidosSinDinero`, P18, web | dominio `AP-CU04-12`; web: vacío → 422, no-UUID → 400 | PASS |
| Propósito ≠ ADMIN o nulo con atadura sin monto | `StepUpV2SinDineroTest`, P18 | `AP-CU04-12` | PASS |
| PARTICIPANTE pide P-25 | web `403 por cada acto` (25 actos) | 403 | PASS |
| Replay del desafío | P18 `replayDelDesafioYDeLaEvidencia` | 2.º `verificar` del mismo desafío lanza; una sola evidencia | PASS |
| Replay de la evidencia en el consumidor | `StepUpV2ContratoVerificarCuentaTest.entregasAceptaVerificarCuenta` (jti consumido una vez); real en entregas: `verificaciones.jtiUsado` + índice único en la transacción de CU-18 (lectura @d555a895) | 2.º consumo `false` | PASS (el consumo concurrente real en BD no se re-ejercitó en esta pasada: ver 8.5) |
| Vencimiento | P18 `vencimiento` (vigencia 1 s, `exp-iat ≤ 1 s`, a `exp+1,1 s` el verificador de referencia devuelve vacío); `payloadDeVerificarCuenta` (`exp-iat ≤ 5 min`) | rechazada al vencer | PASS |
| Evidencia P-25 usada para otra cuenta, otro operador, otro acto de dinero, núcleo, o pedido con monto; evidencia con monto usada para P-25 | `StepUpV2ContratoVerificarCuentaTest.verificarCuentaNoSeReusa`, P18 | todas vacías | PASS |
| Contrato productor campo por campo vs `EvidenciaDeStepUpJwt` + `CU18VerificarPorOperador` | `payloadDeVerificarCuenta`: claims = {iss, aud, sub, iat, exp, jti, proposito, desafio_id, acr, amr, acto, recurso}, sin monto/moneda; P20 | lo que entregas lee (iss, aud, sub, proposito, acr, acto, recurso, monto=null, moneda=null, exp, jti) está y coincide; `CU18` llama `exigirSinMonto(ctx, cuentaId, …, VERIFICAR_CUENTA_DESTINO)` → `Atadura(acto, cuentaId, null, null)`, igual a `pedidoSinMonto` | PASS |
| `ANULAR_DESEMBOLSO` con recurso = la orden (R10-31) | `StepUpV2ContratoConsumidoresTest` (la de la orden pasa; la de la entrega ya no), entregas @d555a895 `CU28AnularOrden.java:171` `exigirAtada(…, recurso = orden)` | coherente en los dos lados | PASS — **cierra B6** en el contrato |
| Lista de actos productor = consumidor | `ActosDeDineroDeLosConsumidoresTest` (con monto y sin monto, disjuntas) contra `ExigenciaDeStepUp.Acto` @d555a895 (4 actos de entregas) + núcleo | coinciden | PASS |

### 8.3 Estado de los hallazgos previos

| ID | Estado |
|---|---|
| B6 (evidencia de `ANULAR_DESEMBOLSO` reusable entre órdenes) | **CERRADO**: entregas 2.8.0 ata al `ordenId` y identidad 1.2.0 lo documenta y lo prueba (R10-31). |
| B8 (runbook/`TEST.md` sobre la variable en Coolify) | ABIERTO, Baja: H7 no toca esos archivos. |
| B9 (ensayo D3 no genera la variable) | ABIERTO, Baja: H7 no lo toca. |

### 8.4 Hallazgos nuevos

Ninguno de severidad Alta, Media ni Baja. Nota (no hallazgo): el encabezado de `VerificadoresDeReferencia` cita
`f72f4580`; el tip de EJEC-10 avanzó a `d555a895` sin cambiar el verificador (P20). Si EJEC-10 cambia `atada`, la copia
tiene que cambiar con él: sigue siendo un doble declarado (regla 65), no el consumidor real.

### 8.5 No cubierto en esta pasada

- No se puso la clase **real** de entregas en el classpath de identidad (como en R5/P6): se confirmó por `diff` que la
  copia es equivalente (P20). El consumo concurrente del `jti` de P-25 en la tabla real de CU-18 no se re-ejercitó aquí.
- No se levantaron los servicios por HTTP ni se integró EJEC-10 a la rama común: el peldaño del sistema sigue sin
  `REGRESSION_VERIFIED`.
- La vida del desafío (5 min fijos) no es configurable y no se esperó a que venza.

### 8.6 Procesos al cerrar

PostgreSQL local (`/var/tmp/pgdata13`, puerto 5433) y `dockerd` levantados por la revisora para P15–P18: se bajan al
cerrar. Las sondas P18 no se commitearon; el worktree de EJEC-13 quedó sin cambios (`git status` vacío).

### Anexo B — sonda `Rev13Pasada4Test` (no commiteada)

Ubicación temporal: `servicios/identidad/src/test/java/bo/aportaya/identidad/contrato/` (paquete de
`VerificadoresDeReferencia`). Tres métodos: `excepcionNoSeExtiende`, `replayDelDesafioYDeLaEvidencia`, `vencimiento`;
dobles iguales a `StepUpV2ContratoVerificarCuentaTest` (factor, `Datos`, `AccesoRepositorio` y `Outbox` mockeados;
`EmisorDeAcceso` y `CU04StepUp` reales; decodificador con la clave pública del JWKS). Datos sintéticos (UUID aleatorios).
