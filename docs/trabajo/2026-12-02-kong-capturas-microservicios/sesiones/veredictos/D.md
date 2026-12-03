# Veredicto del revisor — Lote D (PR #572)

> **REVISOR: FAIL** — 4 de 6 microtareas PASS; H5.S2.M2 y H5.S3.M3 FAIL, y además el lote tiene dos archivos fuera de `lote-D.md`.

- Revisado: `6c1c2737a` (rama `claude/kong-d-observabilidad`), 2026-12-03, por un revisor independiente (sesión de nube) que no escribió el código.
- Salidas completas: [`evidencia/REVISOR-D.txt`](../../evidencia/REVISOR-D.txt). Todos los valores de PII que se usaron son sintéticos.
- Base de comparación: la rama nace de `origin/pablo/plataforma/kong-capturas-microservicios`. Contra `origin/dev`
  aparecen además los archivos de planificación de esa base (`PLAN.md`, `sesiones/*`, `H0.*`), que no son del lote.

## Tabla

| ID | Veredicto | Comando del revisor | Salida (recortada) | Motivo |
|---|---|---|---|---|
| H5.S2.M1 | **PASS** | `docker compose -f despliegue/compose/base.yml -f despliegue/observabilidad/compose.yml --profile observabilidad up -d --wait` + `/ready`, `/api/health`, `/api/datasources/uid/{tempo,loki,prometheus}/health` + un span por OTLP y una línea de log | `exit=0`; tempo/grafana/prometheus `(healthy)`; `"Data source is working"` / `"successfully connected"`; Tempo devuelve la traza `dc2c88bf…` (`revisor-d`, `GET /revisor`, sin `enduser.id`); Loki: `resultados: 1` con `service_name=revisor-d`, `trazaId=a4a8e880…` | El CA se cumple en runtime. Observación: el comando de log de la evidencia (`docker run --rm --entrypoint echo …`) **no se pudo reproducir**: devolvió 0 resultados, porque `--rm` borra el archivo antes de que `filelog` lo lea. Con el contenedor vivo 5 s, la línea llega. |
| H5.S2.M2 | **FAIL** | Kong **3.9.1** real con el bloque `opentelemetry` **literal** de `origin/claude/kong-b-gateway:despliegue/kong/kong.yml` (líneas 1550–1562) + upstream instrumentado; TraceQL en Tempo; los niveles límite e inválido; Collector apagado de verdad | `{resource.service.name="kong"}` → **trazas: 0**; `{…="gateway"} && {…="upstream-rev"}` → 3 trazas, raíz `gateway`; `traceparent …-00` → traza **no encontrada**; traceparent basura → 200 e ignorado; Collector caído → 200 + `failed to send request: timeout`, y se recupera | (1) **Se usó un doble sin que hubiera bloqueo** (regla 65 §1). La evidencia dice «el lote B no tiene rama remota», pero su propio `git ls-remote` lista `claude/kong-b-gateway`, y el `kong.yml` de B con el plugin `opentelemetry` existe desde las 02:10 (commit `7e5ce0524`), antes del doble de las 02:33. (2) **El doble no respeta el contrato real**: B usa `service.name: gateway`, Kong 3.9.1 y `TRACING_INSTRUMENTATIONS=request`, mientras que el doble usa `kong`, 3.9.3 y `all`. Por eso el comando de repetición de la evidencia y PED-D3 dan 0 trazas contra la config real. (3) **Solo se ejercitó el nivel correcto**: faltan el límite y el inválido (regla 65 §4.2). Los corrió el revisor: la integración Kong → Collector → Tempo sí anda con la config de B. Hallazgo nuevo para el lote B: con `inject: preserve`, un cliente externo **apaga la traza** si manda `sampled=00`. |
| H5.S2.M3 | **PASS** (contra doble declarado) | Línea con formato CONSOLA desde un contenedor real → Collector → Loki, en los niveles correcto, límite e inválido + grep de PII sobre todo Loki | Correcto y límite: `[email] [cuenta] [telefono] [documento] [qr]`; UUID, trace id hex, `monto=150.00` y `anio=2026` intactos. Inválido: `unknown_service`, igual redactado. Grep sobre 2300 líneas: los 5 patrones y los valores sintéticos dan **0** | El doble está declarado (`H5.S2.M3.txt` y entregas), tiene 3 niveles y el revisor los reprodujo. Queda pendiente contra lo real: los logs por pedido de los servicios, que dependen de PED-D2 y no los verificó el revisor. |
| H5.S3.M1 | **PASS** | `./gradlew --no-daemon -q :plataforma:comun-mensajeria:e2eTest --tests 'bo.aportaya.plataforma.mensajeria.OutboxE2ETest'` + contraste de las afirmaciones del ADR-061 | `exit=0` · `tests="1" skipped="0" failures="0" errors="0" timestamp="2026-12-03T04:46:47.977Z"` · `Relevo.java:152-153 .forUpdate().skipLocked()` · `grep wal_level\|REPLICATION sql/` → 0 | El ADR cumple el formato y sus afirmaciones se verifican. Observación: `H5.S3.M1.txt` muestra `estado: propuesta`, pero el archivo dice `aceptada`; la evidencia no se re-ejecutó tras el cambio (regla 30.4). |
| H5.S3.M2 | **PASS** | Se contrastaron las rutas y las variables que cita el ADR-062 contra el repo | El inventario y `despliegue/TEST.md` existen; `RotacionDeSecretosContratoTest` existe; las 11 variables están como `${VAR}` en `docker-compose.coolify.yml`; no hay ningún secreto con valor literal | El ADR cumple el formato de la bóveda (`verificar_boveda.py` → `TODO OK`), tiene 5 disparadores de revisión y sus afirmaciones se verifican. |
| H5.S3.M3 | **FAIL** | `git ls-files \| grep -i AutorizacionNegativa`; `git grep -l "isUnauthorized()" -- 'servicios/*/src/test/*'`; tests de 401 de las rutas internas (ver abajo) | Con el nombre exacto `AutorizacionNegativaTest` hay **3** (aportes, auditoria, nucleo-financiero). Pero hay **6** matrices negativas (más cumplimiento, notificaciones e identidad) y **14 de 15** servicios tienen tests de 401 | El ADR-063 afirma que «los demás servicios no tienen todavía una matriz equivalente en su suite», y eso es **falso**. Hay que corregir la frase (y la de «hoy en aportes, auditoria y nucleo-financiero») con el conteo real. El CA de 401 sin credencial **sí** se cumple a nivel TESTED: `webTest` e `integrationTest` de aportes, cumplimiento e identidad dan `exit=0` con **46 tests, 0 fallos** (AutorizacionNegativaTest 4, AportesConsultasWebTest 6, AutorizacionNegativaWebTest 11, ReclamosControllerWebTest 10, UsuariosAutorizacionNegativaWebTest 9, UsuariosInvitacionesKycWebTest 6). El FAIL se debe solo a la afirmación falsa del ADR. |

## Rechazo automático (REVISOR.md)

| Criterio | Resultado |
|---|---|
| Archivo fuera del lote (`git diff --name-only origin/pablo/plataforma/kong-capturas-microservicios...HEAD`) | **FAIL**: `docs/Arquitectura/_Arquitectura.md` y `planes/00 Plan maestro.md` no están en `lote-D.md`. El desvío está declarado (lo exige el gate de bóveda), pero no hay ampliación de la lista del lote. Además, `planes/00 Plan maestro.md` **choca** con el lote B en la misma línea: B pasa de 56 a 57 ADR y D de 56 a 59; con los dos lotes mergeados el valor correcto es **60**. |
| Test borrado, en skip u only, o con la aserción debilitada | PASS: el diff no toca ningún `*Test*` ni `*test*` (0 líneas). |
| Binario de captura agregado | PASS: 0. |
| PII, secretos o tokens | PASS: solo `${GRAFANA_ADMIN_PASSWORD:?…}`, que es obligatoria y no tiene valor; la PII que aparece en la evidencia está declarada como sintética. |
| API de terceros sin URL de la versión fijada | PASS: hay URLs de Tempo 3.1.1, Loki 3.7.10, Grafana 13.3.1, contrib v0.115.0 y Kong 3.9.3. Falta la de Kong **3.9.1**, que es la versión del lote B (ver M2). |
| Palabra de estado más fuerte que la evidencia | **FAIL**: `entregas/D.md` dice `AVANCE 6/6 — 100 %` y H5.S2.M2 en `HECHO`, pero solo se ejercitó el nivel correcto y contra un doble injustificado. En `datasources.yml`, el comentario «De una traza se salta a sus logs por el trace id» contradice PED-D1: el log no lleva el trace id, así que el enlace hoy no devuelve nada. |
| Números de ADR | PASS: dev llega hasta ADR-058, B usa ADR-059 y D usa ADR-061..063; ninguna rama remota repite 060–063. |

## Qué hay que corregir para re-revisar

1. **H5.S2.M2**: repetir contra el `kong.yml` real del lote B (o contra la imagen `aportaya/kong`) con `service.name=gateway`, o pedirle a B el cambio a `kong` en `pedidos/D.md` y no en el doble. Ejercitar los niveles límite (traceparent con `sampled=00` y `01`) e inválido (traceparent basura y Collector apagado), y corregir en la evidencia la frase «sin rama remota». Registrar en PED-D3 o PED-D4 el hallazgo de `inject: preserve` con `sampled=00`.
2. **ADR-063**: corregir el conteo de matrices de autorización negativa.
3. **Alcance**: que el orquestador amplíe `lote-D.md` con `_Arquitectura.md` y `planes/00 Plan maestro.md`, o que esos cambios salgan del PR y vayan como pedido. Coordinar el contador de ADR con el lote B (valor final: 60).
4. Re-ejecutar la evidencia de H5.S3.M1 con el estado actual del ADR, y hacer reproducible el comando de log de H5.S2.M1 (contenedor vivo unos segundos, sin `--rm` inmediato).
5. Corregir el comentario de `datasources.yml` sobre el enlace traza → logs, o dejarlo condicionado a PED-D1.

## No cubierto por el revisor

- Kong → servicios de AportaYa (identidad): no se compilaron ni levantaron los jars. El revisor usó como upstream instrumentado un Grafana, que es un doble del servicio de abajo.
- La matriz en runtime de 7 endpoints × 4 credenciales de `H5.S3.M3.txt`, con servicios vivos (identidad, cumplimiento, aportes): no se reprodujo en runtime. El revisor corrió los tests de 401 equivalentes (ver la fila de M3).
- PED-D2 (`%n` literal en el patrón CONSOLA): no se verificó.
- El arranque en el VPS TEST y el perfil de log ESTRUCTURADO.

---

# Ronda 2 — REV-D2 (2026-12-03)

> **REVISOR: PASS** — los 5 puntos de «Qué hay que corregir» de la ronda 1 se re-ejecutaron y dan PASS; las 6 microtareas
> quedan en PASS (H5.S2.M3 sigue contra un doble declarado) y nada de lo aprobado en la ronda 1 se rompió.

- Revisado: `bc59ca3c` (rama `claude/kong-d-observabilidad`), por un revisor independiente (sesión de nube) que no escribió el código.
- Salidas completas: [`evidencia/REVISOR-D2.txt`](../../evidencia/REVISOR-D2.txt). Las entradas son sintéticas; la contraseña de Grafana fue
  aleatoria de la sesión y no se pega.
- Base del lote: `f8ed5943f`, el merge-base con `origin/pablo/plataforma/kong-capturas-microservicios`. Lote B: `origin/claude/kong-b-gateway` @ `e9eba890f`, cuyo `despliegue/` es idéntico a `50279262d`, el commit que usó el ejecutor.

## Los 5 puntos de la ronda 1

| ID | Veredicto | Comando del revisor | Salida (recortada) | Motivo |
|---|---|---|---|---|
| (1) H5.S2.M2 · correcto | **PASS** | Montaje: worktree de B con `despliegue/observabilidad/` de D encima. Se construyó `aportaya/kong:local` con el Dockerfile de B y se levantó con el `gateway` de su `base.yml`. identidad salió del bootJar del árbol de B. La sonda es propia del revisor (`POST /api/v1/sesiones` por Kong, consultas a `/api/search` y `/api/v2/traces/<id>` de Tempo) | `kong version` → `3.9.1`; `diff` del kong.yml del contenedor contra el de B → **0** líneas; `service.name: kong`, `TRACING_INSTRUMENTATIONS=request`. Traza `650aa3a1…`: `{'identidad': 5, 'kong': 1}`, kong `[raiz]` y padre del SERVER de identidad → `True`, `exit=0` | Tempo devuelve la traza con 2 servicios y con Kong de raíz, usando la config real de B y sin ningún doble. |
| (1) H5.S2.M2 · límite `sampled=01` | **PASS** | `rev_m2.py s01`, 2 corridas | `traceparent 00-4752dc83…-74e7ed18820d4fc4-01` → la misma traza, el padre del span de kong es `74e7ed18820d4fc4` (el span del cliente) e identidad cuelga de kong → `True`, `exit=0` (las 2 corridas) | Kong continúa el contexto del cliente. En la primera corrida la sonda cortó al llegar el primer lote de spans (solo kong); se corrigió la espera, se volvió a correr, y eso queda declarado en la evidencia. |
| (1) H5.S2.M2 · límite `sampled=00` | **PASS** (como hallazgo) | `rev_m2.py s00`, 2 corridas | `…-00` → `sin spans tras la espera (traza NO registrada)` en las 2 | Coincide con la evidencia y con PED-D6: un cliente externo puede apagar la traza. Es una decisión del lote B, ya registrada en `pedidos/D.md` (PED-D6). No bloquea a D. |
| (1) H5.S2.M2 · inválido: traceparent basura | **PASS** | `rev_m2.py basura` | `HTTP 400`; kong: `w3c.lua:28 [opentelemetry] invalid W3C traceparent header; ignoring.`; traza nueva `7582bfa3…` con kong `[raiz]` → identidad, `exit=0` | Kong ignora la cabecera inválida y origina una traza nueva. |
| (1) H5.S2.M2 · inválido: Collector apagado | **PASS** | `docker stop aportaya-otel-collector`; 3 POST; `docker start`; `rev_m2.py recuperacion` | `Exited (0)`; `HTTP 400 t=0.012s / 0.006s / 0.005s`; kong: `[otel] failed to send request: timeout`. Después del start, la traza `ec6cc9b2…` con kong `[raiz]` → identidad, `exit=0` | El pedido no se corta ni se demora, y la observabilidad se recupera sola. En la primera corrida de recuperación la búsqueda de Tempo devolvió un 400 transitorio; con reintento salió `exit=0` (declarado). |
| (2) Conteo del ADR-063 | **PASS** | `git ls-files \| grep -iE "AutorizacionNegativa[A-Za-z]*Test\.java$"`; `git grep -l "isUnauthorized()"` por servicio; `grep -c "no tienen\|hoy en aportes"` | 6 archivos (3 `AutorizacionNegativaTest` + 3 web); `con 401: 14 de 15` (inversiones=0); frase falsa → **0** | El ADR dice exactamente esto (líneas 86–95). |
| (3) Alcance | **PASS** | `git diff --name-only f8ed5943...HEAD`; `git diff 5287f2773 HEAD -- sesiones/lote-D.md`; `verificar_boveda.py` en D, y en un merge simulado con B | Solo hay archivos de `lote-D.md` y de su ampliación. `lote-D.md` es igual al del orquestador (diff → 0). `_Arquitectura.md` +3 filas; Plan maestro `56 → 59`. Gate en D → `TODO OK`. Merge D+B → CONFLICT esperado en las 2 líneas; resuelto a 4 filas y `60 ADR` → `TODO OK` (exit=0); con `59` → `FALLA … dice 59 ADR, son 60` (exit=1) | La ampliación del orquestador cubre los dos archivos, y el contador llega a 60 al mergear, como pide `lote-D.md`. Tests tocados: 0 líneas. Binarios: 0. |
| (4a) H5.S2.M1 · comando de log | **PASS** | Script literal de `H5.S2.M1.txt` (líneas 102–121), 3 corridas, más el health de los 3 datasources | `resultados: 1 (intento 3)` / `exit=0` ×3 con `service_name=prueba-h5s2m1` y `trazaId` extraído; tempo `Data source is working`, loki `successfully connected`, prometheus `Successfully queried` | Ahora se reproduce. |
| (4b) H5.S3.M1 · evidencia vigente | **PASS** | `./gradlew --no-daemon -q :plataforma:comun-mensajeria:e2eTest --tests '…OutboxE2ETest'` con el ADR-061 en `estado: aceptada` | `exit=0` · `tests="1" skipped="0" failures="0" errors="0" timestamp="2026-12-03T06:03:48.668Z"` | Se re-ejecutó sobre el ADR vigente. |
| (5) `datasources.yml` | **PASS** | `sed -n 4,7p …/datasources.yml` | «HOY ESE ENLACE NO DEVUELVE NADA … Queda condicionado a PED-D1» | El comentario ya no afirma más de lo que pasa. |

## Lo que pasó en la ronda 1 (regresión)

| ID | Veredicto | Comando | Salida (recortada) | Motivo |
|---|---|---|---|---|
| H5.S2.M1 | **PASS** | `up -d --wait` del stack (base de B + observabilidad de D) | `exit=0`: gateway, tempo, loki, grafana, prometheus, kafka, postgres, pgbouncer y redis Healthy/Up | Desde `6c1c2737` solo cambió el comentario de `datasources.yml` (`git diff --stat 6c1c2737 HEAD -- despliegue/`). |
| H5.S2.M3 | **PASS** (contra doble) | Grep de los 5 patrones del Collector sobre todo Loki de la sesión (1 h) | 7494 líneas (identidad 4, `unknown_service` 7484 —Kong, infraestructura—, prueba 6): email, teléfono, cuenta, documento y QR → **0**; valores sintéticos del revisor → **0** | La config de redacción no cambió. Ahora además hay logs reales de identidad y de Kong, y siguen sin PII. |
| H5.S3.M2 | **PASS** | `verificar_boveda.py` → `TODO OK`; el ADR-062 no cambió desde `6c1c2737` | — | Sin cambios. |
| H5.S3.M3 | **PASS** | Las 7 suites de 401/403 de la entrega (`webTest` de aportes, cumplimiento, identidad y notificaciones + `integrationTest` de aportes) | `exit=0`; 55 tests, 0 fallos, 0 errores, 0 skipped (4+6+11+10+9+6+9) | Lo que se pedía en la ronda 1 era corregir el ADR, y se corrigió; los tests siguen en verde. |

## Palabras de estado en `entregas/D.md`

**PASS.** El avance `6 / 6` viene acompañado de «pendiente de la revisión 2». H5.S2.M3 figura «contra doble declarado». El peldaño del lote es `WRITTEN`, el más bajo de sus áreas, y es conservador. H5.S2.M2 dice `VERIFIED (local, contra la rama de B sin mergear)`, que está respaldado: hay runtime con algo roto a propósito (el Collector apagado, regla 98.8.4). «Verificado en H5.S2.M2» (PED-D3) también está respaldado. No aparece «funciona», «listo» ni «sin regresiones».

## Observaciones (no bloquean)

1. La sonda del ejecutor para H5.S2.M2 vive en `/tmp` de su sesión y no está en el repo. El DoD de la microtarea propuesta en PED-D6 apunta a ella. Para que quede reproducible, el texto literal de la sonda del revisor quedó al final de `evidencia/REVISOR-D2.txt`.
2. Al mergear el segundo de B/D, `_Arquitectura.md` y `planes/00 Plan maestro.md` van a dar conflicto. La resolución está probada: las 4 filas y `60 ADR`.
3. Desvío del montaje del revisor: identidad corrió en `eclipse-temurin:21-jre` sin `read_only`. La imagen real lleva los nativos de JNA en `/app/nativo` (`despliegue/Dockerfile:80-95`), así que esto no es un bug del producto.

## No cubierto por el revisor (ronda 2)

- La traza tiene un solo salto (Kong → identidad). No se probó servicio → servicio dentro de la misma traza.
- No se probaron `kong.desplegado.yml` (TEST), el VPS TEST ni el perfil de log ESTRUCTURADO.
- No se verificó el enlace traza → logs de Grafana: depende de PED-D1, que sigue abierto.
- Los logs por pedido de los servicios todavía no se ven bien en Loki (PED-D2: `%n` literal; identidad aportó 4 líneas en 1 h). Por eso H5.S2.M3 sigue contra el doble del formato.
- No se repitió en runtime la matriz de 7 endpoints × 4 credenciales; en su lugar se corrieron los tests.
- MinIO no se levantó porque el proxy de la sesión bloquea quay.io.
