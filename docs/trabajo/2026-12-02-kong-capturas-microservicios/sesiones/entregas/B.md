# Entregas — Lote B (Kong OSS DB-less con balanceo, H3)

> **AVANCE: 22 / 23 — 95,7 %.** A MEDIAS: H3.S4.M4 (sin acceso al VPS de TEST). **D3 completo BLOCKED (ENVIRONMENT)**: Gradle dentro de Docker no confía en la CA del proxy de la nube (PKIX); comando exacto para la Mac en `evidencia/P-B8.txt` §11. `./gradlew build -x test` literal sigue en ROJO por `jacocoTestCoverageVerification`, preexistente y ajeno (REV-B2 §5). H3.S4.M5 fuera de esta sesión por plan.

- Rama: `claude/kong-b-gateway` desde `origin/pablo/plataforma/kong-capturas-microservicios`
- Ejecutor: sesión de nube (rol `sesiones/EJECUTOR.md`). Fecha: 2026-12-03. Segunda sesión (EJEC-B2): el orquestador amplió el alcance a P-B1, P-B6, P-B7 y PED-D3, aplicados en esta rama. Tercera sesión (EJEC-B3): tras el FAIL del revisor (`veredictos/B.md`), el orquestador autorizó **P-B8 completo**; aplicado en esta rama (tabla P-B8 abajo, evidencia `evidencia/P-B8.txt`). Cuarta y quinta sesión (EJEC-B4, cortada por el límite de uso tras `1044d9c4`, y EJEC-B5): tras el FAIL de la ronda 2 (failover con `least-connections`), upstreams en **round-robin** desde el generador, ADR-059 §9 justificado, failover re-ejecutado como REV-B2 §6.3 con la config versionada, **P-B11** aplicado (5 líneas de `planes/`, autorizado) y D3 completo re-intentado.
- Peldaño del lote: **VERIFIED en local** para S2 y S3 (camino real con identidad y dos réplicas reales de aportes, Kong real, Redis real, `docker stop` real). S4.M1 y S4.M3 VERIFIED en local (compose de TEST real con identidad como doble declarado; árbol Gradle sin el módulo: `compileJava`, `testBarrido` 47/47, `:cyclonedxBom`). TEST sin verificar. No es `REGRESSION_VERIFIED`: no se corrió `./gradlew check` completo ni el workflow de CI.
- Versión fijada: **Kong Gateway OSS 3.9.1** (`kong:3.9.1`). Fuentes: `evidencia/H3.fuentes-kong-3.9.1.txt`
  (docs.konghq.com no resuelve desde la sesión de nube → se verificó contra el código del tag 3.9.1).

| ID | Microtarea | Estado | Comando del DoD | Evidencia | Peldaño |
|---|---|---|---|---|---|
| H3.S1.M1 | ADR-059 Kong reemplaza a SCG + AMB-3 (NGINX se retira) | HECHO | `grep -c` filas R/A/J/N vs fuentes (20/22/7/17) | `evidencia/H3.S1.M1.txt` | WRITTEN (documento; sin superficie de runtime) |
| H3.S2.M1 | Generador → `despliegue/kong/kong.yml` (+ `kong.desplegado.yml`) | HECHO | `kong config parse` exit 0 (las dos) + `python3 -I scripts/test_generar_gateway.py` (15/15 en la última re-verificación) | `evidencia/H3.S2.M1.txt` | TESTED |
| H3.S2.M2 | `rate-limiting` redis en sensibles | HECHO | `bash rl.sh` (12 POST en 1 s) → 11.º y 12.º 429 + `Retry-After`; Redis apagado → 500 (fail closed) | `evidencia/H3.S2.M2.txt` | VERIFIED (contra identidad real) |
| H3.S2.M3 | Plugin `jwt` RS256 (clave del JWKS de identidad, re-sync en caliente) | HECHO | curl sin token 401 · vencido 401 · válido 200 (+ kid ajeno, firma ajena, token en query: 401) | `evidencia/H3.S2.M3.txt` | VERIFIED (emisión contra doble declarado: clave sintética) |
| H3.S2.M4 | `correlation-id` + `opentelemetry` | HECHO | grep del mismo `X-Request-Id` en log de Kong y de identidad + span `kong` padre del span de identidad (misma Trace ID) | `evidencia/H3.S2.M4.txt` | VERIFIED (collector de la sesión con exportador debug) |
| H3.S2.M5 | `cors` (orígenes como regex anclada; guarda de arranque) | HECHO | preflight backoffice 200 + ACAO · origen ajeno y `:42000` sin ACAO · sin orígenes/`*` en production → exit 2 | `evidencia/H3.S2.M5.txt` | VERIFIED |
| H3.S3.M1 | Upstreams (**round-robin** desde EJEC-B4/B5; antes least-connections) + healthchecks activos y pasivos | HECHO | admin `/upstreams/aportes.upstream` → `"algorithm":"round-robin"`; `/health` → 2 targets HEALTHY (re-verificado en `H3.S3.M3.txt` ronda 3) | `evidencia/H3.S3.M1.txt` | VERIFIED |
| H3.S3.M2 | 2 réplicas reales de aportes como targets | HECHO | 20× `GET /api/v1/pagos/proveedores` → 20×200; log de Kong `arriba=` 10 / 10 | `evidencia/H3.S3.M2.txt` | VERIFIED |
| H3.S3.M3 | Failover con `docker stop` / `docker kill` real | HECHO (ronda 3) | 4 clientes a ~80 ms, config versionada (round-robin): **10 rondas stop/kill (5+5) → 12 801 × 200, 0 × 5xx**, 0 binaryheap · prueba discriminante con desconexión de red: least-connections (control no versionado) 2/2 rondas con 500, round-robin **5/5 con 0 × 5xx** | `evidencia/H3.S3.M3.txt` § Ronda 3 | VERIFIED (contra dobles declarados de aportes e identidad; REV-B2 había dado FAIL con least-connections) |
| H3.S3.M4 | Recuperación con `docker start` real | HECHO | `/health` → HEALTHY (t+61 s) + 20 requests: 10 a `aportes-2`; 118/118 en 200 mientras volvía | `evidencia/H3.S3.M4.txt` | VERIFIED |
| H3.S4.M1 | Kong en `compose/base.yml` y `docker-compose.coolify.yml` | HECHO | base: `config -q` 0 + `curl :80/api/v1/version` 200 · coolify: P-B1 aplicado, regenerado (`git diff --exit-code` 0), `config -q` 0, Kong del compose real healthy, 200 / 401 (sin token, vencido, firma alterada), guarda CORS | `evidencia/H3.S4.M1.txt` §C | VERIFIED en local (identidad = doble declarado; TEST sin desplegar) |
| H3.S4.M2 | Colección de humo contra Kong (generada) | HECHO | `newman run postman/kong/humo-kong.postman_collection.json` → 44 requests, 102 aserciones, 0 fallos (Postman CLI no instalable: newman 6.2.1) | `evidencia/H3.S4.M2.txt` | VERIFIED (local; servicios no levantados → 503 admitido en @Publico) |
| H3.S4.M3 | Retirar `plataforma/gateway` (+ referencias residuales: P-B8, EJEC-B3) | HECHO | `./gradlew projects` exit 0 sin el módulo + `./gradlew compileJava` (árbol, jOOQ contra Postgres efímero) exit 0 + `testBarrido` 47/47 + `:cyclonedxBom` 15 SBOM + `humo.sh` contra Kong 0 fallas | `evidencia/H3.S4.M3.txt` (sección EJECUTADO) | VERIFIED en local |
| H3.S4.M4 | Despliegue en TEST (VPS) | A MEDIAS | sin acceso (sin `~/.ssh`, `:22` rechazado, proxy de la sesión sin salida al host de TEST: re-intentado 2026-12-03T04:56Z); comandos exactos y rollback actualizado en la evidencia | `evidencia/H3.S4.M4.txt` | BLOCKED (acceso) |

H3.S4.M5 (rebase tras #562 y tanda 2) queda fuera de esta sesión por diseño del plan.

### P-B8 — retiro completo del gateway viejo (EJEC-B3, autorizado por el orquestador tras el FAIL del revisor)
| ID | Microtarea | CA (binario) | DoD | Estado | Evidencia |
|---|---|---|---|---|---|
| P-B8.M1 | Ensayo D3 construye y exige `aportaya/kong:test` | `construir_imagenes.sh` sin argumentos ya no pide `MODULO=plataforma`; con `kong` construye la imagen de Kong; `arranque_completo.sh` exige `aportaya/kong:test` | `bash construir_imagenes.sh kong` exit 0 + `docker image inspect aportaya/kong:test` + `docker compose config -q` del ensayo | HECHO (Kong del ensayo). **D3 completo con los 15 servicios: BLOCKED (ENVIRONMENT, PKIX), re-intentado en EJEC-B5**; comando para la Mac en §11 | `evidencia/P-B8.txt` §1, §11 |
| P-B8.M2 | `README.md:80` apunta a `despliegue/kong/inyectar.lua` | el enlace existe | `test -f` del archivo citado | HECHO | `evidencia/P-B8.txt` §2 |
| P-B8.M3 | `despliegue/infra.yml:75` con la imagen de Kong | `imagen: aportaya/kong` | `git grep` + parse YAML | HECHO | `evidencia/P-B8.txt` §3 |
| P-B8.M4 | `.trivyignore` / `osv-scanner.toml` sin entradas del gateway que ya no aplican | cada entrada que queda está justificada sin citar al gateway | grep de lockfiles + diff | HECHO (escáner real en CI) | `evidencia/P-B8.txt` §4 |
| P-B8.M5 | `libs.versions.toml` sin entradas sin uso | ninguna entrada quitada tiene consumidor | `./gradlew projects` + `./gradlew build -x test` exit 0 | HECHO (`build -x test` literal: rojo PREEXISTENTE en jacoco de comun-web, demostrado) | `evidencia/P-B8.txt` §5 |
| P-B8.M6 | `TEST.md:542` sin `aportaya/gateway` | texto con Kong | `git grep` | HECHO | `evidencia/P-B8.txt` §6 |
| P-B8.M7 | ADR-050 «superado por ADR-059» | estado `superada por ADR-059` con el formato de la bóveda | `python3 scripts/verificar_boveda.py` | HECHO | `evidencia/P-B8.txt` §7 |
| P-B8.M8 | `despliegue/nginx/aportaya.conf` | borrado si nada lo usa | `git grep -n 'nginx/aportaya.conf'` | HECHO | `evidencia/P-B8.txt` §8 |
| P-B8.M9 | Grep de retiro del revisor | vacío fuera de texto histórico marcado | `git grep -nE '…'` | HECHO (P-B11 aplicado: las 5 de `planes/` marcadas histórico; quedan ADR-050/059 y 44 líneas de auditorías fechadas 2026-09) | `evidencia/P-B8.txt` §9–§10 |

### Pedidos aplicados en la rama por ampliación de alcance (EJEC-B2)
| Pedido | Qué se hizo | Verificación | Evidencia |
|---|---|---|---|
| P-B1 | Parche aplicado a `scripts/generar_compose.py`; `docker-compose.coolify.yml` **regenerado** con `--coolify` (no a mano) | `git diff --exit-code` tras regenerar 0 · `verificar_limites_compose.py` 0 · `config -q` 0 · Kong del compose real healthy · 200/401 · guarda CORS | `evidencia/H3.S4.M1.txt` §C |
| P-B6 | Paso `6k` en `ci.yml` (job `boveda`): test del generador, `--verificar` y `kong config parse` de las dos configs | cuerpo del paso ejecutado en la sesión: exit 0 · con deriva en `kong.yml`: `--verificar` exit 1 | `evidencia/H3.P-B6-ci.txt` |
| P-B7 | `build.gradle.kts` raíz (parche), línea del SBOM del gateway en `ci.yml`, `reconstruir-si-cambio.sh` (construye `aportaya/kong:test`), `humo.sh` (prefijos desde `kong.desplegado.yml`), `git rm -r plataforma/gateway`, retiro de `gatewaySinServlet` | ver H3.S4.M3 | `evidencia/H3.S4.M3.txt` |
| PED-D3 | `opentelemetry` con `service.name=kong` (antes `gateway`) hacia `otel-collector:4318`; test nuevo | 16/16 · span `kong` en Tempo con el Collector/Tempo/Loki de la config del lote D · traceparent del cliente conservado · Collector apagado → 5/5 200 | `evidencia/H3.PED-D3.txt` |

## Completado
Las 13 filas en `HECHO` de la tabla del lote, cada una con su salida literal en `evidencia/<ID>.txt` (H3.S3.M3 con la ronda 3 de EJEC-B5, config versionada en round-robin), y P-B8.M1 a M9, con su salida en `evidencia/P-B8.txt` §1–§10.

## A medias
### H3.S4.M4 — Despliegue en TEST
- Qué anda: nada en TEST desde esta sesión.
- Qué no anda: sin credencial SSH y el proxy de la sesión rechaza `api.aportaya.161.97.85.216.sslip.io` (403).
- Qué falta exactamente: los pasos 1–4 de `evidencia/H3.S4.M4.txt` (el 0, P-B1, ya está en la rama): `docker build … --build-arg CONFIG=kong.desplegado.yml -t aportaya/kong:test` (o `reconstruir-si-cambio.sh`), redeploy, smoke con curl y newman. **Rollback cambió**: sin `plataforma/gateway` en la rama, se vuelve con el compose de `origin/dev` y la imagen `aportaya/gateway:test` que tiene que seguir en el host (verificarlo antes de desplegar).
- Dónde quedó: rama `claude/kong-b-gateway`; nada desplegado.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H3.S4.M5 | TODO (fuera de esta sesión por plan) | merge de #562 y la tanda 2 del MVP |
| D3 completo (15 servicios) | BLOCKED (ENVIRONMENT) | Correr en la Mac de Pablo o en CI: `bash despliegue/ensayos/arranque/construir_imagenes.sh` y luego `bash despliegue/ensayos/arranque_completo.sh` (detalle y criterio en `evidencia/P-B8.txt` §11). En la nube, Gradle dentro de Docker falla con PKIX aunque Maven Central responde 200 desde el host |

## No cubierto
- **EJEC-B5 / failover ronda 3**: réplicas de aportes e identidad fueron **dobles declarados** (Python, no Spring): el apagado ordenado real de un Spring no se ejercitó. En este banco `docker stop`/`kill` producen sobre todo `Connection refused` y el control con least-connections NO reprodujo el 500 por esa vía (8 rondas); la discriminación se logró forzando el connect timeout con `docker network disconnect` (control 2/2 con 500, round-robin 5/5 sin 5xx). Latencia de cola durante el failover: 3–6 s, una petición de 15 s (sin 5xx). Sin OTel Collector en el banco. CI en GitHub no re-ejecutado.
- **ADR-059 §9**: no se encontró issue ni entrada de CHANGELOG de Kong para el defecto de `least-connections` (issues/PRs de github.com/Kong/kong y `CHANGELOG.md` de master 3.9.2–3.9.5; docs.konghq.com no resuelve desde la nube): se respalda solo con la reproducción propia.
- **EJEC-B3 / P-B8**: (1) el ensayo D3 completo con los 15 servicios no se corrió: el build Gradle dentro de Docker falla por PKIX (la CA del proxy de la sesión no está en el JDK de `eclipse-temurin`; ENVIRONMENT, mismo hallazgo de EJEC-B2). Se verificó lo que cambió: `construir_imagenes.sh kong` construye `aportaya/kong:test` de verdad, `arranque_completo.sh` pasa el paso 0 y el chequeo de las imágenes `esquema` y `kong` y se detiene en `aportaya/identidad:test` (exit 11), y el Kong del ensayo arranca con la infra del ensayo (healthy, 200/401). (2) OSV-Scanner y Trivy no se corrieron (bajar el binario fue denegado en la sesión): la quita de la excepción de webflux se respaldó con el grep de los 15 lockfiles; lo corre el job `dependencias` del CI. (3) `./gradlew build -x test` literal queda rojo por jacoco de `comun-web` (preexistente, demostrado en `evidencia/P-B8.txt` §5); el árbol completo pasa con `build -x test -x jacocoTestCoverageVerification`. (4) `despliegue/Dockerfile:48` (`COPY ${MODULO}/${SERVICIO}`) quedó igual: es genérico, nadie pasa ya `MODULO=plataforma`, y no se pudo reconstruir para verificar un cambio.
- **EJEC-B2 (dobles declarados)**: en H3.S4.M1 y PED-D3 `identidad` fue un **doble** (servidor Python de la sesión con JWKS de clave RSA sintética que responde 200); Kong, Redis, Collector, Tempo y Loki fueron reales. La traza Kong → servicio real instrumentado no se ejercitó (el doble no exporta spans; se verificó que recibe el `traceparent` con el mismo trace id).
- **Muestreo de TEST (0.1)**: no ejercitado; PED-D3 se midió con `KONG_TRACING_SAMPLING_RATE=1.0` por override de la sesión.
- **Paso `6k` y CI**: el cuerpo del paso se ejecutó en la sesión; el workflow en GitHub Actions no (lo corre el CI del PR #574).
- **Gradle**: `projects`, `compileJava`, `testBarrido`, `:cyclonedxBom` y `spotlessCheck` de `comun-pruebas`; no `./gradlew check` ni los tests de los servicios.
- **`humo.sh` con servicios arriba**: solo la parte del borde (Kong); secciones 1, 2 y 4 dependen de los servicios del ensayo D3.
- **Retiro del gateway — referencias residuales (EJEC-B2)**: RESUELTO en EJEC-B3 por P-B8 (ver la tabla P-B8 y `evidencia/P-B8.txt`); queda solo lo de P-B8.M9 / P-B11.
- **Emisión real de tokens**: los tokens de H3.S2.M3/M4/S3 se firmaron con una clave RSA **sintética** cargada en identidad por `JWT_CLAVE_FIRMA` (override de la sesión, no versionado). La validación (Kong + identidad) es real; el login real (`POST /sesiones` con MFA) no se ejercitó porque los códigos de verificación del alta no salen del servicio en local.
- **Servicios no levantados**: solo identidad y aportes (×2) corrieron. Las routes de los otros 13 servicios se probaron hasta Kong (401 sin token, @Publico enrutadas → 503 sin upstream), no hasta el servicio.
- **minio** no se pudo bajar (quay.io bloqueado): identidad arrancó igual; nada de archivos se probó.
- **Imágenes de los servicios**: el build Docker real (`despliegue/Dockerfile`) falla en esta sesión por el CA del proxy (PKIX en Gradle dentro del build). Se empaquetaron los bootJar construidos en el host con la misma etapa de runtime (scratchpad, no versionado). En TEST se usan las imágenes de `construir-todo.sh`.
- **OTel contra el collector real** (config del lote D): se usó un collector con exportador `debug` propio de la sesión.
- **Doc web de Kong**: docs.konghq.com/developer.konghq.com no resuelven desde la sesión; todo se verificó contra el código del tag 3.9.1 (schemas, handlers, kong.conf.default). El revisor con red debe confrontar las URLs listadas en `evidencia/H3.fuentes-kong-3.9.1.txt`.
- **Postman CLI**: no instalable (dl-cli.pstmn.io no resuelve); se usó newman 6.2.1 con la misma colección.
- **Rate limit en el humo**: depende del reloj; quedó solo en `evidencia/H3.S2.M2.txt`.
- **Reintentos no idempotentes**: `retries: 2` apoya en el default de NGINX (`proxy_next_upstream` no reintenta POST/PATCH); no se ejercitó un POST contra una réplica caída.
- **Regresión de módulos y CI**: no se corrieron `./gradlew check` ni el workflow de CI.

## Desvíos del plan
- EJEC-B5: P-B11 aplicado por autorización del orquestador, limitado a las 5 líneas citadas (`git diff --stat -- planes/`: 5 inserciones, 5 borrados); las auditorías `docs/auditoria-*` no se tocaron.
- EJEC-B5: el failover se re-ejecutó además con `docker network disconnect` (no pedido) porque stop/kill solos no discriminaban en este banco.
- EJEC-B3: P-B8 aplicado por autorización del orquestador. Además del pedido literal: (a) `despliegue/ensayos/arranque_completo.sh` exigía `aportaya/gateway:test` y (b) `servicios.override.yml` rompía el compose del ensayo (mem_limit vs deploy) y le ponía `JAVA_TOOL_OPTIONS` a Kong: ambos son parte de «arreglá el ensayo D3». (c) Para marcar ADR-050 con el formato de la bóveda hubo que mover su fila del índice `docs/Arquitectura/_Arquitectura.md` a «Decisiones superadas» (una línea, lo exige `verificar_boveda.py`). (d) Las imágenes base se bajaron de mirror.gcr.io por 429 de Docker Hub y se re-etiquetaron localmente; ningún Dockerfile cambió.
- EJEC-B2: P-B1, P-B6, P-B7 y PED-D3 se aplicaron en la rama del lote por **ampliación de alcance del orquestador** (archivos `scripts/generar_compose.py`, `docker-compose.coolify.yml`, `.github/workflows/ci.yml`, `build.gradle.kts`, `despliegue/host/reconstruir-si-cambio.sh`, `despliegue/ensayos/arranque/humo.sh`, `plataforma/comun-pruebas/.../SpringSinSuperficieVulnerableBarridoTest.java`).
- Se retiraron dos tests junto con el módulo: `gatewaySinServlet` (su objeto, `plataforma/gateway`, no existe; justificación en `evidencia/H3.S4.M3.txt`) y `plataforma/gateway/src/test/.../ArranqueRateLimitGatewayTest.java` (probaba el `RequestRateLimiter` de Spring; su equivalente en Kong es `evidencia/H3.S2.M2.txt`).
- `service.name` del span de Kong pasó de `gateway` a `kong` (contrato de PED-D3): la evidencia previa de H3.S2.M4 mostraba `gateway`.
- El generador emitió de una vez toda la config (routes, upstreams y plugins) en H3.S2.M1; M2–M5 y S3 verificaron cada pieza en runtime y corrigieron el generador cuando falló (versión re-verificada al final de `evidencia/H3.S2.M1.txt`).
- La imagen `aportaya/kong` y Kong en `base.yml` se escribieron durante H3.S2.M2 (hacían falta para correr Kong); H3.S4.M1 los verificó formalmente.
- `docker-compose.coolify.yml` no se tocó (generado y comparado en CI): parche P-B1.
- Postman CLI → newman 6.2.1.
- CI (`scripts/verificar_boveda.py`) exigió, por el ADR nuevo: estado `aceptada`, secciones `## Motivo` y `## Cómo se verifica`, la fila en `docs/Arquitectura/_Arquitectura.md` y la cifra de `planes/00 Plan maestro.md` (56 → 57 ADR). Los dos últimos archivos no están en la lista del lote: el cambio es una línea cada uno y lo provoca el ADR que el lote debía escribir.
- H3.S3.M3: primera corrida con 1×500 durante el stop; se corrigió `passive.tcp_failures` 3→1 y se repitió todo.

## Riesgos residuales
- **k8s (qa/prod)**: `generar_k8s.py` ya emite `aportaya/kong`, pero su plantilla del gateway conserva las sondas de Spring (`/actuator/...`), que Kong no sirve: pedido P-B10. No afecta a TEST (compose).
- **Ensayo D3**: el override arreglaba memoria solo con `mem_limit`; el compose desplegado también declara `deploy.resources.limits.memory` (ya en `origin/dev`), y compose rechazaba el proyecto. Corregido en esta rama (ancla `x-limite`); quien tenga un ensayo D3 local en otra rama lo va a ver romper igual.
- **IP del cliente en Tempo**: el span de Kong trae `http.client_ip` y `net.peer.ip`, que `attributes/redaccion` del Collector del lote D no borra (pedido P-B9).
- **Rollback de TEST**: depende de que `aportaya/gateway:test` siga en el host (ya no se puede construir desde esta rama).
- **Conflicto con el MVP**: `scripts/generar_compose.py` y `docker-compose.coolify.yml` también los cambia `claude/mvp-ejec10-entregas-stepup`; el cambio de esta rama es solo el bloque `gateway`. Se resuelve en H3.S4.M5 regenerando, nunca a mano.
- Réplica que vuelve tras `docker stop`: ~60 s hasta recibir tráfico (re-intento DNS del balanceador de Kong fijo en 30 s, `balancers.lua:27`).
- Rotación de la clave JWT: hasta `KONG_JWKS_INTERVALO` (15 s local, 30 s propuesto en TEST) un token firmado con la clave nueva da 401 en el borde si la nueva no se publicó antes como anterior.
- `X-Request-Id` del cliente se propaga (NGINX lo pisaba): pedido P-B3 a `comun-web`.
- `limit_by: ip` sin la parte de usuario de `LimitadorDeTasa`: dos personas detrás del mismo NAT comparten balde en las rutas sensibles.
- Redis caído → 500 (antes 503) en las rutas sensibles.
- En TEST, si `PERFIL_SPRING=test` y `APORTAYA_CORS_ORIGENES` está vacía, Kong no arranca (Kong trata lista vacía como `*`; la guarda es más estricta que la de `ConfiguracionCors`).
- Error log de Kong con la IP del cliente (formato fijo de NGINX).

## Decisiones y ambigüedades
- **AMB-3**: NGINX de borde retirado (no termina TLS ni sirve estáticos; verificado en `aportaya.conf` y en el compose de TEST, donde no existe). Confirmar con Pablo.
- Algoritmo **`round-robin`** (ADR-059 §9), por el defecto de `least-connections` en Kong 3.9.1 reproducido en REV-B2 y en la ronda 3. Costo: no esquiva réplicas lentas pero sanas. Confirmar con Pablo.
- Límite sensible `second: 10` (ventana fija) en lugar del token bucket 5/s ráfaga 10 de SCG: lo fija el CA de H3.S2.M2.
- Rutas públicas derivadas de `@Publico` + `operationId` (no lista a mano); el JWKS de identidad queda fuera de `/api/v1` a propósito.
- ADR numerado **059**: si el lote D usó el mismo número, el orquestador renumera.

## Pedidos a otros dueños
`sesiones/pedidos/B.md` (P-B1 … P-B7), con parches en `pedidos/P-B1-generar_compose.patch` y `pedidos/P-B7-retiro-gateway.patch`.
