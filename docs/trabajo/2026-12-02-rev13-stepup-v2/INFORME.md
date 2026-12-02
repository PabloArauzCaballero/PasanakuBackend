# Informe REV-13 — step-up v2 emitido por `identidad` (EJEC-13)

> **VEREDICTO: PASS con observaciones** · Bloqueante 0 · Alta 0 · Media 2 · Baja 4 (+2 notas para EJEC-10, que no cuentan para este veredicto).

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
