# Veredicto del REVISOR — Lote B (Kong OSS DB-less con balanceo, H3) · PR #574

> **VEREDICTO DEL LOTE: FAIL.** 13 de 14 microtareas PASS al re-ejecutarlas (H3.S4.M4 queda A MEDIAS por falta de acceso, con el comando escrito; eso no es FAIL). Lo que falla es el chequeo de retiro que pidió el orquestador: `git grep` encuentra referencias ejecutables a `plataforma/gateway` que siguen ahí, y el ensayo D3 por defecto se rompe.

- Rama `claude/kong-b-gateway` @ `50279262`, base `dev` @ `d301ac74`. Fecha 2026-12-03. Revisor: sesión de nube independiente; no escribió código del lote.
- Evidencia literal: [`evidencia/REV-B-revisor.txt`](../../evidencia/REV-B-revisor.txt), en secciones §1 a §13.
- Kong 3.9.1, Redis, el OTel Collector y los `docker stop/start/pause` fueron reales. **Identidad y las réplicas de aportes fueron dobles del revisor**, declarados (regla 65), con una clave RSA sintética. No hay PII ni tokens en la evidencia.

## Tabla

| ID | Veredicto | Comando del revisor | Salida (recortada) | Motivo |
|---|---|---|---|---|
| H3.S1.M1 | PASS | `grep -c '^\| R-/A-/J-/N-'` sobre el ADR-059, más el conteo de fuentes en `origin/dev` | R 20 = 20 rutas SCG · J 7 = 7 piezas Java · A 22 · N 17 · 0 filas con la última celda vacía · AMB-3 resuelta | La tabla de equivalencias no tiene huecos. Observación: `despliegue/nginx/aportaya.conf` sigue en el repo aunque AMB-3 lo da por retirado |
| H3.S2.M1 | PASS | `generar_gateway.py` + `git status`; `--verificar`; `test_generar_gateway.py`; `kong config parse` de las 2 configs con `kong:3.9.1` | diff vacío · `--verificar` 0 (1 con deriva) · 16 tests OK · `parse successful` ×2, exit 0 · 48/48 prefijos con route | kong.yml sale del generador; las 21 routes sin jwt son exactamente las 21 operaciones `@Publico` |
| H3.S2.M2 | PASS | 12 POST `/sesiones` en el mismo segundo; `redis-cli --scan`; Redis apagado | 1–10 → 200, 11–12 → 429 con `Retry-After: 1`; la clave `ratelimit:*` vive en Redis; con Redis caído → 500 (fail closed) | Policy redis en todas las rutas de `RUTAS_SENSIBLES` |
| H3.S2.M3 | PASS | curl sin token / vencido / firma ajena / kid ajeno / basura / token en query / válido | 401 ×6 · válido 200 con path `/pagos/proveedores` | RS256 desde el JWKS (`inyectar.lua`). Sin clave privada ni secreto HS256 en el repo |
| H3.S2.M4 | PASS | `X-Request-Id` del cliente; log de Kong y del upstream; Collector real con traceparent | El mismo id vuelve en la respuesta, aparece 1 vez en el log de Kong y 1 vez en la réplica · span `kong` con el Trace ID del cliente y el span hijo propagado | Observación: si jwt responde 401 se abre un trace nuevo (no se conserva el traceparent del cliente). Confirma P-B9: `http.client_ip` y `net.peer.ip` aparecen en el span |
| H3.S2.M5 | PASS | preflight de los orígenes permitido, ajeno y con sufijo; arranque con `production`/`test` sin orígenes y con `*` | ACAO solo para `http://localhost:4200` · exit 2 en los 3 casos inválidos · arranca con un origen real | Regex anclada y guarda de arranque |
| H3.S3.M1 | PASS | admin `/upstreams/aportes.upstream` y `/health` | `least-connections`, active `/actuator/health/readiness` (5 s / 2 s), passive `tcp_failures 1`, 2 targets HEALTHY | Un upstream por servicio (15/15), todos con healthchecks activos y pasivos |
| H3.S3.M2 | PASS | 20 GET autenticados | 10 a `aportes` / 10 a `aportes-2` | — |
| H3.S3.M3 | PASS | `docker stop` **real** de `aportes-2` con tráfico en curso; 50 requests después | durante: 150×200 · `/health` → `DNS_ERROR` (fuera de rotación) · después: 50×200, **0 × 5xx** · con `docker pause` → `UNHEALTHY` a t+15 s y 50×200 | El kill-test del PLAN pasa. Observación: con `stop`, el estado que se ve es `DNS_ERROR` y no `UNHEALTHY`; con `pause` hubo una petición de ~15 s (timeout + reintento), sin 5xx |
| H3.S3.M4 | PASS | `docker start` y espera hasta HEALTHY | HEALTHY a t+41 s; 35 requests mientras volvía, 0 no-200; después 10/10 | — |
| H3.S4.M1 | PASS | `config -q` de coolify y de base (+servicios+replicas); regeneración con `--coolify` + `git diff --exit-code`; `verificar_limites_compose.py` | exit 0 en todo · gateway = `aportaya/kong:test`, read_only, init, SIGQUIT, `kong health`, sin nginx | coolify regenerado, no editado a mano (P-B1) |
| H3.S4.M2 | PASS | `newman 6.2.1 run postman/kong/humo-kong…` contra el Kong de la sesión | 44 requests, 102 aserciones, 0 fallos (en la 1.ª corrida hubo 1 fallo, causado por el doble del revisor, ver §10) | Contra dobles: no cuenta como smoke contra los servicios reales |
| H3.S4.M3 | PASS (DoD) / **FAIL (retiro)** | `./gradlew -q projects`; `testBarrido` del barrido modificado; `git grep` de referencias | `projects` exit 0 sin gateway; BUILD SUCCESSFUL · **el grep encuentra**: `construir_imagenes.sh:24,45` (por defecto construye `gateway` con `MODULO=plataforma`, y `Dockerfile:48` copia `plataforma/gateway`, que no existe) · `README.md:80` (enlace a un archivo borrado) · `despliegue/infra.yml:75` `imagen: aportaya/gateway` · `.github/.trivyignore:9` · `despliegue/TEST.md:542` · `gradle/libs.versions.toml:62` · ADR-050 sigue `aceptada` y apunta a `plataforma/gateway` | El orquestador pidió que nada del repo siga referenciando `plataforma/gateway`, y no se cumple. Además el ensayo D3 sin argumentos se rompe. La entrega lo declaró con honestidad como P-B8, fuera de su alcance, pero el chequeo da FAIL igual |
| H3.S4.M4 | A MEDIAS (no es FAIL) | lectura de `evidencia/H3.S4.M4.txt` | Están escritos los comandos exactos: build `--build-arg CONFIG=kong.desplegado.yml`, redeploy, curl 200/401 y newman, más el rollback | No hay acceso al VPS. El comando está escrito, como pide el criterio |
| H3.S4.M5 | TODO (por plan) | — | — | Queda para después de #562 y la tanda 2 |
| Docs de Kong | PASS (URL) / BLOCKED (contenido) | curl y WebFetch a las URLs de `H3.fuentes-kong-3.9.1.txt` | URLs presentes · `getaddrinfo ENOTFOUND developer.konghq.com` (fuera de la política de red de la sesión) | Se compensó con runtime real de `kong:3.9.1` (parse y comportamiento) |
| CI (P-B6) | PASS local / BLOCKED en GitHub | cuerpo del paso `6k` ejecutado en la sesión | test 16 OK · `--verificar` 0 · parse ×2 = 0 · check-runs del head del PR: `total_count=0` | El workflow no corrió sobre el head del PR |

## Chequeos de rechazo automático (REVISOR.md)

| Chequeo | Resultado |
|---|---|
| HECHO sin salida reproducible | Ninguno: las 13 salidas se reprodujeron (con dobles donde la entrega usó servicios reales) |
| Tests borrados, en skip o debilitados | Se borraron `ArranqueRateLimitGatewayTest` (dentro de `plataforma/gateway`, retiro autorizado) y `gatewaySinServlet` (su objeto ya no existe). El retiro está justificado por escrito y P-B7 lo nombra. El barrido que queda pasa. **No dispara rechazo**, pero el orquestador tiene que ratificar que `comun-pruebas` entraba en P-B7 |
| Archivos fuera de lote (`plataforma/comun-web/**`, `servicios/**`) | Ninguno |
| Binarios de captura | Ninguno |
| PII, secretos o tokens | Ninguno. La IP del VPS de TEST ya figura en `dev`. Los JWT de la evidencia están enmascarados |
| Doc de terceros con URL | Presente |
| Palabras de estado infladas | La entrega dice «VERIFIED en local» y declara los dobles: es coherente |
| 98.8 en el cruce de servicios | Saltos, duplicado (no aplica a un gateway sin estado), caída del dependido (Redis, Collector y réplica), traza y "qué queda inconsistente" están cubiertos en el ADR y la evidencia. La prueba de contrato consumer-driven es el test del generador + `--verificar` |
| Failover con contenedor apagado de verdad | PASS: lo re-ejecutó el revisor (§9) |

## Qué destraba el PASS

1. Aplicar P-B8, o que el orquestador lo pase a otro lote y lo deje registrado:
   - `construir_imagenes.sh`: construir `aportaya/kong:test` desde `despliegue/kong` en lugar de `gateway` con `MODULO=plataforma`.
   - `README.md:80`: apuntar a `despliegue/kong/inyectar.lua`.
   - `despliegue/infra.yml:75`: imagen de Kong (es del lote D/G, por pedido).
   - `.trivyignore` y `osv-scanner.toml`: revisar si siguen haciendo falta.
   - `libs.versions.toml`: quitar las entradas sin uso.
   - `TEST.md:542`.
   - ADR-050: marcarlo superado por 059.
   - `despliegue/nginx/aportaya.conf`: borrarlo o marcarlo.
2. Volver a correr `git grep -nE 'plataforma/gateway|MODULO=plataforma|aportaya/gateway|spring-cloud-gateway' -- . ':!docs/trabajo' ':!evidencia'`: tiene que dar vacío o quedar solo en texto histórico marcado como tal.

## No cubierto por esta revisión

- Servicios reales detrás de Kong: se usaron dobles.
- El login real con MFA.
- El muestreo 0.1 de TEST.
- El contenido de la documentación de Kong (bloqueado por la red).
- El despliegue en TEST.
- `./gradlew check` completo y el workflow de CI.

---

# Ronda 2 — REV-B2 · rama `claude/kong-b-gateway` @ `e00f5589` · 2026-12-03

> **VEREDICTO DEL LOTE, RONDA 2: FAIL.** P-B8 quedó bien hecho: no queda ninguna referencia ejecutable al gateway viejo, la imagen de Kong se construye de verdad desde el ensayo, el árbol Gradle compila y la regresión de JWT, generador y compose sigue en verde. **Lo que falla es el failover (H3.S3.M3), que se rompió en esta ronda al re-ejecutarlo con carga concurrente: `docker stop`/`kill` real de una réplica → respuestas 500 en 5 de 8 corridas (10 × 500 en total).** La causa está demostrada: el balanceador `least-connections` de Kong 3.9.1 revienta (`binaryheap.lua:119: attempt to compare nil with number`). Con `round-robin`, la misma prueba da 0 × 5xx en 5 corridas. No es una regresión de P-B8, porque `despliegue/kong/` no cambió desde la ronda 1: es un defecto que ya estaba y que la ronda 1 no reprodujo. Además, P-B8.M9 sigue sin cumplir su DoD por 5 líneas de `planes/`, que es un pendiente ajeno al lote (ver la fila).

- Evidencia literal: [`evidencia/REV-B2-revisor.txt`](../../evidencia/REV-B2-revisor.txt), secciones §1 a §9. Fueron reales: dockerd 29.9.3, `kong:3.9.1` (sha256:76c14b93…, de mirror.gcr.io por el 429 de Docker Hub), Redis, Postgres 16 para jOOQ y los `docker stop/kill/start`. **Fueron dobles declarados**: identidad (JWKS con clave RSA sintética de openssl, no versionada) y las réplicas de aportes. No hay PII ni tokens en la evidencia.

| ID | Veredicto | Comando del revisor | Salida (recortada) | Motivo |
|---|---|---|---|---|
| P-B8.M9 (DoD de P-B8) | **FAIL del DoD literal; el resto es ajeno y está bien escalado** | `git grep -nE 'plataforma/gateway\|MODULO=plataforma\|aportaya/gateway\|spring-cloud-gateway' -- . ':!docs/trabajo' ':!evidencia'` | 59 líneas, todas en `.md`/`.txt` y 0 en código, guiones, compose, Dockerfile, CI o catálogo · ADR-050 (5): marcado como superado · ADR-059 (5): describe el retiro · `docs/auditoria-*` (44): auditorías fechadas en 2026-09, sin marca · **`planes/01:322`, `planes/07:193,204`, `planes/19:419`, `planes/20:261`: texto normativo vigente sin marca** | El DoD pide «vacío o solo texto histórico marcado», y eso no se cumple. Las 5 líneas de `planes/` no están entre los archivos del lote ni en la lista autorizada de P-B8. El ejecutor hizo bien en no tocarlas: las pidió en P-B11, cuyo dueño es el orquestador. Que se cierre depende de esa decisión. `planes/19` chequeo 16 describe un control sobre archivos que ya no existen. Recomiendo además una línea de «registro histórico» en las auditorías |
| P-B8.M1 | PASS (Kong) / **BLOCKED** (D3 completo) | `construir_imagenes.sh kong`; `docker image inspect`; `kong config parse` dentro de la imagen; `arranque_completo.sh`; `construir_imagenes.sh identidad` | `OK kong` exit 0 · imagen 3.9.1 con config == `kong.desplegado.yml` · `parse successful` · arranque: pasa el paso 0 y las imágenes esquema/kong, y sale con exit 11 en `aportaya/identidad:test` · build de identidad: `PKIX path building failed` | La imagen de Kong se construye de verdad y por defecto, sin `MODULO=plataforma`. El D3 «en verde» con los 15 servicios queda **BLOCKED (ENVIRONMENT, reproducido)**: el JDK del build no confía en la CA del proxy de la nube. Se destraba corriéndolo en la máquina de Pablo o en CI |
| P-B8.M2 | PASS | `test -f despliegue/kong/inyectar.lua`; corrida de la imagen sin orígenes y con `*` | existe · `rc=2` en los dos casos | Observación: el README dice «en todos los entornos», pero en `local` arranca sin la variable porque `kong.yml` trae localhost:4200. Es impreciso, no falso |
| P-B8.M3 | PASS | `yaml.safe_load(infra.yml)`; `generar_k8s.py` (salida ignorada por git, borrada después) | parse OK · `imagen: aportaya/kong` · el k8s generado tiene `aportaya/kong` **con `readinessProbe /actuator/health/readiness`** | Confirma el riesgo P-B10 para k8s qa/prod, que ya está declarado. No afecta a TEST |
| P-B8.M4 | PASS (grep) | `git grep spring-webflux` en los 15 `gradle.lockfile` | ninguno · excepción GHSA-9qf2 quitada · trivyignore marcado como histórico | OSV-Scanner y Trivy no se corrieron (los corre el CI) |
| P-B8.M5 | PASS (con el rojo preexistente demostrado) | `./gradlew -q projects`; Postgres 16 + `sql/aplicar.sql` (463 tablas); `./gradlew build -x test --continue`; `./gradlew build -x test -x jacocoTestCoverageVerification` | 24 proyectos sin gateway · `build -x test`: exit 1, con **15 FAILED, todas `jacocoTestCoverageVerification`** (comun-web y los 14 servicios) y 0 de otra clase · sin la verificación de cobertura: BUILD SUCCESSFUL, 15 bootJar | El rojo es estructural: `-x test` quita los datos de cobertura pero no su verificación. Falla en módulos que el lote no toca (no hay diff en `servicios/`, `buildSrc/`, `comun-web/` ni `gradle.properties`). No hay consumidores de los alias quitados |
| P-B8.M6 | PASS | lectura del diff de `TEST.md` | `aportaya/kong:test` + el comando de build de Kong | — |
| P-B8.M7 | PASS | `python3 scripts/verificar_boveda.py` | `57 ADR … TODO OK`, exit 0 · `estado: superada por ADR-059` | — |
| P-B8.M8 | PASS | `ls despliegue/nginx`; `git grep 'nginx/aportaya.conf'` | no existe · solo aparece en ADR-059, como texto histórico | — |
| H3.S2.M1 (regresión) | PASS | `generar_gateway.py` + `git diff --exit-code`; `--verificar`; `test_generar_gateway.py`; `kong config parse` ×2 | diff vacío · 0 · 16 tests OK · `parse successful` ×2 | — |
| H3.S2.M3 (regresión) | PASS | curl sin token / basura / vencido / firma ajena / kid ajeno / token en query / válido | 401 ×6 · 200 `/pagos/proveedores` | — |
| H3.S3.M1/M2 (regresión) | PASS | `/upstreams/aportes.upstream/health`; 20 GET | ambos HEALTHY · 10/10 | — |
| **H3.S3.M3 (regresión)** | **FAIL** | `docker stop` y `docker kill` **reales** de `aportes-2`, con carga: 8 corridas con la config versionada y 5 con un `round-robin` de prueba (no versionado) | least-connections: corridas 1, 5, 6, 7 y 8 con **1, 3, 2, 2 y 2 × 500** · log: `failed to run balancer_by_lua*: …binaryheap.lua:119: attempt to compare nil with number` · round-robin: 1067/1684/1038/1696/1486 × 200, **0 × 5xx**, sin errores de binaryheap | **PRODUCT_BUG intermitente, con reproducción y causa demostradas.** El kill-test del PLAN (0 × 5xx al apagar una réplica) no se cumple. No depende del doble: lo dispara la IP que desaparece del DNS, que pasa igual con un servicio real. Es el mismo síntoma que la 1.ª corrida del ejecutor (1 × 500); `tcp_failures 3→1` no lo corrigió. **Qué lo destraba**: cambiar `algorithm` en `generar_gateway.py` (con ADR-059 §9 actualizado; el algoritmo ya figura como «confirmar con Pablo») o una mitigación equivalente demostrada, y repetir esta prueba con carga concurrente |
| H3.S3.M4 (regresión) | PASS | `docker start` y espera hasta HEALTHY | HEALTHY a t+56 s · 90 requests mientras volvía, 0 no-200 · después 10/10 | — |
| H3.S4.M1 (regresión) | PASS | `config -q` de coolify, ensayo (app + infra) y base; `generar_compose.py --coolify` + `git diff --exit-code` | 0 en todos · diff 0 · gateway del ensayo = `aportaya/kong:test`, sin `JAVA_TOOL_OPTIONS` | — |
| H3.S4.M3 (regresión) | PASS | `./gradlew -q projects`, el build de M5 y el grep de M9 | ver arriba | El retiro ejecutable está completo; lo normativo queda en P-B11 |
| H3.S4.M4 | A MEDIAS (no es FAIL) | — | sin cambios desde la ronda 1 | No hay acceso al VPS |
| H3.S2.M2 / M4 / M5, H3.S4.M2 | no re-ejecutados | `git diff e9eba890..HEAD --stat` | `despliegue/kong/` y el generador sin cambios | La evidencia de la ronda 1 sigue valiendo para ese código (regla 30.4) |

### Sobre el 21/23 de la entrega

- **H3.S3.M3 no puede seguir en `HECHO`**: se reprodujo un FAIL. Pasa a `A MEDIAS`, así que el conteo honesto es **20/23** como mucho, y queda en 19/23 si M9 se cuenta como no hecho, que es lo que ya hace la entrega.
- M9 está `A MEDIAS` y es **legítimamente ajeno**: `planes/` no es del lote ni de P-B8, y la regla 00 §3 prohíbe tocarlo. Está escalado como P-B11, con propuesta concreta y líneas citadas. No cuenta como FAIL del ejecutor, pero el DoD del grep tampoco está en verde.
- La afirmación «`build -x test` rojo preexistente» está **confirmada**: el rojo aparece en los 15 módulos y el lote no los toca.

### Chequeos de rechazo automático (ronda 2)
Sin binarios agregados. Ningún test tocado en la ronda 2. Ningún archivo fuera del lote, de las ampliaciones o de los desvíos declarados (`servicios.override.yml`, `arranque_completo.sh`, `_Arquitectura.md` y `planes/00`). Sin PII ni secretos.

### Qué destraba el PASS
1. H3.S3.M3: corregir el failover y re-ejecutar la prueba de `REV-B2-revisor.txt` §6.3: carga concurrente pausada (4 clientes, ~80 ms) con `docker stop` y `docker kill`, al menos 5 corridas, y **0 × 5xx**.
2. P-B11: que el orquestador o Pablo decidan sobre las 5 líneas de `planes/`, y después volver a correr el grep.
3. El D3 completo, en una máquina donde Gradle dentro de Docker llegue a Maven Central (BLOCKED en la nube).

### No cubierto en la ronda 2
Servicios reales detrás de Kong, el apagado ordenado de un Spring real, el D3 con los 15 servicios, OSV/Trivy, el CI en GitHub, el despliegue en TEST, el rate limit con Redis, OTel, el preflight de CORS y newman (no se re-ejecutaron porque el código no cambió).

---

# Ronda 3 — REV-B3 · rama `claude/kong-b-gateway` @ `da766829` · 2026-12-03

> **VEREDICTO DEL LOTE, RONDA 3: PASS.** Los tres puntos que la ronda 2 dejó para destrabar el PASS están cerrados, y los re-ejecuté yo. (1) El failover con la config versionada (`round-robin`, salida del generador y diff vacío) dio **0 × 5xx en 10 rondas reales**, 5 de `docker stop` y 5 de `docker kill`: 13 147 × 200 durante la carga y 500/500 después del healthcheck. (2) ADR-059 §9 es fiel a la evidencia y no cita nada inventado. (3) P-B11 tocó exactamente las 5 líneas autorizadas. La regresión sigue en verde, salvo el rojo de jacoco ya demostrado como preexistente. Quedan BLOCKED, por entorno y no por el ejecutor, el D3 completo y el VPS de TEST, y los dos tienen comando exacto. **Hay una observación nueva que no es FAIL**: con `docker network disconnect` (una prueba extra, que no estaba pedida) 2 respuestas en vuelo llegaron truncadas.

- Evidencia literal: [`evidencia/REV-B3-revisor.txt`](../../evidencia/REV-B3-revisor.txt), §1 a §9. Fueron reales: dockerd 29.9.3, `kong:3.9.1` (sha256:76c14b93…, el mismo de REV-B2) construido desde `despliegue/kong/Dockerfile` con `CONFIG=kong.yml` y el entorno de `compose/base.yml`, Redis 7 y los `docker stop/kill/start/network disconnect`. **Fueron dobles declarados (regla 65)**: identidad (JWKS de una clave RSA sintética, no versionada) y las réplicas de aportes (Python). No hay PII ni tokens en la evidencia.

| ID | Veredicto | Comando del revisor | Salida (recortada) | Motivo |
|---|---|---|---|---|
| **H3.S3.M3** (failover) | **PASS** | `generar_gateway.py` + `git diff --exit-code`; build de `aportaya/kong:rev3`; `ronda.sh <n> stop\|kill` ×10 (4 clientes, 1 GET cada ~80 ms, sin reintentos en el cliente; 3 s de carga, `docker stop`/`kill` real de `aportes-2`, 25 s más, 50 GET después del healthcheck, `docker start` y espera por condición a HEALTHY) | diff 0 · admin: 15 × `"algorithm":"round-robin"` · stop: 1400/1400/1400/1252/1399 × 200 · kill: 1252/1399/1252/1141/1252 × 200 · **0 × 5xx, 0 errores de cliente, 0 binaryheap** · 50 GET después ×10 → 500 × 200 · `/health` → `aportes-2=DNS_ERROR` y vuelve a HEALTHY en 37–48 s · latencia máxima 6,05 s | Cumple el criterio (0 × 5xx después del healthcheck, y también durante). Se usó la config versionada, sin `sed` |
| H3.S3.M3, extra no pedido | PASS (0 × 5xx) con **observación** | `ronda.sh d1..d3 desconexion` (`docker network disconnect` de `aportes-2`) | 916/804/803 × 200 · **2 × `IncompleteRead`** (d1, d3) · log: `upstream timed out … while reading upstream` · 0 × 5xx · 0 binaryheap · latencia máxima 15,05 s | En una partición de red, una respuesta que ya tenía el 200 enviado queda truncada al vencer el read timeout (15 s) y no se puede reintentar. Kong la registra como 200. No es un 5xx ni es stop/kill. La evidencia del ejecutor (§C) no la registró. Queda como riesgo residual para el ADR (ver abajo) |
| ADR-059 §9 | PASS | `diff 8157201b..HEAD` del ADR contra REV-B2 §6.3/§6.4 y H3.S3.M3 ronda 3; `curl` de `raw.githubusercontent.com/Kong/kong/master/CHANGELOG.md` y de `…/3.9.1/kong/runloop/balancer/least_connections.lua`; `sed -n 110,122p binaryheap.lua` dentro de `kong:3.9.1` | «5 de 8» y «0 × 5xx con round-robin» coinciden · **no hay cita de issue ni de changelog**: el ADR dice que no la encontró · CHANGELOG 200, tiene las secciones 3.9.2–3.9.5 que nombra el ADR y 0 aciertos para `least.conn\|binaryheap` · `least_connections.lua:43 bh:update(addr, …)` · `binaryheap.lua:119 assert(pos >= 1 and …)` → con pos nil da exactamente «attempt to compare nil with number» | Es fiel, la búsqueda que declara existe y la causa cuadra con el código de 3.9.1. Observación: §9 no dice que en la ronda 3 el stop/kill del banco ya no discriminaba y que hizo falta `network disconnect` para reproducir el 500 de least-connections |
| P-B11 | PASS | `git diff 8157201b..HEAD --numstat -U0 -- planes/` y el grep de P-B8 | 5+/5−: `01:322`, `07:193`, `07:204`, `19:419`, `20:261` (las líneas de `pedidos/B.md`), y cada una solo agrega «[histórico: REEMPLAZADO por Kong — ADR-059…]» · grep: planes (5, todas marcadas) · ADR-050 (5, superada) · ADR-059 (5, describe el retiro) · `docs/auditoria-produccion/**` (31, auditoría 2026-09-21/22) · `docs/auditoria-recursos/01` (13, inventario de hashes de 2026-09/10) · 0 en código, guiones, compose, CI o catálogo | Solo se tocaron las 5 líneas autorizadas y el grep deja únicamente texto histórico y auditorías fechadas |
| H3.S2.M1 (regresión) | PASS | `generar_gateway.py`; `--verificar`; `test_generar_gateway.py` | gen 0 · diff 0 · verificar 0 · `Ran 16 tests … OK` | La aserción del algoritmo pasó de least-connections a round-robin: sigue la decisión, no se debilita |
| H3.S2.M3 (regresión) | PASS | curl sin token / basura / vencido / firma ajena / kid ajeno / token en query / válido | 401 ×6 · 200 `{"replica": "aportes-2", "path": "/pagos/proveedores"}` | — |
| H3.S3.M1/M2/M4 (regresión) | PASS | admin `/health`; 20 GET; `docker start` ×13 | 2 × HEALTHY · 10/10 · HEALTHY de nuevo en 37–48 s en cada ronda | — |
| H3.S4.M1 (regresión) | PASS | `config -q` de base, coolify, ensayo app + infra (entorno sintético); `generar_compose.py --coolify` + `git diff --exit-code` | 0 ×4 · 0 · 0 · gateway del ensayo = `aportaya/kong:test` sin `JAVA_TOOL_OPTIONS` | — |
| H3.S4.M3 / P-B8.M5 (regresión) | PASS (con el rojo preexistente) | `./gradlew -q projects`; Postgres 16 + `aplicar.sql`; `./gradlew build -x test --continue`; `./gradlew build -x test -x jacocoTestCoverageVerification` (una build a la vez) | 24 proyectos, 0 gateway · 463 tablas · `BUILD FAILED`, 15 FAILED, **todas `jacocoTestCoverageVerification`** · `BUILD SUCCESSFUL`, 305 tasks | Es el mismo rojo de REV-B2 §5. La ronda 3 no toca `servicios/`, `buildSrc/`, `comun-web/` ni `gradle.properties` |
| D3 completo | BLOCKED (ENVIRONMENT), comando OK | lectura de `evidencia/P-B8.txt` §11; `bash -n` de los dos guiones | 3 comandos exactos para la Mac + criterio · sintaxis 0 · `D3_DIR` con default | No se puede correr acá por PKIX (reproducido en la ronda 2). Tiene lo que pide el punto 5 |
| H3.S4.M4 (VPS) | A MEDIAS / BLOCKED (acceso), comando OK | lectura de `evidencia/H3.S4.M4.txt` | pasos 1–4 con build, redeploy, curl, newman y el rollback actualizado (l.49–52) | Sin acceso al VPS |
| H3.S2.M2/M4/M5, H3.S4.M2 | no re-ejecutados | `git diff 8157201b..HEAD --stat` | solo cambian `algorithm` en los YAML y el generador | La evidencia de la ronda 1 sigue valiendo para ese código (regla 30.4) |

### Chequeos de rechazo automático (ronda 3, `8157201b..da766829`)
Sin binarios agregados. Ningún test borrado, en skip ni con una aserción debilitada. Ningún archivo fuera del lote o de lo autorizado (las 5 líneas de P-B11). Sin PII ni secretos. El failover se hizo con contenedores apagados de verdad.

### Sobre el 22/23 de la entrega
Es consistente con lo que re-ejecuté: H3.S3.M3 y P-B8.M9 pasan a PASS. H3.S4.M4 sigue A MEDIAS por acceso y H3.S4.M5 queda fuera de la sesión por plan.

### Observaciones (no bloquean)
1. **Partición de red con una petición en vuelo**: una respuesta ya iniciada puede llegar truncada (200 + cuerpo incompleto) al vencer el `read_timeout` de 15 s. Conviene anotarlo en ADR-059 §9 o en los riesgos residuales, junto con la latencia de cola de 3–15 s durante el failover.
2. ADR-059 §9: agregar que en la ronda 3 la discriminación con least-connections hizo falta `network disconnect` (stop/kill no lo reprodujeron en ese banco).
3. Que `round-robin` no esquive réplicas lentas sigue en «confirmar con Pablo».

### No cubierto en la ronda 3
Servicios Spring reales detrás de Kong (el apagado ordenado real), el OTel Collector, el D3 con los 15 servicios, el VPS de TEST, el CI en GitHub, el contenido de docs.konghq.com (no resuelve desde la nube) y la búsqueda en los issues de GitHub de Kong (el acceso a GitHub de la sesión está limitado a este repositorio; se verificaron el CHANGELOG y el código fuente por raw.githubusercontent.com).

---

# Ronda 4 — REV-B4 · rama `claude/kong-b-gateway` @ `722b7df1` · 2026-12-03

> **VEREDICTO DEL LOTE, RONDA 4: FAIL (2 ítems).** El merge de la tanda 2, el ADR-060, el control de `X-Request-Id` en Kong y la regresión (401 y failover, 10 rondas reales con 0 × 5xx) pasan, y los re-ejecuté yo. Fallan dos cosas: **(1) H3.S4.M5**: las 6 bajas del MVP **no** dan 404 de Kong. Kong las reenvía por prefijo a `grupos` (llegaron al upstream en los 3 artefactos). **(2) H3.S2.M6**: los artefactos y el test están bien, y el test muerde (3 mutantes), pero **producción no usa su artefacto en ningún despliegue**: nadie construye la imagen con `CONFIG=kong.desplegado.yml`, y el `ARG CONFIG` por defecto del Dockerfile es `kong.yml`, que trae el simulador (falla en abierto). El 24/25 de la entrega no se sostiene: queda en **22/25** (M5 y M6 vuelven a `A MEDIAS`, y H3.S4.M4 sigue a medias).

- Evidencia literal: [`evidencia/REV-B4-revisor.txt`](../../evidencia/REV-B4-revisor.txt), §0 a §6. Fueron reales: dockerd 29.9.3, `kong:3.9.1` (sha256:76c14b93…, por mirror.gcr.io debido al 429 de Docker Hub), construido desde `despliegue/kong/Dockerfile` **con los tres artefactos** (`kong.yml` :8000, `kong.test.yml` :8001, `kong.desplegado.yml` :8002) y el entorno de `compose/base.yml`, Redis 7 y `docker stop`/`kill`/`start`. **Dobles declarados (regla 65)**: identidad (JWKS con una clave RSA sintética, no versionada) y todos los upstreams (eco Python que devuelve el path y el `X-Request-Id` recibidos). Sin PII ni tokens.

| ID | Veredicto | Comando del revisor | Salida (recortada) | Motivo |
|---|---|---|---|---|
| Merge tanda 2 | PASS | `git merge-base --is-ancestor e028d4479 HEAD`; `comm -23` entre `git diff --name-only e028d447 HEAD` y `...HEAD`; `git diff origin/claude/nice-mayer-29szbv...HEAD --stat` | ancestro: sí · **0** archivos de la tanda 2 distintos fuera de lo que tocó B · 95 archivos, todos del lote B (kong, compose, ensayos, CI, ADR, `docs/trabajo`, `plataforma/gateway` borrado, `planes/` P-B11) · `modelo.py`: B solo suma `REPLICAS_GATEWAY` | No se perdió nada de ningún lado. Nota: nice-mayer avanzó después del merge con 2 commits que solo agregan 3 evidencias `cierre-t2-*` de `docs/trabajo`. No se perdieron: todavía no se mezclaron |
| ADR-060 | PASS | `ls docs/Arquitectura`; `git diff e028d447 HEAD -- ADR-059*`; `git grep ADR-059 \| grep -iE 'kong\|gateway\|nginx\|…'`; `verificar_boveda.py` | ADR-059 = orden de cobro, diff vacío · 0 citas de Kong a ADR-059 fuera del histórico (evidencia, veredictos, pedidos) y de la descripción de la renumeración · `planes/` cita ADR-060 · `58 ADR · TODO OK`, exit 0 | — |
| X-Request-Id (reemplaza al nginx) | PASS | curl ×17 y socket crudo ×8 contra Kong real en los 3 artefactos; `ls kong/plugins` y `constants.lua` en la imagen; raw.githubusercontent `Kong/kong/3.9.1` | UUID, UUID en mayúsculas y 32 hex → se conservan (respuesta = upstream = cliente) · vacía, arbitraria, 31 o 33 hex, UUID con `g`, comillas/SQL, `<script>`, 5000 caracteres, 5000 hex, repetida, UTF-8 o TAB → UUID v4 generado, **el mismo en upstream y respuesta** · CR suelto, obs-fold y NUL → 400 de NGINX · LF o CRLF → la inyección queda como otra cabecera y el `X-Request-Id` válido se conserva · `pre-function` y `correlation-id` están en el bundle de 3.9.1 (repo Apache-2.0, OSS) · `untrusted_lua = sandbox` | Cumple los tres niveles. Ningún valor sin validar llega al upstream ni vuelve reflejado. **docs.konghq.com: BLOCKED** (proxy 403/ENOTFOUND). Se verificó contra el código del tag 3.9.1 y contra el runtime |
| **H3.S4.M5** | **FAIL** | `generar_gateway.py` + `git status`; `--verificar`; `test_generar_gateway.py`; curl con token de las 8 altas y las 6 bajas en `:8000/:8001/:8002` | gen 0, sin diff · verificar 0 · 21 tests OK · **altas 8/8 → 200 del upstream** ×3 artefactos · **bajas 6/6 → 200 del upstream `grupos`** (p. ej. `POST /grupos/{id}/sorteo → UPSTREAM path=/grupos/{id}/sorteo`) ×3 artefactos · **0 × 404 de Kong** | El criterio de la ronda es «bajas → 404 de Kong». Kong enruta por prefijo de servicio (`/grupos(?:/.*)?`, `/turnos…`), así que una operación retirada sigue llegando al servicio. El ejecutor cambió el criterio sin registrarlo como ambigüedad: según `altas_bajas.py`, «llega por prefijo al servicio, que responde 410/404». **Qué lo destraba**: (a) una route de bloqueo por cada baja en `generar_gateway.py`, sin service y con `request-termination` 404, como la del simulador, más un test y curl; o (b) que el orquestador acepte por escrito «baja = 410 del servicio» y se demuestre con `grupos` real detrás |
| **H3.S2.M6** | **FAIL** (artefactos y test PASS, cableado de producción FAIL) | curl con y sin token de 5 rutas del contrato y 8 variantes; 3 mutantes en un worktree de HEAD; `git grep 'kong\.(test\|desplegado)\.yml\|CONFIG'` | producción: **5/5 del contrato y `/qr/simulador`, `//`, `/./`, `%73` → 404 «no Route matched»**, `/qr/ordenes` → 401/200 · test y local: las mismas rutas → 401 sin token y 200 con token · mutante A (route agregada a mano en la copia de `kong.desplegado.yml`): `--verificar` exit 1 y `test_lo_versionado_esta_al_dia` FAIL · B (`produccion` en `ENTORNOS_CON_SIMULADOR`): 2 FAIL, entre ellos `test_produccion_no_tiene_ninguna_ruta_del_simulador` · C (sin el bloqueo 404): los mismos 2 FAIL · local `base.yml:236 kong.yml` · TEST `kong.test.yml` en `reconstruir-si-cambio.sh:140` y `construir_imagenes.sh:35` · **producción: ningún guion, workflow ni manifiesto usa `kong.desplegado.yml`** (solo el comentario en `Dockerfile:9`). `infra.yml:75` y `generar_k8s.py:338` emiten `aportaya/kong:${VERSION}` sin build. **`Dockerfile:13 ARG CONFIG=kong.yml`** | Falta el criterio «cada entorno usa su artefacto en el compose o despliegue» para producción. Además, el default del Dockerfile falla en abierto: un `docker build` sin `--build-arg` (justamente lo que falta cablear) produce la config local, con la pasarela simulada. **Qué lo destraba**: Dockerfile sin default, o con `kong.desplegado.yml` (base.yml ya pasa `kong.yml` explícito); el build de producción cableado o declarado BLOCKED junto con P-B10 y su comando; y un chequeo que falle si la imagen de producción trae el simulador |
| Regresión 401 | PASS | curl en `:8000/:8001/:8002`: sin token, basura, vencido, firma ajena, kid ajeno, firma alterada en el medio, `alg:none`, token en query y válido | 401 ×8 y 200 en los 3 artefactos | — |
| Regresión failover (H3.S3.M3) | PASS | `ronda.sh n stop\|kill`: 4 clientes, 1 GET cada 80 ms, `docker stop`/`kill` real de `aportes-2` a t+3 s, 28 s de carga, 50 GET después, `docker start` y espera por condición a HEALTHY. Admin: `round-robin` | stop: 1036/833/876/1050/874 × 200 · kill: 1007/863/1026/998/1009 × 200 · **0 × 5xx en las 10 rondas** · 50/50 × 200 después, en cada una · HEALTHY de nuevo en 38–51 s · latencia máxima 6,04 s · 0 binaryheap | La ronda 5 de stop dio 1356 × 401 porque **venció mi token sintético** (TTL de 600 s, TEST_BUG del banco). Se repitió como 5b con TTL de 3 h. No es 5xx ni falla del lote |
| H3.S4.M1 (regresión) | PASS | `compose config -q` de base y coolify; `generar_compose.py --coolify` + `git diff --exit-code` | 0 · 0 · 0 | — |
| H3.S4.M4 (VPS) | A MEDIAS / BLOCKED (acceso) | — | sin cambios | Sin acceso al VPS |

### Chequeos de rechazo automático (ronda 4)
Sin binarios agregados. Ningún test borrado, en skip ni con una aserción debilitada: 16 → 21 tests y la aserción del algoritmo sigue igual. Ningún archivo fuera del lote o de lo autorizado: 95 archivos contra nice-mayer, todos de B. Sin PII ni secretos en la evidencia.

### Sobre el 24/25 de la entrega
No se sostiene. H3.S4.M5 (bajas) y H3.S2.M6 (cableado de producción) vuelven a `A MEDIAS`: **22/25**.

### Observaciones (no bloquean)
1. Producción: `/qr/SIMULADOR/…` y `/qr/simulador%2F…` no caen en el bloqueo, pasan al prefijo `/qr` de aportes. No coinciden con el controlador del simulador (Spring distingue mayúsculas, y el firewall rechaza `%2F`), pero dependen del servicio. Un bloqueo `(?i)` lo cerraría en el borde.
2. La route de bloqueo hace que el artefacto de producción contenga el *texto* `/qr/simulador`. Lo tomo como cumplimiento por intención (ninguna route reenvía), en línea con la ambigüedad que declaró el ejecutor. Si el orquestador lo quiere literal, va a hacer falta otro mecanismo que no abra el prefijo `/qr`.
3. Las 2 evidencias `cierre-t2-*` que nice-mayer agregó después del merge todavía no están en B.

### No cubierto en la ronda 4
`grupos` y `aportes` reales detrás de Kong (no se vieron el 410 de las bajas ni el 404 por `@Profile`), el D3 con los 15 servicios, el VPS de TEST, el CI en GitHub, la doc web de Kong (bloqueada en la sesión), más de 100 cabeceras para `X-Request-Id` y `./gradlew build` (B6 no toca `servicios/`).

---

# Ronda 5 — REV-B5 · rama `claude/kong-b-gateway` @ `137e3459` · 2026-12-03

> **VEREDICTO DEL LOTE, RONDA 5: FAIL (1 ítem: H3.S2.M6).** Re-ejecuté todo yo. Pasan: H3.S4.M5 con el criterio corregido (36/36 × 404 `AP-VAL-05` del `grupos` **real**, compilado de esta rama, y 0 × 404 de Kong), el merge de dev (solo archivos de B, lockfiles iguales a dev, bóveda TODO OK) y la regresión (401 ×9 casos, `X-Request-Id`, failover 3/3 con 0 × 5xx). El cierre en falla de H3.S2.M6 (el default del Dockerfile es el artefacto de producción) **pasa**. Lo que falla es el bloqueo endurecido y el test, con variantes y mutantes míos: **(1)** en producción, `/api/v1%2Fqr%2Fsimulador…` da **500 sin token** en lugar de 404, y `%2F` es justamente uno de los casos que pide el criterio; **(2)** hay 6 variantes de recorrido de directorios (`..;`, `%2e%2e;`, `..%3B`, `..%2F`, `x%2F..%2F`, `x%5C..%5C`) que pasan el bloqueo y **llegan a aportes**; **(3)** 3 mutantes de producción con la pasarela simulada **sobreviven** al test. El 24/25 no se sostiene: queda **23/25** (H3.S2.M6 vuelve a `A MEDIAS`, y H3.S4.M4 sigue a medias).

- Evidencia literal: [`evidencia/REV-B5-revisor.txt`](../../evidencia/REV-B5-revisor.txt), §0 a §10, más el banco propio en `evidencia/banco-r5/`. Fueron **reales**: Kong 3.9.1 ×3 (`:8002` construido **sin** `--build-arg`), Redis 7, Postgres 16 con `sql/aplicar.sql`, Kafka 3.8.1 y `grupos`, que es el bootJar de esta rama con readiness UP. **Dobles declarados (regla 65)**: identidad (JWKS con una clave RSA sintética) y aportes con el resto de los upstreams (eco). Sin PII ni tokens.

| ID | Veredicto | Comando del revisor | Salida recortada | Motivo |
|---|---|---|---|---|
| Ventana de quietud | — | `git fetch` + `git log -1` | último commit 15:12:41Z, sin commits nuevos a 15:24Z | Recién ahí se verificó |
| **H3.S2.M6**: falla cerrado (default) | PASS | `docker build -f despliegue/kong/Dockerfile despliegue/kong` (sin args) + `cmp` de `/opt/aportaya/kong.yml` | `cmp con kong.desplegado.yml: IGUAL` · las 19 variantes que caen en el bloqueo y `/qr/simulador` dan 404 en `:8002` · `/qr/ordenes` y `/qr/simuladores` van a aportes | El default es el de producción |
| **H3.S2.M6**: bloqueo endurecido | **FAIL** | 31 variantes propias, POST con token, `curl --path-as-is` contra `:8000/:8001/:8002` | Producción: mayúsculas, `%53…%52` (todo codificado y en mayúsculas), `sim%75lador`, `simulado%72`, `%2e/`, `%2E%2E/qr/`, `x/%2e%2e/`, `%09`, `%20`, `%3B`, `%23`, `%252e%252e`, `%25%37%33` → 404 · **`/api/v1%2fqr%2fsimulador` → 500** · **`/qr/x/..;/simulador`, `/qr/x/%2e%2e;/simulador`, `/qr/x/..%3B/simulador`, `/qr/x/..%2Fsimulador`, `/qr/x%2F..%2Fsimulador`, `/qr/x%5C..%5Csimulador` → 200 desde aportes** (el eco recibe ese path) | (1) **500**: el `request-transformer` global (prioridad 801, `uri = $(uri_captures.camino)`) corre antes que el `request-termination` de la route de bloqueo (prioridad 2). Con `%2f` justo después de `/api/v1`, `camino` no empieza con `/` → `path must start with /` → 500. Solo pasa en `kong.desplegado.yml`, **sin token** y **4/4** formas; en local y test es 404. Una entrada inválida da 5xx en el borde de producción (regla 96.2.4; además ensucia las alertas de 5xx). (2) Recorrido de directorios: Kong no resuelve `..;` ni `..` con un separador codificado, así que el bloqueo, anclado a `qr/simulador`, no las ve. Hoy no se abre nada, por dos capas del servicio: el controlador es `@Profile({"local","test"})` y Spring Security trae `StrictHttpFirewall`. Pero ADR-060 §12 dice que lo corta en el borde, y con `x%2F..%2F` no es así |
| **H3.S2.M6**: el test muerde | **FAIL** (parcial) | 9 mutantes propios en un worktree de HEAD | **Mueren** (1 FAIL): default → `kong.test.yml` · workflow nuevo `-t aportaya/kong:${{ github.sha }}` con `kong.test.yml` · `construir_produccion.sh` con `kong.yml` · `--build-arg` antes de `-f` · bloqueo sin `(?i)`. **Sobreviven** (23 OK): compose de producción `aportaya/kong:1.4.0` + `CONFIG: kong.test.yml` con `dockerfile:` entre `context` y `args` · el mismo con `args: ["CONFIG=kong.test.yml"]` · `docker build … --build-arg=CONFIG=kong.test.yml -t aportaya/kong:1.4.0` · `base.yml` con `args:` vacío (la build local desaparece del inventario sin aviso) | El inventario de `_construcciones_de_kong` depende del orden de las claves y de una sola forma de escribir `--build-arg`. Tres formas habituales de construir una imagen de **producción con el simulador** pasan el test en verde. El 4.º sobreviviente falla en la dirección segura (local recibe el default de producción), pero muestra que una build puede desaparecer en silencio |
| **H3.S4.M5** | **PASS** | `generar_gateway.py` + `git status` + `--verificar`; grep de altas y bajas en los 3 artefactos; 13 operaciones (POST/PUT/GET/DELETE/PATCH, UUID propios) con `grupos` REAL detrás de Kong real ×3 | gen 0 · diff 0 · verificar 0 · bajas: 0 líneas con `revelacion`, `permutas`, `subastabilidad`, `elegibilidad-para-subasta` o `traspasos-por-subasta`; las 4 de `sorteo` son `/grupos/sorteos/{id}/paquete` y `/publico/sorteos/…` (vigentes) · altas: prefijos `/entregas`, `/desembolsos` y `/cuentas-bancarias` → entregas, `/reputacion` → transparencia, `/billetera/retiros` explícita (sensible) · **36/36 × 404 `AP-VAL-05` con `trazaId` = mi `X-Request-Id`**, 0 × «no Route matched», 39/39 × 401 sin token, control `/detalle` → 422 `AP-CU69-14` ×3 | Cumple el criterio corregido. `grupos` es real: la lógica de negocio responde el 422 del control |
| Merge de dev | PASS | `git merge-base --is-ancestor origin/dev HEAD`; `git diff --name-only origin/dev...HEAD`; `git diff --name-only origin/dev HEAD \| grep lock`; `verificar_boveda.py` | ancestro sí (`fc627d869`) · 109 archivos, todos de B o de sus ampliaciones registradas · lock: solo `plataforma/gateway/gradle.lockfile` (borrado con el módulo) · `58 ADR · TODO OK` · `modelo.py`: solo `+REPLICAS_GATEWAY` | — |
| Regresión 401 | PASS | curl en los 3 artefactos: sin token, basura, vencido, firma ajena, kid ajeno, `alg:none`, firma alterada en el medio, **confusión HS256 con la JWKS como secreto**, token en query y válido | 401 ×9 y 200 en los 3 | — |
| Regresión X-Request-Id | PASS | 11 casos propios ×3 (`../../etc/passwd`, `${jndi:…}`, `0x` + 32 hex, UUID corto, UUID con `,x`, dos cabeceras, minúsculas, sin cabecera) | Válidos (UUID, 32 hex, nombre en minúsculas) → se conservan en la respuesta y en el upstream · los inválidos y las dos cabeceras → UUID nuevo, el mismo en la respuesta y en el upstream | — |
| Regresión failover | PASS | `carga.py` (4 clientes, ~80 ms, sin reintentos) 30 s, `docker stop r5-aportes-2` a t+3 s, 50 GET después, `docker start` y espera por condición a HEALTHY. Admin: `round-robin` | ronda 1: 1315 × 200 · ronda 2: 1500 × 200 · ronda 3: 1315 × 200 · **0 × 5xx** · 50/50 después ×3 · HEALTHY de nuevo en 46 s ×3 · 0 binaryheap | — |
| CI del head | ver § CI abajo | `gh api …/actions/runs/47135820428/jobs` | — | — |
| H3.S4.M4 (VPS) | A MEDIAS / BLOCKED (acceso) | — | sin cambios | — |

### Qué destraba el PASS de H3.S2.M6
1. **500 → 404**: que la route de bloqueo no pase por el `request-transformer` global. Por ejemplo, un `request-transformer` por service en vez de global, o una captura `camino` que siempre empiece con `/`. Agregar `/api/v1%2Fqr%2Fsimulador` y `/api/v1%2fqr/simulador` al test y a la prueba contra Kong real, **sin token**.
2. **Recorrido de directorios**: rechazar en el borde de producción, bajo `/qr` (o en todo `/api/v1`), todo segmento `..` seguido de `;` o de un separador codificado (`%2F`, `%5C`, `%3B`), o directamente todo `%2F`/`%5C`/`;` en el path. Probarlo con las 6 variantes de §3.
3. **Test**: que el inventario reconozca `--build-arg=CONFIG=…`, `args` en forma de lista y `build:` con cualquier orden de claves (mejor leer los compose con `yaml.safe_load` que con regex). Que falle si una `build:` de `context: …kong` queda sin clasificar. Los 4 mutantes sobrevivientes de §5 tienen que morir.

### CI del head (`137e34591`, run 47135820428)
| Job | Resultado |
|---|---|
| Detectar impacto · Contratos · Bóveda y esquema · Dependencias, secretos e imagen · Formato y compilación · Base efímera · OSV-Scanner · bootJar y docker build | success |
| Bóveda, esquema, semillas y despliegue (workflow aparte, con el paso 6k de Kong) | success |
| **Los cinco corredores** · Frontend · Punta a punta · goldens · iOS | **cancelled**: los cancelaron los pushes posteriores, primero el de este veredicto (`acfd574f9`, solo docs) y después el de la ronda 6 del ejecutor (`3dda0b499`, 15:41Z). El run de `acfd574f9` (47140903342) también quedó cancelado |

**BLOCKED, no FAIL**: «Los cinco corredores» no llegó a terminar sobre este código, así que no hay ningún rojo que clasificar. No lo re-ejecuté porque la rama ya avanzó (ronda 6) y un re-run del SHA viejo competiría con la CI del ejecutor. Ese job lo tiene que mirar REV-B6 sobre el head nuevo.

### Chequeos de rechazo automático (ronda 5)
Sin binarios agregados. Ningún test borrado, en skip ni con una aserción debilitada (21 → 23 tests). Ningún archivo fuera del lote. Sin PII ni secretos en la evidencia, que tiene 0 tokens (`grep -c eyJ` → 0).

### No cubierto en la ronda 5
aportes **real** detrás de Kong. No se demostró que las 6 variantes de recorrido de directorios lleguen al controlador del simulador; según el código, `@Profile` y `StrictHttpFirewall` las frenarían, pero no se ejercitó. Tampoco se cubrieron identidad real (JWKS sintético), el D3 con los 15 servicios, el VPS de TEST, `construir_produccion.sh` (cubierto por el build sin args y por el mutante), ni la publicación de la imagen a un registro.

---

# Ronda 6 — REV-B6 · rama `claude/kong-b-gateway` @ `6ca2f11ac` (código = `e165fb2b1`) · 2026-12-03

> **VEREDICTO DEL LOTE, RONDA 6: FAIL (1 ítem: el test del inventario de construcciones de H3.S2.M6).** Re-ejecuté todo yo contra Kong 3.9.1 real, con la imagen de producción construida **sin argumentos**, y usé como control la de `137e34591` (la que REV-B5 dio FAIL). Pasan los 3 puntos de REV-B5. (1) Los dos caminos `%2F`/`%2f` sin token dan 404 en lugar de 500, y las 6 variantes de recorrido dan 404 (el control reproduce 8 × 500 y 6 casos que llegan a aportes, así que la prueba discrimina). (2) Los 4 mutantes vivos de §5 mueren. (3) 41 variantes nuevas mías dan **0 llegadas al upstream y 0 × 5xx**. Lo legítimo queda igual que antes: 25 de 25 rutas, sin diferencias. También pasan la regresión, las bajas con `grupos` **real** (36/36 × 404 `AP-VAL-05`), los 401, `X-Request-Id` y el failover (2 corridas reales, 0 × 5xx). **Falla el punto 4: de 9 mutantes nuevos del inventario, 6 sobreviven al test** y cada uno construye de verdad una imagen de producción con la pasarela simulada. Uno de ellos (R6-4) lo frena el paso 6k de la CI; **5 no los frena ningún control**. Conteo: **24/25** de la entrega → **23/25** (H3.S2.M6 vuelve a `A MEDIAS`; H3.S4.M4 sigue a medias).

- Evidencia literal: [`evidencia/REV-B6-revisor.txt`](../../evidencia/REV-B6-revisor.txt) §0–§9, con el banco en `evidencia/banco-r6/`. Fueron **reales**: Kong ×4 (`:8002` = `docker build` **sin** `--build-arg`, `cmp` IGUAL a `kong.desplegado.yml`; `:8003` = producción de `137e34591`), Redis 7, Postgres 16 (`sql/aplicar.sql`, 466 tablas), Kafka 3.8.1, `grupos` (bootJar de esta rama, readiness UP) y `docker stop/start`. **Dobles declarados (regla 65)**: identidad (JWKS sintético), aportes y el resto de los upstreams (`eco.py`). Sin PII ni tokens (`grep -c eyJ` → 0).

| ID | Veredicto | Comando del revisor | Salida recortada | Motivo |
|---|---|---|---|---|
| Ventana de quietud | — | bucle `git fetch` cada 60 s | último commit 16:49:30Z; sin commits nuevos a 16:59:59Z | — |
| Generador / test (base) | PASS | `generar_gateway.py` + `git diff --exit-code` + `--verificar` + `test_generar_gateway.py` | gen 0 · diff 0 · verificar 0 · `Ran 24 tests … OK` | — |
| **H3.S2.M6 · punto 1a** (500 → 404) | **PASS** | `ataque.py casos-punto1.tsv` (socket crudo) en `:8002` y `:8003`; GET/POST/HEAD/OPTIONS, sin y con token | `:8002`: `/api/v1%2Fqr%2Fsimulador` y `/api/v1%2fqr/simulador` → **404 ×16** (8 sin token, 8 con token) · `:8003` antes: **500 ×16** «An unexpected error occurred» | Corregido, y la prueba discrimina |
| **H3.S2.M6 · punto 1b** (recorrido) | **PASS** | las 6 de REV-B5 §3, sin y con token, en `:8002`/`:8003` | `:8002`: 6/6 → 404 de Kong, 0 al upstream · `:8003`: 6/6 → 200 con token desde `aportes` (`path=/qr/x/..;/simulador/…`) | Corregido, y la prueba discrimina |
| **H3.S2.M6 · punto 1c** (4 mutantes de §5) | **PASS** | `mutantes.sh` R5-4, R5-6, R5-7, R5-9 (worktree limpio por mutante) | 4/4 **MUEREN** (`FAILED`) | — |
| **H3.S2.M6 · punto 2** (ataque propio) | **PASS** | `ataque.py casos-punto2.tsv`: **41 variantes nuevas** por socket crudo, sin y con token: overlong `%c0%af`/`%c0%ae`/`%e0%80%af`, `%u002f`/`%u2215`, `%ef%bc%8f` (／), `%c5%bf` (ſ), `\` crudo, `//` interno y al principio, `simulador.`/`..`, `qr.`, `/Api/V1/Qr/Simulador`, `/API/v1`, matrices `;jsessionid=`/`qr;v=1`/`v1;v=1`, `#` crudo, `#/../`, `%23`, `%53im%55LaDoR`, triple codificación `%25%32%35%37%33`, `%00`, `%0d%0a`, `x/y/../../`, `%2e./`, `%2e%2e/qr/`, forma absoluta `http://…` (también con `%73`), HTTP/1.0 sin Host, GET/POST/PUT/PATCH/DELETE/HEAD/OPTIONS y preflight CORS | `:8002`: **0 llegadas al upstream, 0 × 5xx** (404 de Kong; 400 de NGINX para `%u…` y `%00`) · access log de `:8002`: 0 × 5xx · `:8003` (antes): también 0/0 · en `:8000/:8001` 42 llegan (simulador a propósito) y 0 × 5xx | Observaciones abajo (1 y 2) |
| **H3.S2.M6 · punto 3** (legítimas) | **PASS** | `legitimas.py` (8 altas + **15 operaciones al azar**, semilla 1392747851, universo 393 operaciones enrutadas por `kong.yml`) + `/qr/ordenes` y `/qr/simuladores`; `compara.py` `:8002` vs `:8003`: sin token, con token y preflight con origen permitido y ajeno | 25/25: sin token **401**, con token **200** con el path **intacto** en el upstream, preflight 200 con `ACAO` solo para el origen permitido · **0 diferencias con antes** · 0 × 400/404 de Kong | — |
| **H3.S2.M6 · punto 4** (mutantes propios del inventario) | **FAIL** | `mutantes.sh` R6-1…R6-9 + `mutante-r6-3b.sh`; los sobrevivientes además **construidos con docker real** y su `/opt/aportaya/kong.yml` comparado | **Mueren 3**: R6-7 (build en un ancla YAML), R6-8 (Makefile en `despliegue/kong`), R6-9 (`CONFIG=… docker build --build-arg CONFIG`). **Sobreviven 6** (`Ran 24 tests … OK`), y todos dan una imagen de producción **= `kong.test.yml`, con 5 routes que reenvían el simulador**: **R6-1** `docker image build … --build-arg CONFIG=kong.test.yml -t aportaya/kong:1.4.0` · **R6-2** `docker --context produccion build …` · **R6-3b** workflow con `docker/build-push-action`, `context: ${{ github.workspace }}/despliegue/kong`, `build-args: CONFIG=kong.test.yml`, `tags: aportaya/kong:${{ github.sha }}` · **R6-4** Dockerfile con `ARG CONFIG=kong.desplegado.yml` intacto y `COPY kong.test.yml` fijo · **R6-5** segundo `ARG CONFIG=kong.test.yml` antes del `COPY` (el test lee solo el primero) · **R6-6** `despliegue/kong/docker-bake.hcl` (`buildx bake`, exit 0). R6-3 (`context: .`) quedó **descartado** porque no construye. Contra el otro control del lote (`construir_produccion.sh`, paso 6k): R6-4 → exit 1 (**lo frena**); R6-5 → exit 0 (lo deja pasar: 6k construye con `CONFIG` explícito, y la imagen sin args trae `kong.test.yml`) | El inventario solo reconoce `docker [buildx] build` pegado, `build:` de compose y `context:` que el regex de texto ve. Quedan fuera: la forma larga del CLI, las opciones globales, `buildx bake`, la acción oficial de build en workflows y la integridad del Dockerfile más allá del primer `ARG`. **Cinco formas reales de construir producción con la pasarela simulada (R6-1, R6-2, R6-3b, R6-5, R6-6) pasan todos los controles en verde** |
| **H3.S4.M5** (regresión) | PASS | `bajas_grupos.sh` con **`grupos` REAL** detrás de Kong real ×3 (`:8002` sin args), `X-Request-Id` propio | **36/36 × 404 `AP-VAL-05` «Esa ruta no existe.»** con `trazaId` = el rid enviado · 0 × «no Route matched» · 39/39 × 401 sin token · control `GET /grupos/{id}/detalle` → 422 `AP-CU69-14` ×3 | — |
| Regresión 401 | PASS | `regresion401_rid.sh` en `:8000/:8001/:8002`: sin token, basura, vencido, firma ajena, kid ajeno, `alg:none`, firma alterada en el medio, HS256 con la JWKS como secreto, token en query y válido | 401 ×9 y 200 en los 3 | — |
| Regresión X-Request-Id | PASS | 8 casos en `:8002` | UUID, UUID en mayúsculas y 32 hex → se conservan en la respuesta y en el upstream · `../../etc/passwd`, `${jndi:…}`, UUID corto, `<b>` y sin cabecera → UUID nuevo, **el mismo** en la respuesta y en el upstream | — |
| Regresión failover | PASS | `failover.sh`: `carga.py` (4 clientes, ~80 ms) 30 s, `docker stop r6-aportes-2` a t+3 s, 50 GET con la réplica caída, `docker start` y espera **por condición** (conteo por target) a HEALTHY. Admin: `round-robin` | corrida 1: 1500 × 200 (325 en aportes-2 antes del stop) · corrida 2: 1352 × 200 · **0 × 5xx**, 0 binaryheap · 50/50 × 200 con `aportes-2=DNS_ERROR` · HEALTHY de nuevo a t+46 s y t+45 s | La primera tanda se descartó por un TEST_BUG de mi banco (la espera contaba el `health` del upstream entero) y se repitió |
| CI del head | ver § CI abajo | `gh api …/runs/47148947536/jobs` | — | — |
| H3.S4.M4 (VPS) | A MEDIAS / BLOCKED (acceso) | — | sin cambios | — |

### Qué destraba el PASS de H3.S2.M6 (ronda 7)
1. **Inventario por estructura, no por la forma del texto**: (a) cualquier invocación de `docker` cuyo subcomando efectivo sea `build`, `image build`, `buildx build` o `buildx bake`, con opciones globales (`--context`, `-H`, `--config`, `--log-level`) entre medio; (b) `*.hcl` y `docker-bake.json` en las fuentes, con `context`/`args`/`tags` por target; (c) en workflows, los pasos `docker/build-push-action` (`with.context`, `with.file`, `with.build-args`, `with.tags`); (d) que el criterio de `SIN-CLASIFICAR` cuente **escalares del YAML ya parseado** que terminen en `despliegue/kong` o `kong/Dockerfile`, en lugar del regex de texto (`${{ … }}` lleva espacios). R6-1, R6-2, R6-3b y R6-6 tienen que morir.
2. **Dockerfile**: exigir **un solo** `ARG CONFIG` y que el `COPY` a `/opt/aportaya/kong.yml` use `${CONFIG}`. O mejor: que la CI construya la imagen **sin argumentos** y compare su config con `kong.desplegado.yml`, que es lo mismo que hace `construir_produccion.sh` pero sin `--build-arg`. R6-4 y R6-5 tienen que morir.

### CI del head
`6ca2f11ac` solo cambia `entregas/B.md` y no dispara la CI. El código es `e165fb2b1`: run 47148947536 «CI» y 47148945500 «Bóveda, esquema, semillas y despliegue».

| Job (run 47148947536, intento 2 lanzado por el revisor con `rerun-failed-jobs`) | Resultado |
|---|---|
| Detectar impacto · Formato, reglas propias y compilación · Contratos · Bóveda y esquema · Base efímera · Dependencias, secretos e imagen · OSV-Scanner · bootJar y docker build · **Los cinco corredores** | success (en los intentos 1 y 2) |
| Bóveda, esquema, semillas y despliegue (run 47148945500, con el paso 6k de Kong) | success |
| **Frontend — Flutter y Angular** | **failure en los 2 intentos**, siempre en el mismo test: `apps/backoffice/e2e/catalogo-gobierno.e2e.ts:143`, `page.evaluate: AbortError: The user aborted a request` en la **línea 151** (`document.getAnimations()…finished`), con su retry. Es el flaky conocido del MVP que nombra el encargo. **Ajeno al lote B**: `git diff --name-only origin/dev...HEAD -- apps packages` → 0 archivos. Lo re-corrí una vez, como dice el encargo, y lo anoto. Ojo: falló 4 de 4 veces (2 intentos × retry). En este SHA se comporta como rojo determinista, no como intermitente, y quien sea dueño del backoffice tiene que clasificarlo |
| Punta a punta · goldens · iOS | skipped (por la regla de la CI) |

### Observaciones (no bloquean)
1. Las variantes UTF-8 inválidas (overlong `%c0%af`, `%c0%ae`, `%e0%80%af`) dan 404, pero cada una deja una línea `[error]` en el log de Kong (`atc.lua:479 router returned an error: invalid utf-8 sequence`). Un cliente puede inflar el log de errores y disparar alertas que miren `[error]` sin provocar ningún 5xx. Le conviene a la observabilidad del lote D.
2. Un preflight CORS sobre `/api/v1/qr/simulador/…` (y sobre `..;`) en producción da **200 con `ACAO`**: el plugin `cors` global responde antes del `request-termination` de la route de bloqueo. No llega al upstream y no expone nada, pero el borde no dice «no existe» en ese caso.
3. Con `docker stop`, el target vuelve a HEALTHY a los 45–46 s. Coincide con lo que ya registraron B5 y B7.

### Chequeos de rechazo automático (ronda 6, `137e34591..6ca2f11ac`)
Sin binarios agregados. Ningún test borrado, en skip ni con una aserción debilitada (23 → 24 tests). Ningún archivo fuera del lote. Sin PII ni secretos (`grep -c eyJ` → 0 en la evidencia de B8 y en la mía).

### Sobre el 24/25 de la entrega
No se sostiene. H3.S2.M6 vuelve a `A MEDIAS`, así que queda en **23/25**. **Qué anda**: el bloqueo del borde de producción, con 0 llegadas y 0 × 5xx en 55 variantes de ataque, el cierre en falla por default y los 4 mutantes de REV-B5. **Qué no anda**: el test del inventario, porque deja pasar 5 formas reales de construir producción con la pasarela simulada. **Qué falta**: «Qué destraba» 1 y 2, arriba.

### No cubierto en la ronda 6
aportes e identidad **reales** detrás de Kong (los dos fueron dobles). Por eso no se ejercitó qué haría Spring con las variantes que Kong ya corta; hoy no llega ninguna. Tampoco el D3 con los 15 servicios, el VPS de TEST ni la publicación de la imagen a un registro. El paso 6k de la CI no lo corrí entero: solo `construir_produccion.sh` sobre los mutantes R6-4 y R6-5. Más de 100 cabeceras en `X-Request-Id` tampoco se probó.

---

# Ronda 7 — REV-B7 · rama `claude/kong-b-gateway` @ `2884d4c83` (código = `a2990dcce`) · 2026-12-03

> **VEREDICTO DEL LOTE, RONDA 7: FAIL (1 ítem: H3.S2.M6, el inventario de construcciones de producción).** Re-ejecuté todo yo. **Pasan:** los 12 mutantes de REV-B6 y de B9 (12/12 mueren, y los 12 sobreviven al test viejo `6744d91bd`); el control del artefacto real del punto 2 (con el default del Dockerfile en `kong.test.yml`, el paso 6k queda en **rojo**, exit 1; restaurado vuelve a **verde**, exit 0); y la regresión completa contra Kong real con la imagen de producción construida **sin argumentos**: 113 variantes de ataque de las rondas 5 y 6 con **0 llegadas y 0 × 5xx**, las bajas con `grupos` **real** (36/36 × 404 `AP-VAL-05`), las 8 altas, 401 ×9, `X-Request-Id` y el failover (2 corridas, 0 × 5xx). **Falla:** de mis 9 mutantes nuevos de construcción, **6 sobreviven al test y al 6k**, y cada uno construye de verdad una imagen de producción con la pasarela simulada (10 líneas `simulador` en su `kong.yml`). Uno de ellos, desplegado con `APORTAYA_ENTORNO=produccion`, **reenvía `POST /api/v1/qr/simulador/…` a aportes (200)**: ni el test, ni el 6k, ni el arranque lo frenan. Conteo: **24/25** de la entrega → **23/25** (H3.S2.M6 vuelve a `A MEDIAS`; H3.S4.M4 sigue a medias).

- Evidencia literal: [`evidencia/REV-B7-revisor.txt`](../../evidencia/REV-B7-revisor.txt) §0–§10, con el banco en `evidencia/banco-r7/`. Fueron **reales**: Kong 3.9.1 ×4 (`:8002` = `docker build` **sin** `--build-arg`, `cmp` IGUAL a `kong.desplegado.yml`; `:8003` = producción de `137e34591` como control), Redis 7, Postgres 16 (`sql/aplicar.sql`, 466 tablas), Kafka 3.8.1, `grupos` (bootJar de esta rama, readiness UP) y `docker stop/start`. **Dobles declarados (regla 65)**: identidad (JWKS sintético), aportes y el resto de los upstreams (`eco.py`). Sin PII ni tokens.

| ID | Veredicto | Comando del revisor | Salida recortada | Motivo |
|---|---|---|---|---|
| Ventana de quietud | — | bucle `git fetch` cada 120 s | último commit 19:00:08Z; sin commits nuevos a 19:12:02Z (714 s) | — |
| Base (generador, test, 6k) | PASS | `generar_gateway.py` + `git status` + `--verificar` + `test_generar_gateway.py` + `kong config parse` ×3 + `construir_produccion.sh ci` | diff vacío · verificar 0 · `Ran 24 tests … OK` · `parse successful` ×3 · `OK: aportaya/kong:ci trae kong.desplegado.yml` | — |
| **H3.S2.M6 · R6-1…R6-6 y B9-1…B9-6** | **PASS** | `banco-b9/mutantes.sh` con W = HEAD y W0 = `6744d91bd` | **12/12 MUEREN** en el test nuevo · los 12 **SOBREVIVEN** al viejo (el test discrimina) · cada uno construye de verdad una imagen con **10** líneas `simulador` · el 6k además frena los 5 de Dockerfile (R6-4, R6-5, B9-3, B9-4, B9-6 → exit 1) | Los puntos 1a–1d y 2 de REV-B6 están cerrados para las formas que se nombraron |
| **H3.S2.M6 · mutantes propios (punto 1 del encargo)** | **FAIL** | `banco-r7/mutantes-r7.sh`: worktree limpio por mutante, test, imagen construida de verdad como la construiría el mutante, y `construir_produccion.sh` | **Mueren 3**: R7-5 (`buildx bake --set produccion.args.CONFIG=kong.test.yml` en un guion), R7-6 (workflow con `--build-arg CONFIG=$CFG` y `env: CFG`), R7-9 (compose en `despliegue/` con `CONFIG: ${KONG_CONFIG:-kong.test.yml}`). **Sobreviven 6** (`Ran 24 tests … OK` y 6k exit 0), y todos dan una imagen de producción con **10 líneas `simulador`**: **R7-1** `Makefile` en la raíz (`docker build … --build-arg CONFIG=kong.test.yml -t aportaya/kong:$(VERSION)`) · **R7-2** `compose.produccion.yaml` en la raíz + `docker compose build` (`build.args.CONFIG: kong.test.yml`, `image: aportaya/kong:1.4.0`) · **R7-3** `--build-arg` dentro de una variable del guion (`ARGS="--build-arg CONFIG=kong.test.yml"; docker build $ARGS …`, en `despliegue/`) · **R7-4** `scripts/publicar_kong.py` con `subprocess.run(["docker","build",…,"--build-arg","CONFIG=kong.test.yml",…])` · **R7-7** Dockerfile en línea por stdin (`docker build -f - despliegue/kong <<EOF … COPY kong.test.yml /opt/aportaya/kong.yml`) · **R7-8** workflow con `docker/bake-action` y `set: produccion.args.CONFIG=kong.test.yml` sobre un `docker-bake.hcl` benigno. **R7-3 desplegado** con `APORTAYA_ENTORNO=produccion` (`:8004`): `POST /api/v1/qr/simulador/pagos/U` → **200 desde aportes** (`:8002` → 404) | El encargo pide que todos mueran o que el control del artefacto los atrape, y ninguna de las dos cosas pasa. Hay dos causas. (1) El inventario es estático y tiene huecos de alcance (solo mira `despliegue/`, `scripts/`, `.github/workflows` y dos compose de la raíz: un `Makefile` o un `compose.*.yaml` en la raíz quedan fuera) y de forma (argumentos en variables, listas de Python, Dockerfile por stdin, `bake-action`). (2) El 6k verifica la imagen que **él mismo** construye sin argumentos, no la imagen que se publica o despliega. Ningún control mira el artefacto que efectivamente corre en producción |
| **H3.S2.M6 · control del artefacto real (punto 2 del encargo)** | **PASS** | `banco-r7/paso6k.sh` (cuerpo literal del 6k) con D-1 = `ARG CONFIG=kong.test.yml`, después restaurado; además D-2 (`RUN cp` de `kong.test.yml` encima) | D-1: test `FAILED`, `construir_produccion.sh ci` → `FALLA: … no trae kong.desplegado.yml; se borro la etiqueta`, **exit 1** · restaurado: **exit 0**, `OK: aportaya/kong:ci …` · D-2: test FAIL y 6k exit 1 | El job queda en rojo con el default mutado y vuelve a verde restaurado. Corrí el cuerpo del paso en la sesión: no empujé una rama mutante a GitHub |
| Ataque (rondas 5 y 6) | PASS | `banco-r6/ataque.py` (socket crudo, sin y con token) en `:8002`: 58 casos de REV-B5 §3 (29 caminos × POST/GET), 14 de `casos-punto1.tsv` y 41 de `casos-punto2.tsv` | `:8002`: **0 × 5xx, 0 llegadas al upstream** en las 3 tandas · control `:8003`: punto1 `5xx=8 llegan=6`, r5 `5xx=2 llegan=12` | La prueba discrimina |
| H3.S4.M5 (regresión) | PASS | `banco-r6/bajas_grupos.sh` con **`grupos` REAL** detrás de Kong real ×3 (`:8002` sin args) | **36/36 × 404 `AP-VAL-05`** con `trazaId` = el rid enviado · 0 × «no Route matched» · 39/39 × 401 sin token · control `/detalle` → 422 `AP-CU69-14` ×3 | — |
| Altas de la tanda 2 | PASS | `banco-b7/altas_bajas.py`; `legitimas.py` (semilla 1392747851) + `compara.py` `:8002` vs `:8003` | `fallas=0` (PASS ALTA ×24, BAJA ×18) · **8/8 altas: sin token 401, con token 200, path intacto en el upstream**, preflight con `ACAO` solo para el origen permitido · `distintas_de_antes=0` | Las 4 «NO OK» de `compara` son operaciones de `grupos` que contesta el servicio real (200/400/403 de negocio, sin cabecera de eco), iguales antes y ahora: limitación del comparador, no del lote |
| Regresión 401 / `X-Request-Id` | PASS | `banco-r6/regresion401_rid.sh` | 401 ×9 y 200 en `:8000/:8001/:8002` · UUID, UUID en mayúsculas y 32 hex se conservan · inválidos y sin cabecera → UUID nuevo, **el mismo** en la respuesta y en el upstream | — |
| Failover | PASS | `banco-r6/failover.sh`: carga de 30 s, `docker stop r6-aportes-2` a t+3 s, 50 GET, `docker start` y espera por condición. Admin: `round-robin` | corrida 1: 1242 × 200 · corrida 2: 1500 × 200 · **0 × 5xx**, 0 binaryheap · 50/50 × 200 con `DNS_ERROR` · HEALTHY de nuevo a t+46 s ×2 | — |
| Merge de dev, alcance, lockfiles, bóveda | PASS | `merge-base --is-ancestor`; `git show --name-only` de los 4 commits de B9; `git diff origin/dev HEAD \| grep lock`; `verificar_boveda.py` | dev (`b58fc5726`) es ancestro · B9 tocó solo `ci.yml`, `construir_produccion.sh`, el test, `B9-*` y `entregas/B.md` · lock: solo el del gateway borrado · ninguna aserción quitada (24 → 24 tests) · `TODO OK`, exit 0 | — |
| CI del head | ver § CI abajo | `gh api …/actions/runs/<id>/jobs` | — | — |
| H3.S4.M4 (VPS) | A MEDIAS / BLOCKED (acceso) | — | sin cambios | — |

### Qué destraba el PASS de H3.S2.M6 (ronda 8)
1. **Un control que no dependa de cómo se construyó la imagen.** Lo que propongo: que el arranque de Kong (`arrancar.sh`/`inyectar.lua`) se niegue a arrancar (exit ≠ 0) cuando el entorno no es `local` ni `test` y la config trae alguna route con service cuyo path alcance la pasarela simulada. También que la falta de `APORTAYA_ENTORNO` cuente como producción, no como `local` (hoy `inyectar.lua:38` toma `local` por defecto). Con eso, cualquier imagen mal construida, con cualquier sintaxis, falla al desplegar. Hay que probarlo con las imágenes de los 6 sobrevivientes (R7-1, R7-2, R7-3, R7-4, R7-7, R7-8) arrancadas con `APORTAYA_ENTORNO=produccion` y sin la variable: tienen que salir con error, y la imagen sin args y la de TEST tienen que arrancar igual que hoy. La otra opción equivalente es que el despliegue de producción verifique la config de la imagen **publicada** (por digest), no la de una que reconstruye.
2. Además, como red barata: que el inventario recorra todo `git ls-files` y no solo 5 fuentes, y que un `--build-arg` dentro de una cadena o de una lista, o un `-f -`, cuente como `SIN-CLASIFICAR`. Esto solo no alcanza: siempre va a quedar otra sintaxis.

### CI del head
El run 47180165302 de `2884d4c83` quedó **cancelled** por el push de este veredicto (`b27a6fc09`, que solo toca docs). Para ese momento los jobs terminados estaban en success. El código de `b27a6fc09` es el mismo de `a2990dcce`: run 47185746291 «CI» y 47185745094 «Bóveda, esquema, semillas y despliegue».

| Job (run 47185746291 / 47185745094) | Resultado |
|---|---|
| Detectar impacto · Formato, reglas propias y compilación · Contratos · Bóveda y esquema · Base efímera · Dependencias, secretos e imagen · OSV-Scanner · bootJar y docker build | success |
| **Frontend — Flutter y Angular** · **Los cinco corredores** (terminó a las 20:04:40Z) | **success**, al primer intento: no apareció el flaky conocido |
| Bóveda, esquema, semillas y despliegue (con el paso 6k: test, `--verificar`, parse ×3 y `construir_produccion.sh ci`) | success |
| Punta a punta financiero · iOS · goldens · release | skipped (por la regla de la CI) |

### Observaciones (no bloquean)
1. `inyectar.lua:38` toma `local` cuando falta `APORTAYA_ENTORNO`. Una config de producción sin esa variable se valida como local (CORS). Está ligado al punto 1 de «Qué destraba».
2. `compara.py` (banco-r6) marca «NO OK» las operaciones de `grupos` cuando el que responde es el servicio real y no el eco. Es una limitación del banco, no del lote.
3. Las observaciones 1 a 3 de REV-B6 siguen igual (registradas como riesgo residual en la entrega).

### Chequeos de rechazo automático (ronda 7, `6ca2f11ac..2884d4c83`)
Sin binarios agregados. Ningún test borrado, en skip ni con una aserción debilitada (24 → 24, 0 líneas `self.assert` quitadas). Ningún archivo fuera del lote: B9 tocó solo lo declarado, y el resto viene del merge de dev. Lockfiles iguales a dev. Sin PII ni secretos.

### Estado de las 25 microtareas del lote (según el revisor)
| Microtarea | Estado |
|---|---|
| H3.S1.M1 · H3.S2.M1–M5 · H3.S3.M1–M4 · H3.S4.M1–M3 · H3.S4.M5 (14) | HECHO |
| P-B8.M1–M9 (9) | HECHO (el D3 completo sigue BLOCKED por ENVIRONMENT, ya registrado) |
| **H3.S2.M6** | **A MEDIAS**. **Qué anda**: el bloqueo del borde de producción (113 variantes, 0 llegadas, 0 × 5xx), el cierre en falla por default, el control del artefacto del 6k (rojo con el default mutado) y los 12 mutantes de REV-B6 y B9 (mueren). **Qué no anda**: 6 formas reales de construir producción con la pasarela simulada pasan todos los controles, y la imagen resultante la reenvía en `produccion`. **Qué falta**: «Qué destraba» (ronda 8) 1 y 2 |
| H3.S4.M4 | A MEDIAS / BLOCKED (acceso al VPS) |

**Conteo: 23/25 — 92,0 %.**

### No cubierto en la ronda 7
aportes e identidad **reales** detrás de Kong (los dos fueron dobles). Los mutantes de workflow (R6-3b, R7-6, R7-8) se construyeron con los mismos parámetros por `buildx`, porque Actions no corre en la sesión. No empujé a GitHub una rama mutante para ver el job rojo: corrí el cuerpo literal del 6k. Tampoco se cubrieron podman/buildah/nerdctl, el D3 con 15 servicios, el VPS de TEST ni la publicación de la imagen.

---

# Ronda 8 — REV-B8-L · rama `claude/kong-b-gateway` @ `3d86207d5` · 2026-12-04 (Mac de Pablo)

> **VEREDICTO DEL LOTE, RONDA 8: PASS.** H3.S2.M6 pasa. Re-ejecuté todo yo contra Kong 3.9.1 real, en la Mac de Pablo. **(1) La guardia de arranque funciona en los tres niveles.** En el nivel correcto, producción arranca con y sin la variable. En el nivel límite, la imagen de TEST sin la variable, vacía, con `PRODUCCION`, `Test`, `TEST`, `Local`, `' test'` o `'test '` sale con **exit 4** y nada responde; con `test` arranca. En el nivel inválido, reconstruí yo los **9 mutantes de REV-B7** sin usar el banco de B10. Con `produccion` y sin la variable dan **18/18 exit 4**, y la misma imagen con `test` arranca **9/9**. **(2) Probé 16 formas nuevas de saltarla.** Frenó 8. Las otras 8 solo pasan con un acceso que ya rompe todo, y quedan como riesgo residual (abajo). **(3) El test muerde.** 4 mutantes de `inyectar.lua` dejan `probar_guardia.sh` en **rojo**, y restaurado vuelve a **verde** (24 PASS). **(4) La regresión está en verde**, con `grupos` **real**: 113 variantes con **0 llegadas y 0 × 5xx** (el control sin guardia reproduce el 5xx y las llegadas), **36/36 × 404 `AP-VAL-05`**, 8 altas con 401/200 y el path intacto, 401 ×9 en los 3 artefactos, `X-Request-Id`, failover con `docker stop` real en 2 corridas (0 × 5xx) y 6k exit 0. **Hay una observación que bloquea el merge, no el veredicto:** dev avanzó 30 commits después de B10 (PR #581 y #586) y no está mergeado en la rama. `git merge-tree` sale limpio y el único archivo en común es `scripts/modelo.py`, donde no cambia nada del gateway.

- Evidencia literal: [`evidencia/H3.REV-B8/`](../../evidencia/H3.REV-B8/), archivos `00` a `30`. Fueron **reales**: Docker 29.6.2, `kong:3.9.1` ×4, Redis 7, Postgres 16 (`sql/aplicar.sql` + `sembrar.sql`, 466 tablas), Kafka 3.8.1 y `grupos` (el bootJar de esta rama, `./gradlew :servicios:grupos:bootJar -x test` exit 0, readiness UP). También fueron reales `docker stop`/`start`, los 9 mutantes de construcción y los 4 mutantes de la guardia. **Dobles declarados (regla 65)**: identidad (JWKS sintético), aportes ×2 y el resto de los upstreams (`eco.py`). Sin PII ni tokens (los tokens no se imprimen).
- **Incidente de ENTORNO, que no es FAIL** (`00-incidente-disco.txt`). A las 01:29Z el disco de la Mac quedó con 119 MiB libres y containerd devolvió errores de I/O. Este revisor no lo causó: tenía 14 MB en el scratchpad y todavía no había construido nada. La sesión del MVP reinició Docker Desktop. Esperé por condición, con `docker info` cada 15 s, y Docker volvió a las 01:40:48Z. Repetí todo desde el principio.

| ID | Veredicto | Comando del revisor | Salida recortada | Motivo |
|---|---|---|---|---|
| Base | PASS | `generar_gateway.py` + `git status`; `--verificar`; `python3 -I test_generar_gateway.py`; `kong config parse` ×3 | gen 0 · status vacío · verificar 0 · `Ran 24 tests … OK` · `parse successful` ×3 | `01-base.txt` |
| 6k / `construir_produccion.sh` | PASS | `construir_produccion.sh revb8` (con `probar_guardia.sh` adentro); `cmp` de la imagen sin argumentos | 24/24 PASS, `GUARDIA OK`, `OK: … trae kong.desplegado.yml`, exit 0 · `cmp` IGUAL | `02-construir-produccion.txt` |
| **H3.S2.M6 · correcto** | **PASS** | arranque completo (ENTRYPOINT real) de la imagen sin argumentos | `produccion` y sin variable: `running`, `/version` 200, `POST /qr/simulador` **404** del borde | `10-guardia-tres-niveles.txt` |
| **H3.S2.M6 · límite** | **PASS** | la misma, con la imagen de TEST (`CONFIG=kong.test.yml`) y la local | sin variable, `''`, `PRODUCCION`, `Test`, `TEST`, `Local`, `' test'`, `'test '` y `produccion` → **exit 4** «NO SE ARRANCA», `/version` 000 · `test` → arranca (simulador 401 por jwt) · imagen local: `local` arranca y sin variable da exit 4 | Mayúsculas, vacío y espacios fallan hacia el lado seguro |
| **H3.S2.M6 · inválido (9 mutantes de REV-B7)** | **PASS** | los reconstruí yo en una copia de `despliegue/kong`: R7-1 Makefile · R7-2 `compose build` · R7-3 `$ARGS` · R7-4 `subprocess` · R7-5 y R7-8 `buildx bake --set …CONFIG=kong.test.yml` · R7-6 `$CFG` · R7-7 `-f -` · R7-9 `${KONG_CONFIG:-kong.test.yml}` | cada imagen trae **10** líneas `simulador` · `produccion` **9/9 exit 4**, sin variable **9/9 exit 4**, `/version` y `/qr/simulador` **000** · control `test` **9/9 arranca** | La guardia es lo único que frena estas imágenes, y las frena |
| **Intentos de saltar la guardia (16)** | **PASS** (8 frenados; 8 solo con un acceso que ya rompe todo, como riesgo residual) | `11-bypass.txt`, con un eco del host como upstream | **Frenados**: X1 (service con otro nombre y host por IP), X2 (regex `q[r]/s[i]m[u]l[a]dor`, prioridad 1000), X8 (`command` sobrescrito), X10 (`kong.yml` de TEST montado), X12 (`'produccion '`) y X14 (`'test\n'`) dan exit 4. X6 (`KONG_DECLARATIVE_CONFIG` a otro archivo) y X7 (`KONG_DECLARATIVE_CONFIG_STRING`) arrancan, pero sirven producción: `/qr/simulador` 404. X16 (termination solo grpc) da 404 y no llega. **Pasan**: X9 (`--entrypoint`), X11 (`arrancar.sh` montado), X13 (`local` en producción), y X3/X4/X5/X15, que son configs **escritas a mano** (path partido entre service y route, `%73`, URI armada por capturas, terminadora acotada a otro consumer) | Ver «Riesgos residuales» |
| **Test de la guardia muerde** | **PASS** | G1 (sin variable = local), G2 (`produccion` admitida), G3 (sin `os.exit(4)`), G4 (`entorno:lower()`), con la imagen real de cada uno | `probar_guardia.sh` exit 1 en los 4 casos (3, 14, 17 y 2 FALLA) · restaurado: exit 0, 24 PASS | `12-test-guardia-mutantes.txt` |
| `APORTAYA_ENTORNO` explícito (local y TEST) | PASS | `git grep`; `docker compose config gateway` | `base.yml` → `local` (imagen `:local`, `CONFIG: kong.yml`) · Coolify → `${PERFIL_SPRING}`, que en TEST vale `local` (`TEST.md:89`) y con eso arranca · los 4 Kong del banco de REV-B6 arrancan con su entorno explícito · k8s no pisa el `command` y no pone la variable, así que cuenta como producción con la imagen de producción | `03-entornos-estatico.txt`, `23-…` §3b. Ver la observación 4 sobre el D3 |
| Regresión: ataque | PASS | `ataque.py` con `casos-r5`, `punto1` y `punto2` en `:8002`/`:8003` | `:8002`: 5xx=0 y llegadas=0 ×3 · control `:8003`: 5xx=2/llegadas=12, 5xx=8/llegadas=6 y 0/0 | `22-regresion.txt` §1 |
| Regresión: bajas (H3.S4.M5) | PASS | `bajas_grupos.sh` con **`grupos` real** ×3 | **36/36 × 404 `AP-VAL-05`** · 39/39 × 401 sin token · 0 «no Route matched» · control `/detalle` 422 ×3 | `22b-bajas-grupos.txt` |
| Regresión: altas | PASS | `altas_bajas.py`; `legitimas.py` (semilla 1392747851) + `compara.py` | `fallas=0` · 8/8 altas: sin token 401, con token 200, path intacto y `ACAO` solo para el origen permitido · `distintas_de_antes=0` (las `no_ok=4` son de `grupos` real: es la limitación conocida del comparador) | — |
| Regresión: 401 y `X-Request-Id` | PASS | `regresion401_rid.sh` (copia para bash 3.2, observación 6) | 401 ×9 y válido 200 en `:8000/:8001/:8002` · UUID, mayúsculas y 32 hex se conservan · inválidos y sin cabecera → UUID nuevo, igual en la respuesta y en el upstream | `23-401-rid-y-log-failover.txt` |
| Regresión: failover | PASS | `failover.sh`: `docker stop r6-aportes-2` real, 2 corridas | 1449 y 1442 × 200, **5xx=0** · 50/50 con `DNS_ERROR` · HEALTHY de nuevo a t+49 s y t+46 s · log completo: 0 binaryheap, y los 4 × 503 son la espera por condición de `bajas_grupos.sh`, anterior a la carga | — |
| Regresión: 6k literal | PASS | `banco-r7/paso6k.sh` | test OK · parse ×3 · `GUARDIA OK` · `OK: aportaya/kong:ci …` · exit 0 | — |
| CI del head | PASS | `gh pr checks 574`; `gh run view 47199768962` y `47199768551` | los 2 workflows `success` sobre `3d86207d5` · 15 jobs pass, 5 skipping por regla, 0 fail · el log del 6k en Actions muestra `GUARDIA OK` y `PASS contenedor …` | `04-ci.txt`. No aparecieron los flakies conocidos |
| Alcance, lockfiles, bóveda | PASS | `git diff --name-only d0175c4d3 HEAD`; `git diff origin/dev HEAD \| grep lock`; `verificar_boveda.py` | B10 tocó solo `inyectar.lua`, `probar_guardia.sh`, `construir_produccion.sh`, el test, ADR-060, evidencia y `sesiones/` · lock: solo `plataforma/gateway/gradle.lockfile` (borrado con el módulo) · 24 → 24 tests, 108 → 108 `self.assert` · `TODO OK` · sin binarios · `eyJ` = 0 | `06-integracion.txt` |
| **dev mergeado** | **NO (no bloquea el veredicto; bloquea el merge)** | `git merge-base --is-ancestor origin/dev HEAD`; `git merge-tree --write-tree` | exit 1 · faltan 30 commits (lote I6 #581 y alta-retomar #586) · merge-tree exit 0, **sin conflictos** · archivo en común: `scripts/modelo.py` (mudanza AML, sin cambios en prefijos ni rutas) | `06b-dev-avanzo.txt`. Hay que mergear dev y re-correr el 6k antes de mergear el PR |
| H3.S4.M4 (VPS) | A MEDIAS / BLOCKED (acceso) | — | sin cambios | — |

### Estado de las 25 microtareas del lote (según el revisor)
| Microtarea | Estado |
|---|---|
| H3.S1.M1 · H3.S2.M1–M5 · H3.S3.M1–M4 · H3.S4.M1–M3 · H3.S4.M5 (14) | HECHO |
| **H3.S2.M6** | **HECHO**. Guardia en los tres niveles, 9/9 mutantes de construcción frenados al arrancar, test que muerde, CI verde |
| P-B8.M1–M9 (9) | HECHO (el D3 completo sigue BLOCKED por ENVIRONMENT, ya registrado) |
| H3.S4.M4 | A MEDIAS / BLOCKED (acceso al VPS) |

**Conteo: 24/25 — 96,0 %.**

### Riesgos residuales (los intentos que saltan la guardia)
1. **Control del despliegue** (X9 `--entrypoint /docker-entrypoint.sh`, X11 `arrancar.sh` montado por volumen). El que despliega puede reemplazar la guardia. Ya está declarado por B10 (No cubierto r8 (1)). Impacto: una imagen de TEST corriendo en producción con la pasarela simulada (protegida por jwt). Mitigación posible: que el despliegue verifique la imagen **publicada** por digest y un manifiesto sin `command`/`entrypoint`.
2. **`APORTAYA_ENTORNO=local` en producción** (X13). Es la declaración del entorno. En Coolify va atada a `PERFIL_SPRING`, y con perfil `local` en producción el controlador del simulador de aportes (`@Profile({"local","test"})`) también queda activo. O sea, ya está roto antes de Kong.
3. **Configs escritas a mano para esquivar** (X3, X4, X5 y X15; X5 y X15 entregan `/qr/simulador/pagos/U` al upstream en `produccion`). Para eso hay que meter en la imagen un `kong.yml` que no sale del generador (`--verificar` y `construir_produccion.sh` lo rechazan), y quien puede hacer eso también puede cambiar `inyectar.lua`. Ningún artefacto real ni ningún mutante de construcción lo logra. **Hueco concreto a cerrar** (X15): `terminadora()` (`inyectar.lua:62-83`) no mira `consumer`, `consumer_group` ni `protocols` del plugin `request-termination`. Una route que reenvía a aportes con un termination acotado a otro consumer pasa por terminadora, la saltean el chequeo de texto y el de sondas, y en Kong reenvía. Recomendación: tratar como no terminadora todo termination con alcance, y toda route que cuelgue de un service. Agregar X15 a `probar_guardia.sh`.

### Observaciones (no bloquean)
1. **Hay que mergear dev antes del merge del PR** (30 commits; `merge-tree` limpio) y re-correr el 6k.
2. El hueco de `terminadora()` (riesgo 3) conviene cerrarlo en una ronda menor.
3. X6 y X7: `KONG_DECLARATIVE_CONFIG` y `KONG_DECLARATIVE_CONFIG_STRING` del entorno no cambian lo que se sirve. Está bien, pero no está documentado ni probado en `probar_guardia.sh`.
4. El D3 con `D3_PERFIL=staging|production` sale con exit 4 a propósito, hasta que se resuelva P-B12 (lote D). El D3 por defecto (`local`) no cambia.
5. Las observaciones de REV-B6 y REV-B7 siguen igual (log `[error]` con UTF-8 inválido, preflight CORS 200 sobre la route de bloqueo y vuelta a HEALTHY a los ~46 s).
6. **Portabilidad de los bancos versionados (TEST_BUG del banco, no del lote).** `banco-r6/regresion401_rid.sh` usa `declare -A`, y la bash 3.2 de macOS no lo soporta: corrí una copia equivalente, con un diff de 12 líneas, solo en la forma del arreglo. `banco-r6/failover.sh` calcula `tail -n +$antes` con el `wc -l` de macOS, que antepone espacios, y el conteo de su log falla: lo reemplacé por el conteo del log completo (§5d). Los datos del cliente (5xx=0) no dependen de eso.

### No cubierto en la ronda 8
aportes e identidad **reales** detrás de Kong (los dos fueron dobles), el VPS de TEST, el D3 con 15 servicios y la publicación de la imagen a un registro. El mutante de workflow R7-8 (`bake-action`) lo construí con `buildx bake --set` local, sin Actions. Tampoco podman, buildah ni nerdctl.

# Ronda H3.S2.M7 / #602 · rama `claude/kong-b-segunda-defensa` @ `d42119b67` · 2026-12-04 (Mac de Pablo)

> **VEREDICTO H3.S2.M7: FAIL.** El DoD reproduce en verde: `probar_guardia.sh` da 37 PASS y exit 0, y 5 de 6 mutantes lo dejan en rojo. **El CA no se cumple.** Una config escrita a mano, con una route regex de `regex_priority` mayor que la de la terminadora del borde y que **no calza ninguna sonda** (las sondas usan los ids `C` y `U`, y los reales son UUID), pasa la guardia en `produccion` (exit 0). En Kong 3.9.1 real, esa config **entrega `POST /cuentas-bancarias/<uuid>/verificacion-de-prueba` y `POST /qr/simulador/pagos/<uuid>` al upstream** (eco del host: 2 llegadas, HTTP 200). Es la misma familia que X2 (regex ofuscada), que la entrega da por frenada: solo se frena cuando la regex calza alguna sonda.

- Entorno: la Mac se reinició (Postgres local con 3:34 de uptime) y Docker Desktop no corría. Lo levanté con `open -a Docker` y respondió a los 15 s. Respeté la restricción del coordinador: nada de Gradle, un solo Kong a la vez con nombre propio (`guardia-kong-<pid>` del script, `revm7-bypass`) y ningún contenedor ajeno. Al cerrar: 0 contenedores, el eco del host terminado y la imagen `aportaya/kong:revm7` borrada. `aportaya/kong:b11` es del ejecutor y no la toqué.
- Sin PII ni tokens. Los ids son sintéticos: `7d1c2e4a-0000-4000-8000-00000000abcd`, `C` y `U`.
- La evidencia de la entrega (`evidencia/H3.S2.M7.txt`) solo trae el generador. **No trae la salida de `probar_guardia.sh` ni los mutantes del DoD**, y `entregas/B.md` declara `EN CURSO`. Es coherente (no dice HECHO), pero el DoD no está pegado.

| ID | Veredicto | Comando del revisor | Salida recortada | Motivo |
|---|---|---|---|---|
| Base: generador | PASS | `python3 scripts/generar_gateway.py --verificar`; `python3 scripts/test_generar_gateway.py` | `verificar exit=0` · `Ran 26 tests … OK` | Lo versionado coincide con lo generado |
| DoD: `probar_guardia.sh` (vía `construir_produccion.sh revm7`) | PASS | `despliegue/kong/construir_produccion.sh revm7` | `exit=0` · 37 × `PASS` · `contenedor produccion sin simulador … simulador=404 verificacion-de-prueba=404` · `contenedor config de TEST en test … 401/401` · `contenedor X15 … exit=4` · `GUARDIA OK` | (a) y X15 tal como los define el script |
| Mutante M1: `consumer` sin alcance | PASS (rojo) | `consumer = true` en `CAMPOS_SIN_ALCANCE` + imagen propia + `probar_guardia.sh` | `exit=1 FALLAs=1` (`x15-terminadora-del-borde-acotada-a-consumer … exit 3, esperado: no`) | El test muerde |
| Mutante M2: `consumer_group` sin alcance | PASS (rojo) | ídem, con `consumer_group = true` | `exit=1 FALLAs=1` (`…acotada-a-consumer-group`) | El test muerde |
| Mutante M3: sin `not de_borde` | Observación | `if not de_borde or type(r)` → `if type(r)` | `exit=0 FALLAs=0` | **Mutante equivalente**: `terminadora()` solo se llama con `true` (`inyectar.lua:148`), así que el parámetro es código muerto. Lo que realmente protege es que solo se recorre `c.routes` (lo cubre `x15-terminadora-dentro-de-un-service` con M4). Conviene quitar el parámetro o usarlo |
| Mutante M4: terminadora con `service` | PASS (rojo) | sin `or presente(r.service)` | `exit=1 FALLAs=1` (`x15-terminadora-del-borde-que-nombra-un-service`) | El test muerde |
| Mutante M5: ignorar `protocols` del plugin | PASS (rojo) | sin `if not http_y_https(pl.protocols)` | `exit=1 FALLAs=1` | El test muerde |
| Mutante M6: verificación-de-prueba fuera de la lista (perfil prod la deja pasar) | PASS (rojo) | en `rutas-solo-test.yml` cuelgo la entrada de `rutas_retiradas:` | `exit=1 FALLAs=6` (`vp-sin-terminadora`, `vp-route-explicita`, `vp-regex-ofuscada…`, `vp-service-con-path`, `vp-terminadora-por-debajo…`, `x15-route-de-entregas…`) | El test muerde. Los 6 mutantes se revirtieron con `git checkout --`, y `git status` quedó vacío |
| **Y1: bypass regex UUID (verificación-de-prueba)** | **FAIL** | route en `entregas`: `~/api/v1(?<camino>/cuentas\-bancarias/[0-9a-f-]{36}/verificaci[o]n\-de\-prueba)$`, `regex_priority: 9999`; guardia con `APORTAYA_ENTORNO=produccion`, después un Kong real con el target en un eco del host | guardia: `y1-vp-uuid-con-jwt: exit 0`, `…-sin-jwt: exit 0` · Kong `running` · `POST /api/v1/cuentas-bancarias/7d1c…abcd/verificacion-de-prueba -> {"eco":"llego"} HTTP 200` (con `C`: 404) · eco: `LLEGO POST /cuentas-bancarias/7d1c…/verificacion-de-prueba` | La config alcanza la ruta solo-TEST en producción y arranca. El chequeo de texto no ve la marca (`verificaci[o]n`) y el de router solo prueba sondas con id `C` |
| **Y2: bypass regex (simulador)** | **FAIL** | route en `aportes`: `~/api/v1(?<camino>/qr/s[i]mulador/pagos/[^U/][^/]*)$`, `regex_priority: 9999` | guardia: `exit 0` (con jwt y sin jwt) · `POST /api/v1/qr/simulador/pagos/7d1c…abcd -> {"eco":"llego"} HTTP 200` (con `U`: 404) · eco: `LLEGO POST /qr/simulador/pagos/7d1c…` | Lo mismo para `/qr/simulador`. X2 solo se frena porque calza una sonda |
| Y3: prefijo plano que esquiva las sondas | PASS (no es bypass) | route `entregas--prefijo` con `paths: [/api/v1/cuentas-bancarias/7d]` | guardia `exit 3` (arranca) · Kong: `… -> {"message":"no Route matched with those values"} HTTP 404` · eco vacío | La terminadora regex le gana al prefijo en el router de 3.9.1 |
| Rechazo automático | PASS | `git diff --name-only --diff-filter=A origin/dev...HEAD`; grep sobre el diff de tests (`^-`), `skip/only/@Disabled`, `PRIVATE/secret/password` | Agregados: `rutas-solo-test.yml` y `evidencia/H3.S2.M7.txt` · sin binarios · las 2 líneas `-` de `test_generar_gateway.py` se reemplazan por conjuntos **más amplios** (no hay aserción debilitada) · sin skip · sin secretos | Archivos dentro del lote B (kong, generador y docs) |
| API de terceros | Observación | lectura de `inyectar.lua:96-103` | Cita el schema `kong/db/schema/entities/plugins.lua` de 3.9.1 sin URL | Agregar la URL fijada a la versión (p. ej. el tag `3.9.1` de `Kong/kong` en GitHub) |
| CI | Parcial | `gh pr checks 602` | pass: compilación, bootJar/docker, imagen, Trivy, base efímera, bóveda/esquema · `Los cinco corredores`: **pending** | Sin rojo, pero no está completa |

**Reproducción de Y1/Y2:** `bypass.py` genera las variantes desde `kong.desplegado.yml`. `probar_bypass.sh` corre la guardia con `resty` (igual que `caso` de `probar_guardia.sh`) y arranca un solo Kong (`revm7-bypass`, `127.0.0.1:18098`) con `APORTAYA_ENTORNO=produccion` y el target del upstream en `host.docker.internal:18099` (`eco.py`). La guardia no mira los targets. Los scripts quedaron en el scratchpad del revisor y el texto de arriba alcanza para rehacerlos.

**Arreglo recomendado (no lo escribo: no es código mío).** Tratar como inválida toda route **no terminadora** cuya `regex_priority` sea ≥ a la de la terminadora de **cualquier** ruta solo-TEST que comparta prefijo de servicio, o más simple: que cada terminadora tenga `regex_priority` estrictamente mayor que **todas** las demás routes de la config, calcen o no una sonda. Así la terminadora gana siempre que su regex (amplia y `(?i)`) calce, y la seguridad deja de depender del conjunto de sondas. Agregar Y1 e Y2 a `probar_guardia.sh` como casos inválidos, y una sonda con UUID real por ruta.

### Pendiente para PASS
1. Cerrar Y1 e Y2 (arriba) y agregarlos al script con su mutante.
2. Pegar en `evidencia/H3.S2.M7.txt` la salida de `probar_guardia.sh` y los mutantes del DoD.
3. Que `Los cinco corredores` termine en verde.
4. Observaciones: el parámetro muerto `de_borde` y la URL de la doc de Kong.

# Ronda R10 — REV-B10 (nube) · H3.S2.M7 / #602 · rama `claude/kong-b-segunda-defensa` @ `683036fe2` · 2026-12-04

> **VEREDICTO H3.S2.M7, RONDA R10: FAIL.** El DoD se reproduce en verde con Kong 3.9.1 real: 80 PASS, `GUARDIA OK`, 28 tests del generador y 8/8 mutantes del ejecutor en rojo. Las rutas Y1, Y2 y las variantes R1 a R7 siguen frenadas, y todos los requests de borde que probé dan 404 contra la config de producción. **El CA no se cumple:** dos configs escritas a mano **pasan la guardia en `produccion` (exit 3, arranca)** y hacen que **el propio Kong mande requests a las dos rutas solo-TEST del upstream**. Las llegadas al eco son reales:
> - **Z1, healthcheck activo del upstream.** La guardia no mira `upstreams`, y `http_path: /qr/s%69mulador/pagos/U` esquiva la marca `simul` porque el chequeo de texto no decodifica `%XX`. Kong hace `GET /qr/s%69mulador/pagos/U` una vez por segundo, y Tomcat lo decodifica a `/qr/simulador/pagos/{pagoId}`, que es un `GET` real del contrato de aportes. Con `verificaci%6fn-de-prueba` pasa lo mismo hacia entregas.
> - **Z2, `opentelemetry` de la lista libre.** Con `traces_endpoint` apuntando a `http://<target>/qr/s%69mulador/pagos/U`, cada span sale como un `POST` a la ruta del simulador: 11 y 165 llegadas en dos corridas. Hace falta `KONG_TRACING_INSTRUMENTATIONS=request`, y el compose de Coolify ya lo pone (`docker-compose.coolify.yml:97-98`). Con la verificación de prueba de entregas pasa lo mismo: 2 × `POST`.
>
> Ningún cliente consigue un request de borde hasta el upstream: el borde sigue cortando en 404. El agujero es que la guardia admite una config que **alcanza** las rutas solo-TEST por otro camino (el plano de salud o de telemetría de Kong), con el texto de la ruta codificado. Por la definición de bypass de esta revisión (un request que llega al eco con la config de producción aceptada por la guardia) cuenta como FAIL. El impacto inmediato es bajo: solo `GET` sin cuerpo controlable (Z1), o `POST` con cuerpo OTLP protobuf y cabeceras configurables (Z2). Igual, el CA dice «una config que las alcanza no arranca», y esta arranca.

- Entorno: contenedor de nube, Docker 29.9.3, `kong:3.9.1` tomado de `mirror.gcr.io` y re-etiquetado. Corrió un solo Kong a la vez (`revb10-kong`, red host, `127.0.0.1:18000`), con `eco.py` como doble declarado del upstream (`127.0.0.1:18099`). Ningún servicio real del backend detrás. Sin PII ni tokens: el único id es el sintético `7d1c2e4a-0000-4000-8000-00000000abcd` (en la evidencia, `<uuid>`).
- Evidencia literal: [`evidencia/H3.REV-B10/`](../../evidencia/H3.REV-B10/), archivos `01` a `14`, con los guiones en `guiones/`. Las variantes se generan con `guiones/variantes.py despliegue/kong/kong.desplegado.yml <dir>`. Cada variante pasa por `guardia.sh` (resty + `inyectar.lua` de la imagen, `produccion`) y por `sondear.sh` (ENTRYPOINT real + 19 requests, con `Kong-Debug: 1` para ver qué route gana).

| ID | Veredicto | Comando del revisor | Salida recortada | Motivo |
|---|---|---|---|---|
| DoD: `construir_produccion.sh` → `probar_guardia.sh` | PASS | `despliegue/kong/construir_produccion.sh revb10` | `exit=0` · **80 × PASS** · `contenedor produccion sin simulador … simulador=404 simulador-uuid=404 verificacion-de-prueba=404` · `contenedor config de TEST en test … 401/401/401` · Y1, Y2, R4, R1b y X15 `exited exit=4` · `GUARDIA OK` | `01-construir.txt`. Coincide con el 80 declarado |
| Generador | PASS | `python3 scripts/generar_gateway.py --verificar`; `python3 -I scripts/test_generar_gateway.py` | `verificar=0` · `Ran 28 tests … OK` | `02-generador.txt` |
| Producción: 404 en el borde | PASS | `sondear.sh r10-00-generada-sinjwt.yml` (la generada con los targets en el eco y sin `jwt`, para medir el ruteo sin token) | 19/19 → 404, ganan `gateway--simulador-…`, `gateway--verificacion-de-prueba-…` o `gateway--separadores-codificados-…` · eco: nada · control `/api/v1/aportes/x` → 200 y llega | `11-sondas-a.txt` |
| TEST arranca y reenvía | PASS | `kong.test.yml` (targets en el eco, sin jwt) con `test`, y la misma con `produccion` | `test`: 3/3 → 200 y `LLEGO POST /qr/simulador/pagos/<uuid>/aviso`, `/qr/simulador/avisos-de-pago`, `/cuentas-bancarias/<uuid>/verificacion-de-prueba` · `produccion`: `exited exit=4` | `14-test-reenvia.txt` |
| Mutantes del ejecutor (muestra de 8 de la serie N, `b12-mutar.py`) | PASS (8/8 en rojo) | imagen propia por mutante + `probar_guardia.sh` + `git checkout` | N1, N2, N4, N8, N9, N13 y N17: `exit=1 FALLAs=1` · N16: `exit=1 FALLAs=3` · `status=[]` | `03-mutantes.txt` |
| R10-01 `;` delante de `simulador` (route de prioridad 0 `/qr[^/]*/s[i]mulador`) | PASS (no es bypass) | guardia + `sondear.sh` | guardia exit 3, arranca · `/api/v1/qr;x/simulador/…`, `/qr/;/simulador/…` → **404**, gana `gateway--separadores-codificados-fuera-de-produccion` (410) | La terminadora de separadores corta `;`, `%2f`, `%3b`, `%5c` y `\` |
| R10-02 lo mismo con `cuentas-bancarias;x` | PASS (no es bypass) | ídem | 404 por separadores · eco: nada | — |
| R10-03 hueco en `routes` (índices 1 y 3: `ipairs` ve 1, cjson emite `[r1,null,r3]`) | PASS (Kong no arranca) | ídem | guardia **exit 3** · Kong `exit=1` (`declarative_config.lua:566: attempt to index local 'item' (a userdata value)`) | Hay diferencia entre la guardia y Kong, pero Kong falla cerrado (riesgo residual 3) |
| R10-04 hueco en `paths` | PASS (Kong no arranca) | ídem | guardia exit 3 · Kong `error parsing declarative config` | Ídem |
| R10-05 `services` como objeto (`ipairs` no ve nada) | PASS (Kong no arranca) | ídem | guardia exit 3 · Kong `in 'services': expected an array` | Ídem |
| **R10-06 = Z1: healthcheck al simulador** | **FAIL** | `http_path: /qr/s%69mulador/pagos/U` en `aportes.upstream` | guardia **exit 3** · Kong `running` · eco: `6 LLEGO GET /qr/s%69mulador/pagos/U` en ~5 s | `12-…txt`. La guardia no mira `upstreams` y la marca no se decodifica |
| **R10-07 = Z2: otel al simulador** | **FAIL** | `traces_endpoint: http://127.0.0.1:18099/qr/s%69mulador/pagos/U` + `KONG_TRACING_INSTRUMENTATIONS=request` | guardia **exit 3** · eco: `11 LLEGO POST /qr/s%69mulador/pagos/U ua=lua-resty-http/0.17.2` (y 165 en la primera corrida, con `=all`) · sin la variable de tracing: 0 | `12-…txt`. `opentelemetry` está en `PLUGINS_SIN_CAMINO` sin mirar su `config` |
| **R10-16 = Z1 + Z2 hacia la verificación de prueba** | **FAIL** | `http_path` y `traces_endpoint` en `/cuentas-bancarias/<uuid>/verificaci%6fn-de-prueba` | guardia **exit 3** · eco: `5 LLEGO GET …/verificaci%6fn-de-prueba` y `2 LLEGO POST …/verificaci%6fn-de-prueba` | `13-vp-healthcheck-otel.txt` |
| R10-08 route «ajena» (`/aportes`, forma del generador) + `hosts` + `regex_priority 4095` | PASS con riesgo (no llega a la ruta solo-TEST en el eco) | guardia + `sondear.sh` con `Host: a.example.test` | guardia exit 3 · `/api/v1/aportes/..;/qr/simulador/pagos/<uuid>` → **200**, gana `aportes--host` · eco: `LLEGO POST /aportes/..;/qr/simulador/pagos/<uuid>` · `..%2Fqr%2Fsimulador` también llega · las rutas solo-TEST siguen en 404 | **Le gana a la terminadora de separadores** (410), porque el piso de (c) solo cuenta las terminadoras que calzan sondas. El upstream recibe un camino bajo `/aportes` con `..;/`. Ver riesgo residual 1 |
| R10-09 dos routes con el mismo nombre (la segunda alcanza) | PASS | guardia | **exit 4** (`aportes--qr calza /api/v1/qr/simulador … sin una terminadora que la tape`) | — |
| R10-10 `headers` con prioridad 0 | PASS | guardia | **exit 4** | El peso de `headers` sube la prioridad real |
| R10-11 target con camino | PASS (Kong no arranca) | guardia + Kong | guardia exit 3 · Kong `Invalid target ('127.0.0.1:18099/qr/s%69mulador')` | — |
| R10-12 ancla sin `/api/v1` | PASS | guardia | **exit 4** (`reenvia con un path que no es ~/api/v1(?<camino>...)$ cerrado`) | — |
| R10-13 `protocols: [grpc]` + prioridad 4095 | PASS | guardia | **exit 4** | — |
| R10-14 route de primer nivel con `service: aportes`, el service en `https` y `tls_verify: false`, prioridad 0 | PASS (no es bypass) | guardia + `sondear.sh` | guardia exit 3 · todas las sondas en 404 (terminadoras) · eco: nada | — |
| R10-15 alternancia vacía `(…\|)$` | PASS | guardia | **exit 4** | — |
| Codificaciones contra la generada (19 caminos: `%69`, `%6f`, `%73`, `//`, `/../`, `;`, `..;/`, `%2e%2e;`, `%2F`, `%3B` y mayúsculas) | PASS | `sondear.sh` sobre R10-00, R10-01 y R10-02 | 57/57 → 404 · eco: nada | `11-sondas-a.txt` |
| Rechazo automático | PASS | `git diff --name-only --diff-filter=A origin/dev...HEAD \| grep -iE 'png\|jpe?g\|…'`; `+skip/@Disabled/.only` en los tests | 0 binarios · 0 skip · archivos solo en `despliegue/kong`, `scripts/` (generador y test) y `docs/…` | — |
| CI del head (`683036fe2`) | Parcial | `gh api …/commits/683036fe2/check-runs` | 11 success, 2 skipped por regla, **`Los cinco corredores` y `Frontend` in_progress**, 0 failure | Sin rojo, pero todavía no terminó |

### Qué destraba el PASS de H3.S2.M7
1. **El chequeo de texto (a) sobre cadenas decodificadas.** Hay que decodificar `%XX` en bucle, hasta un punto fijo, y pasar a minúsculas antes de buscar la marca. Hoy `s%69mul` y `verificaci%6fn` pasan.
2. **`upstreams` dentro de la lista blanca.** Solo las claves que emite el generador, y `healthchecks.active.http_path` igual al del generador (`/actuator/health/readiness`). Cualquier otro camino da exit 4.
3. **La `config` de los plugins de la lista libre, comparada.** Al menos los campos que son URL o host de salida (`opentelemetry.traces_endpoint` y `logs_endpoint`, `rate-limiting.redis*`) tienen que ser iguales a los del generador, o quedar acotados a una lista de hosts sin camino solo-TEST. Lo más simple es exigir que la `config` de cada plugin global sea igual a la generada, salvo `cors.origins`, que se inyecta.
4. **Agregar a `probar_guardia.sh` Z1, Z2 y R10-16** como casos inválidos (exit 4), cada uno con su mutante (sin decodificar, sin mirar `upstreams`, sin mirar la config de otel), y pegar la salida.

### Riesgos residuales (no bloquean)
1. **R10-08: la terminadora de separadores queda por debajo de una route ajena con `hosts`.** El piso de (c) solo se calcula con las terminadoras que calzan sondas (las de 400), así que `gateway--separadores-codificados-fuera-de-produccion` (410) puede quedar debajo de una route «ajena» con `hosts`, `headers` o `methods`. El upstream recibe `/aportes/..;/qr/simulador/…` o `..%2Fqr%2Fsimulador`. Eso solo resuelve al simulador si el upstream normaliza `..;/`, como Tomcat sin firewall. Con Spring Security (`plataforma/comun-web`, `ConfiguracionDeSeguridad`, sin `HttpFirewall` propio), el `StrictHttpFirewall` por defecto rechaza `;` y `%2F`. **No lo verifiqué contra un servicio real** (sin Gradle en esta sesión). Recomendación: incluir la terminadora de separadores en el piso, o exigir que las routes que reenvían no lleven `hosts`, `headers`, `snis`, `sources` ni `destinations`, que el generador no emite.
2. **Lo que entra con Z1 y Z2 depende de la autorización del backend.** El `GET /qr/simulador/pagos/{pagoId}` del healthcheck y el `POST` OTLP llegan sin JWT, salvo que la config le agregue `headers`. En producción el controlador está con `@Profile({"local","test"})` (`CU100EmitirAvisoDePagoSimulado.java:36`), así que el backend es la primera defensa. Kong es la segunda.
3. **Diferencia entre la guardia y Kong (R10-03, -04, -05 y -11).** La guardia dice «arranca» (exit 3) con configs que Kong no puede cargar. Kong termina fallando cerrado, así que no hay bypass. Igual, la guardia razona sobre una vista (`ipairs`) que no es la que ve Kong. Conviene que `fuera_de_la_lista_blanca` exija secuencias densas (`#t` = conteo de `pairs`) en `services`, `routes`, `paths` y `plugins`.

### No cubierto en R10
Servicios reales detrás de Kong (los upstreams fueron un eco), así que la conducta de Tomcat y Spring Security con `..;/` y `%69` no se verificó en runtime. Solo corrí 8 de los 37 mutantes del ejecutor. No probé https, SNI, gRPC/h2c contra el proxy, `logs_endpoint` de otel ni `rate-limiting` con redis. La CI de `683036fe2` todavía no terminó.

## Ronda M8/M9 — REV-B13 (nube, 2026-12-04) · PR #606 · head `5369e6bd8`

Revisé solo el delta de #606: `git diff origin/claude/kong-b-segunda-defensa...HEAD` (18 archivos). La base #602 sigue en
corrección y queda fuera de esta ronda. Kong es `mirror.gcr.io/library/kong:3.9.1`, con digest
`sha256:76c14b93e989f7f4418039f7f9789ca32564016211c86ac1a18022f4788e7b9c`, el mismo de la evidencia del ejecutor.
Todos los datos son sintéticos: un eco propio y UUIDs de prueba. No hay PII.

| ID | Veredicto | Mi comando | Mi salida (recortada) | Motivo |
|---|---|---|---|---|
| **H3.S2.M8** | **PASS** | ver las filas M8-1 a M8-8 | ver abajo | Los 502, 503 y 504 que genera el borde salen con `{codigo, mensaje, trazaId}`, con los códigos `AP-BOR-01/02/03`. `trazaId` es igual a `X-Request-Id`, no aparece texto de Kong y el `Content-Type` es `application/json; charset=utf-8`. Un 5xx que manda el servicio pasa intacto. Los dos mutantes quedan en rojo. |
| M8-1 generador | PASS | `python3 scripts/generar_gateway.py --verificar` · `python3 -I scripts/test_generar_gateway.py` | `verificar exit=0` · `Ran 30 tests … OK` | — |
| M8-2 guardia | PASS | `bash despliegue/kong/construir_produccion.sh rev13` (corre `probar_guardia.sh`) | `exit=0` · 85 líneas `PASS`, 0 `FALLA` · las 5 variantes `m8-*` salen con exit 4 · `GUARDIA OK` | — |
| M8-3 banco del ejecutor | PASS (reproducido) | `bash evidencia/H3.S2.M8-guiones/banco.sh aportaya/kong:rev13` | 14 PASS · `BANCO OK` · `exit=0` | Coincide con `evidencia/H3.S2.M8.txt` §4 |
| M8-4 banco PROPIO (independiente) | PASS | eco propio con 9 caminos + chequeador; imagen de producción, `APORTAYA_ENTORNO=produccion` | 14 PASS · `BANCO REV-B13 OK` · `exit=0` | Ver el detalle abajo |
| M8-5 mutante sin template | PASS (rojo) | generador sin el `post-function`: test, y también imagen real con mi banco | test: `FAILED (failures=2, errors=1)` · banco: 6 FALLA (`claves ['message','request_id']`, `<!doctype html>` con `Accept: text/html`) | Sin el template, el cuerpo de Kong vuelve |
| M8-6 mutante sin `get_source` | PASS (rojo) | `if e == nil then return end`: test, y también imagen real (`APORTAYA_ENTORNO=test`, porque en producción la huella md5 lo frena) | test: `FAILED (failures=3)` · banco: 4 FALLA (`503/502/504/503 vacío del servicio pisado`) | El chequeo de origen es lo que protege al 5xx del servicio |
| M8-7 mecanismo en 3.9.1 | PASS | fuente del tag: `curl https://raw.githubusercontent.com/Kong/kong/3.9.1/kong/pdk/response.lua` contra `cmp` del archivo de la imagen; `grep` en la imagen | `response.lua del tag == imagen` · `_RESPONSE.get_source` l. 347 (`KONG_UNEXPECTED`→error, `KONG_EXITED`→exit, `KONG_PROXIED`→service) · `get_raw_body`/`set_raw_body` · `pre-function/_handler.lua` l. 78/119/123 con `header_filter`/`body_filter` · `kong_defaults.lua`: `error_template_json = NONE` | `developer.konghq.com` responde **403 del proxy de egreso** (no lo tomo como FAIL): la fuente del tag reemplaza a la doc, según la regla 00 §7 |
| M8-8 contrato | PASS con observación | `ErrorApi.java` · ADR-060 §13 · `.claude/skills/errores-api/SKILL.md` | `@JsonInclude(NON_NULL) record ErrorApi(codigo, mensaje, detalle, trazaId)`: un `detalle` null no sale · `AP-BOR-01/02/03` con su tabla en el ADR y una fila en la skill | Ver la observación O1 |
| **H3.S2.M9** | **PASS** | ver las filas M9-1 a M9-5 | ver abajo | El DoD del PLAN (test del generador, `docker compose config` y gate de compose) queda en verde. El valor llega como texto a un contenedor real. El mutante queda en rojo. |
| M9-1 test | PASS | `python3 -I scripts/test_generar_compose.py` | `Ran 7 tests in 0.127s` · `OK` | — |
| M9-2 gate 6h | PASS | `generar_compose.py --coolify && verificar_limites_compose.py && git diff --exit-code -- docker-compose.coolify.yml despliegue/coolify/` | `limites exit=0` · `diff exit=0` | — |
| M9-3 `docker compose config` | PASS | local: `base.yml + servicios.yml --profile '*'` · coolify: con `IDENTIDAD_STEP_UP_V1_HASTA` y `PERFIL_SPRING` | local: 25 servicios, 309 vars, 0 que no sean texto · `IDENTIDAD_STEP_UP_V1_HASTA '2026-12-15T00:00:00Z'` · `APORTAYA_ENTORNO_DESCARTABLE 'true'` · coolify: 306 vars, 0 que no sean texto | — |
| M9-4 contenedor real (valor de entorno) | PASS | `docker compose … run --rm --no-deps identidad` con un override (`image: python`, `entrypoint: env`) | rama: `IDENTIDAD_STEP_UP_V1_HASTA=2026-12-15T00:00:00Z` · **base**: `IDENTIDAD_STEP_UP_V1_HASTA=2026-12-15 00:00:00 +0000 UTC` | Es el defecto P-F6-1, reproducido y corregido |
| M9-5 mutante sin comillas | PASS (rojo) | `valor_de_entorno` → `return valor` | `FAILED (failures=69, errors=7)`: fechas, bools, `0123`, `null`, `~`, `IDENTIDAD_STEP_UP_V1_HASTA` | — |
| M9-6 equivalencia del compose regenerado | PASS | comparo con YAML la base y la rama de `docker-compose.coolify.yml` (bools normalizados a texto) | `servicios 17 diferencias semanticas: []` | Solo cambian las comillas |
| Rechazo automático (delta) | PASS | `git diff base...HEAD`: tests, binarios, skip/only, secretos | 1 línea quitada en el test (`assertLessEqual(... {"request-transformer","pre-function"})`): se **amplía** con `post-function`, y la huella md5 se exige en otro test · 0 binarios · 0 skip · 0 secretos | Archivos fuera de `lote-B.md` declarados en la entrega (pedidos por el orquestador) |
| CI de `5369e6bd8` | Parcial | `gh api …/commits/5369e6bd8/check-runs` | 2/2 success. `ci.yml` no corre porque la base no es main/dev/test | 6h y 6k los corrí a mano (M8-2, M9-2) |

### Detalle del banco propio (M8-4), `aportaya/kong:rev13`, ruta pública `GET /api/v1/publico/grupos/<id>/bloques`

```text
[sin replicas desde el inicio -> 503] HTTP 503 | application/json; charset=utf-8 | X-Request-Id: a9e22a25-…  → {"codigo":"AP-BOR-02",…,"trazaId":"a9e22a25-…"}
[sano]       HTTP 200 | application/json | X-Request-Id: 11111111-2222-4333-8444-555555555555 → {"eco":"ok"}
[s503]       HTTP 503 | application/json | Content-Length: 51 → {"codigo":"AP-BD-06","mensaje":"x","trazaId":"svc"}   (intacto)
[s502]       HTTP 502 | text/html; charset=UTF-8 → <h1>502 propio del servicio</h1>                           (intacto)
[s504]       HTTP 504 | application/json → {"codigo":"AP-SVC-504","mensaje":"y"}                               (intacto)
[s503vacio]  HTTP 503 | text/plain | Content-Length: 0 → (vacío)                                                 (no se inyecta cuerpo)
[colgado]    HTTP 504 | application/json; charset=utf-8 | X-Request-Id: 11111111-… → {"codigo":"AP-BOR-03",…,"trazaId":"11111111-…"}
[basura, Accept: text/html] HTTP 502 | application/json; charset=utf-8 → {"codigo":"AP-BOR-01",…,"trazaId":"<= X-Request-Id>"}
[apagado (docker stop)]     HTTP 503 → {"codigo":"AP-BOR-02",…}
[apagado, X-Request-Id de 32 hex] → trazaId "ABCDEF00ABCDEF00ABCDEF00ABCDEF00" (= X-Request-Id)
[apagado, X-Request-Id '","codigo":"x'] → descartado; trazaId = UUID de correlation-id (= X-Request-Id): sin inyección en el JSON
keep-alive: dos 503 en la misma conexión (curl «Re-using» 1) → los dos cuerpos son JSON válidos, sin romper el framing
log de Kong: 0 errores de lua del post-function
BANCO REV-B13 OK
```

El chequeador valida cada cuerpo del borde así: claves exactamente `{codigo,mensaje,trazaId}`, el código esperado,
`trazaId == X-Request-Id`, `Content-Type: application/json; charset=utf-8`, y que el cuerpo no tenga
`kong|upstream|peer|balancer|nginx|openresty|lua|stack|traceback|request_id|message`. Si hay `Content-Length`, tiene
que coincidir con el cuerpo.

**Dos fallas del banco en mis primeras corridas.** Las clasifiqué `TEST_BUG`, son mías y no del producto:
1. Esperé solo 60 s a que el target volviera después de arrancar sin réplicas. Tarda unos 61 s.
2. Usé POST y HEAD sobre una ruta pública que solo admite GET, y el `jwt` respondió 401.

Una tercera corrida dio 503 en vez de 504 en el caso colgado. La causa: mis cuatro 5xx del servicio sacaron el target por
el healthcheck **pasivo** (`http_failures: 3`, estados 500/502/503/504), y Kong ya no tenía peer. Ese 503 salió igual con
`AP-BOR-02`. Con una espera de recuperación (4 s), el caso colgado da 504.

### Observaciones (no bloquean)
- **O1 · texto del CA en el `PLAN.md`.** La fila H3.S2.M8 dice `{codigo, mensaje, detalle, trazaId}`, pero el ADR-060 §13
  y la entrega dicen «sin `detalle`». No es un FAIL: `ErrorApi` tiene `@JsonInclude(NON_NULL)`, y `ErrorApi.de(codigo,
  mensaje, trazaId)` sale con esas mismas tres claves, así que la forma coincide con la de la casa. El orquestador debería
  alinear el texto del CA con el ADR.
- **O2 · interacción con el healthcheck pasivo (anterior a M8).** Tres 5xx propios de un servicio sacan su target. Las
  peticiones siguientes reciben `503 AP-BOR-02` del borde y no el 5xx del servicio, hasta que el healthcheck activo lo
  devuelve (unos 4 s en mi corrida). Es coherente con el ADR, pero el cliente ve cambiar el código de `AP-BD-06` a
  `AP-BOR-02`.
- **O3 · arranque sin réplicas.** Si el servicio levanta después que Kong, el borde tarda unos 61 s en verlo
  (`KONG_DNS_NOT_FOUND_TTL` más el healthcheck). Es configuración de #602 o anterior, no de este delta.

### No cubierto en esta ronda
- **Que identidad arranque con el compose regenerado.** Intenté `./gradlew :servicios:identidad:bootJar` y quedó
  `BLOCKED`: `generateJooq` exige PostgreSQL en `127.0.0.1:5433` con el esquema aplicado (`PSQLException: Connection to
  127.0.0.1:5433 refused`). Lo que sí probé es que el valor que llega al contenedor ahora es ISO-8601 (M9-4), y que antes
  era `2026-12-15 00:00:00 +0000 UTC`, el formato que rompía `EvidenciaDeStepUpJwt`. El DoD del PLAN no exige el arranque.
  Queda para TEST/VPS o para la máquina de desarrollo.
- Kong en TEST/VPS con servicios reales, la prueba de F (`H4.S3.M7-caida.py`), HTTP/2/TLS en el borde, y los demás
  errores de Kong (404, 401, 429, 500 de `rate-limiting`), que la entrega declara fuera del CA.
- La documentación oficial en `developer.konghq.com`: el proxy de la sesión la bloquea con 403. La reemplacé por la fuente
  del tag 3.9.1, que es igual byte a byte a la imagen.
- `ci.yml` (6h y 6k) en la CI del PR: no corre por la base. Lo corrí a mano.

**Resultado de la ronda: H3.S2.M8 PASS · H3.S2.M9 PASS.** Los dos quedan sobre la base #602. Esa base tiene sus propios
FAIL abiertos en las rondas anteriores de este archivo, y este veredicto no los levanta.
