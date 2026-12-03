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

> **EN CURSO (WIP del revisor).** El failover se está re-ejecutando; el veredicto final reemplaza esta línea.
