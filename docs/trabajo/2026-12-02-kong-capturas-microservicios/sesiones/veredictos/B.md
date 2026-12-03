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
