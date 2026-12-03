# Entregas — Lote B (Kong OSS DB-less con balanceo, H3)

> **AVANCE: 11 / 14 — 78,6 %.** A MEDIAS: H3.S4.M1 (compose de TEST, depende de P-B1) y H3.S4.M4 (sin acceso al VPS). TODO: H3.S4.M3 (precondición). Ningún test en rojo.

- Rama: `claude/kong-b-gateway` desde `origin/pablo/plataforma/kong-capturas-microservicios`
- Ejecutor: sesión de nube (rol `sesiones/EJECUTOR.md`). Fecha: 2026-12-03
- Peldaño del lote: **VERIFIED en local** para S2 y S3 (camino real con identidad y dos réplicas reales de aportes, Kong real, Redis real, `docker stop` real). TEST sin verificar. No es `REGRESSION_VERIFIED`: no se corrió la regresión de los módulos ni el gate de CI.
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
| H3.S3.M1 | Upstreams (least-connections) + healthchecks activos y pasivos | HECHO | `wget 127.0.0.1:8001/upstreams/aportes.upstream/health` → 2 targets HEALTHY; Kong reporta algoritmo y healthchecks | `evidencia/H3.S3.M1.txt` | VERIFIED |
| H3.S3.M2 | 2 réplicas reales de aportes como targets | HECHO | 20× `GET /api/v1/pagos/proveedores` → 20×200; log de Kong `arriba=` 10 / 10 | `evidencia/H3.S3.M2.txt` | VERIFIED |
| H3.S3.M3 | Failover con `docker stop` real (+ `docker pause`) | HECHO | stop: UNHEALTHY t+0 s, 100/100 200 durante, 50/50 200 después · pause: UNHEALTHY t+8 s, 50/50 200 | `evidencia/H3.S3.M3.txt` | VERIFIED (1.ª corrida dio 1×500: causa y corrección registradas) |
| H3.S3.M4 | Recuperación con `docker start` real | HECHO | `/health` → HEALTHY (t+61 s) + 20 requests: 10 a `aportes-2`; 118/118 en 200 mientras volvía | `evidencia/H3.S3.M4.txt` | VERIFIED |
| H3.S4.M1 | Kong en `compose/base.yml` y `docker-compose.coolify.yml` | HECHO | base: `config -q` 0 + `curl :80/api/v1/version` 200 · coolify: P-B1 aplicado, regenerado (`git diff --exit-code` 0), `config -q` 0, Kong del compose real healthy, 200 / 401 (sin token, vencido, firma alterada), guarda CORS | `evidencia/H3.S4.M1.txt` §C | VERIFIED en local (identidad = doble declarado; TEST sin desplegar) |
| H3.S4.M2 | Colección de humo contra Kong (generada) | HECHO | `newman run postman/kong/humo-kong.postman_collection.json` → 44 requests, 102 aserciones, 0 fallos (Postman CLI no instalable: newman 6.2.1) | `evidencia/H3.S4.M2.txt` | VERIFIED (local; servicios no levantados → 503 admitido en @Publico) |
| H3.S4.M3 | Retirar `plataforma/gateway` | TODO (precondición: H3.S4.M1 en HECHO; depende de P-B1) | simulado en worktree: `./gradlew projects` exit 0 sin el módulo; parche P-B7 | `evidencia/H3.S4.M3.txt` | — (no ejecutado en la rama) |
| H3.S4.M4 | Despliegue en TEST (VPS) | A MEDIAS | sin acceso (SSH rechazado, host de TEST bloqueado por el proxy de la sesión); comandos exactos en la evidencia | `evidencia/H3.S4.M4.txt` | BLOCKED (acceso) |

H3.S4.M5 (rebase tras #562 y tanda 2) queda fuera de esta sesión por diseño del plan.

## Completado
Las 11 filas en `HECHO` de la tabla, cada una con su salida literal en `evidencia/<ID>.txt`.

## A medias
### H3.S4.M1 — Kong en los dos compose
- Qué anda: `despliegue/compose/base.yml` levanta Kong como `gateway` (8080 interno, 80 publicado, `read_only`, healthcheck `kong health`); `docker compose config -q` exit 0; `curl :80/api/v1/version` 200 con las cabeceras del borde. NGINX retirado del perfil `base` (AMB-3).
- Qué no anda: `docker-compose.coolify.yml` sigue con `aportaya/gateway:test` (Spring).
- Qué falta exactamente: que el dueño de `scripts/generar_compose.py` aplique `pedidos/P-B1-generar_compose.patch`, regenere con `--coolify` y lo mergee (CI compara el archivo con el generador: editarlo a mano rompe CI). El parche se verificó en una copia: `config -q` 0, Kong healthy, 200/401, guarda de CORS.
- Dónde quedó: rama `claude/kong-b-gateway`; compila/valida; el archivo de TEST sin tocar.

### H3.S4.M4 — Despliegue en TEST
- Qué anda: nada en TEST desde esta sesión.
- Qué no anda: sin credencial SSH y el proxy de la sesión rechaza `api.aportaya.161.97.85.216.sslip.io` (403).
- Qué falta exactamente: los pasos 0–4 de `evidencia/H3.S4.M4.txt` (aplicar P-B1, `docker build … --build-arg CONFIG=kong.desplegado.yml -t aportaya/kong:test`, redeploy, smoke con curl y newman, rollback documentado).
- Dónde quedó: rama `claude/kong-b-gateway`; nada desplegado.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H3.S4.M3 | TODO | H3.S4.M1 en HECHO (P-B1 aplicado y desplegado) + pedido P-B7 (raíz `build.gradle.kts`, `ci.yml`, `despliegue/host`, `humo.sh`, test `gatewaySinServlet`). Simulado: sin el módulo `./gradlew projects` exit 0 |
| H3.S4.M5 | TODO (fuera de esta sesión por plan) | merge de #562 y la tanda 2 del MVP |

## No cubierto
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
- El generador emitió de una vez toda la config (routes, upstreams y plugins) en H3.S2.M1; M2–M5 y S3 verificaron cada pieza en runtime y corrigieron el generador cuando falló (versión re-verificada al final de `evidencia/H3.S2.M1.txt`).
- La imagen `aportaya/kong` y Kong en `base.yml` se escribieron durante H3.S2.M2 (hacían falta para correr Kong); H3.S4.M1 los verificó formalmente.
- `docker-compose.coolify.yml` no se tocó (generado y comparado en CI): parche P-B1.
- Postman CLI → newman 6.2.1.
- CI (`scripts/verificar_boveda.py`) exigió, por el ADR nuevo: estado `aceptada`, secciones `## Motivo` y `## Cómo se verifica`, la fila en `docs/Arquitectura/_Arquitectura.md` y la cifra de `planes/00 Plan maestro.md` (56 → 57 ADR). Los dos últimos archivos no están en la lista del lote: el cambio es una línea cada uno y lo provoca el ADR que el lote debía escribir.
- H3.S3.M3: primera corrida con 1×500 durante el stop; se corrigió `passive.tcp_failures` 3→1 y se repitió todo.

## Riesgos residuales
- Réplica que vuelve tras `docker stop`: ~60 s hasta recibir tráfico (re-intento DNS del balanceador de Kong fijo en 30 s, `balancers.lua:27`).
- Rotación de la clave JWT: hasta `KONG_JWKS_INTERVALO` (15 s local, 30 s propuesto en TEST) un token firmado con la clave nueva da 401 en el borde si la nueva no se publicó antes como anterior.
- `X-Request-Id` del cliente se propaga (NGINX lo pisaba): pedido P-B3 a `comun-web`.
- `limit_by: ip` sin la parte de usuario de `LimitadorDeTasa`: dos personas detrás del mismo NAT comparten balde en las rutas sensibles.
- Redis caído → 500 (antes 503) en las rutas sensibles.
- En TEST, si `PERFIL_SPRING=test` y `APORTAYA_CORS_ORIGENES` está vacía, Kong no arranca (Kong trata lista vacía como `*`; la guarda es más estricta que la de `ConfiguracionCors`).
- Error log de Kong con la IP del cliente (formato fijo de NGINX).

## Decisiones y ambigüedades
- **AMB-3**: NGINX de borde retirado (no termina TLS ni sirve estáticos; verificado en `aportaya.conf` y en el compose de TEST, donde no existe). Confirmar con Pablo.
- Algoritmo `least-connections` (ADR-059 §9). Confirmar con Pablo.
- Límite sensible `second: 10` (ventana fija) en lugar del token bucket 5/s ráfaga 10 de SCG: lo fija el CA de H3.S2.M2.
- Rutas públicas derivadas de `@Publico` + `operationId` (no lista a mano); el JWKS de identidad queda fuera de `/api/v1` a propósito.
- ADR numerado **059**: si el lote D usó el mismo número, el orquestador renumera.

## Pedidos a otros dueños
`sesiones/pedidos/B.md` (P-B1 … P-B7), con parches en `pedidos/P-B1-generar_compose.patch` y `pedidos/P-B7-retiro-gateway.patch`.
