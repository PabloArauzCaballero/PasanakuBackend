# Entregas — Lote B (Kong OSS DB-less con balanceo, H3)

> **AVANCE: 11 / 14 — 78,6 %.** (H3.S4.M1 A MEDIAS)

- Rama: `claude/kong-b-gateway` desde `origin/pablo/plataforma/kong-capturas-microservicios`
- Ejecutor: sesión de nube (rol `sesiones/EJECUTOR.md`). Fecha: 2026-12-03
- Versión fijada: **Kong Gateway OSS 3.9.1** (`kong:3.9.1`). Fuentes: `evidencia/H3.fuentes-kong-3.9.1.txt`
  (docs.konghq.com no resuelve desde la sesión de nube → se verificó contra el código del tag 3.9.1).

| ID | Microtarea | Estado | Comando del DoD | Evidencia | Peldaño |
|---|---|---|---|---|---|
| H3.S1.M1 | ADR-059 Kong reemplaza a SCG + AMB-3 (NGINX se retira) | HECHO | `grep -c` filas R/A/J/N vs fuentes (20/22/7/17) | `evidencia/H3.S1.M1.txt` | WRITTEN (documento; sin superficie de runtime) |
| H3.S2.M1 | Generador → `despliegue/kong/kong.yml` (+ `kong.desplegado.yml`) | HECHO | `kong config parse` exit 0 (las dos) + `python3 -I scripts/test_generar_gateway.py` 13/13 | `evidencia/H3.S2.M1.txt` | TESTED |
| H3.S2.M2 | `rate-limiting` redis en sensibles | HECHO | `bash rl.sh` (12 POST en 1 s) → 11.º y 12.º 429 + `Retry-After`; Redis apagado → 500 (fail closed) | `evidencia/H3.S2.M2.txt` | VERIFIED (contra identidad real) |
| H3.S2.M3 | Plugin `jwt` RS256 (clave del JWKS de identidad, re-sync en caliente) | HECHO | curl sin token 401 · vencido 401 · válido 200 (+ kid ajeno, firma ajena, token en query: 401) | `evidencia/H3.S2.M3.txt` | VERIFIED (emisión contra doble declarado: clave sintética) |
| H3.S2.M4 | `correlation-id` + `opentelemetry` | HECHO | grep del mismo `X-Request-Id` en log de Kong y de identidad + span `kong` padre del span de identidad (misma Trace ID) | `evidencia/H3.S2.M4.txt` | VERIFIED (collector de la sesión con exportador debug) |
| H3.S2.M5 | `cors` (orígenes como regex anclada; guarda de arranque) | HECHO | preflight backoffice 200 + ACAO · origen ajeno y `:42000` sin ACAO · sin orígenes/`*` en production → exit 2 | `evidencia/H3.S2.M5.txt` | VERIFIED |
| H3.S3.M1 | Upstreams (least-connections) + healthchecks activos y pasivos | HECHO | `wget 127.0.0.1:8001/upstreams/aportes.upstream/health` → 2 targets HEALTHY; Kong reporta algoritmo y healthchecks | `evidencia/H3.S3.M1.txt` | VERIFIED |
| H3.S3.M2 | 2 réplicas reales de aportes como targets | HECHO | 20× `GET /api/v1/pagos/proveedores` → 20×200; log de Kong `arriba=` 10 / 10 | `evidencia/H3.S3.M2.txt` | VERIFIED |
| H3.S3.M3 | Failover con `docker stop` real (+ `docker pause`) | HECHO | stop: UNHEALTHY t+0 s, 100/100 200 durante, 50/50 200 después · pause: UNHEALTHY t+8 s, 50/50 200 | `evidencia/H3.S3.M3.txt` | VERIFIED (1.ª corrida dio 1×500: causa y corrección registradas) |
| H3.S3.M4 | Recuperación con `docker start` real | HECHO | `/health` → HEALTHY (t+61 s) + 20 requests: 10 a `aportes-2`; 118/118 en 200 mientras volvía | `evidencia/H3.S3.M4.txt` | VERIFIED |
| H3.S4.M1 | Kong en `compose/base.yml` y `docker-compose.coolify.yml` | A MEDIAS | base: `config -q` exit 0 + `curl :80/api/v1/version` 200 · coolify: parche P-B1 verificado en copia (`config -q` 0, Kong healthy, 200/401, guarda CORS) | `evidencia/H3.S4.M1.txt` | base VERIFIED · coolify contra doble |
| H3.S4.M2 | Colección de humo contra Kong (generada) | HECHO | `newman run postman/kong/humo-kong.postman_collection.json` → 44 requests, 102 aserciones, 0 fallos (Postman CLI no instalable: newman 6.2.1) | `evidencia/H3.S4.M2.txt` | VERIFIED (local; servicios no levantados → 503 admitido en @Publico) |
| H3.S4.M3 | Retirar `plataforma/gateway` | TODO (precondición: H3.S4.M1 en HECHO; depende de P-B1) | simulado en worktree: `./gradlew projects` exit 0 sin el módulo; parche P-B7 | `evidencia/H3.S4.M3.txt` | — (no ejecutado en la rama) |
| H3.S4.M4 | Despliegue en TEST (VPS) | A MEDIAS | sin acceso (SSH rechazado, host de TEST bloqueado por el proxy de la sesión); comandos exactos en la evidencia | `evidencia/H3.S4.M4.txt` | BLOCKED (acceso) |

H3.S4.M5 (rebase tras #562 y tanda 2) queda fuera de esta sesión por diseño del plan.

## No cubierto
(se completa al cerrar)
