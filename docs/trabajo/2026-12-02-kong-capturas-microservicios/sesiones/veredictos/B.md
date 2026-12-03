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
