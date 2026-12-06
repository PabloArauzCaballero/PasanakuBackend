# Lote B — Kong como gateway, con balanceo (H3)

Rama: `claude/kong-b-gateway` desde `origin/dev`. Rol: `sesiones/EJECUTOR.md`.

## Archivos tuyos (exclusivos)
`scripts/generar_gateway.py` (y su test), `scripts/modelo.py` (solo si hace falta para upstreams/réplicas),
`despliegue/kong/**` (nuevo), `despliegue/compose/base.yml`, `docker-compose.coolify.yml`,
`despliegue/nginx/**`, `plataforma/gateway/**`, `settings.gradle.kts` (solo quitar `gateway`), `postman/**`
(colección de smoke contra Kong), un ADR nuevo en `docs/Arquitectura/` y `evidencia/H3.*`.

## NO se toca
Código de `servicios/**` y `plataforma/comun-*/**` (si un servicio necesita un cambio, va a
`sesiones/pedidos/B.md`). `despliegue/infra.yml` es del lote D/G: si necesitás declarar Kong ahí, pedilo.

## Lo que hay hoy (verificado el 2026-12-02)
- `plataforma/gateway`: Spring Cloud Gateway; `src/main/resources/rutas.yml` **generado** por
  `scripts/generar_gateway.py` desde `scripts/modelo.py` (`PREFIJOS`, `RUTAS_SENSIBLES`), con `StripPrefix=2` y
  `RequestRateLimiter` sobre Redis en las rutas sensibles (ADR-050). Revisá también `application.yml` (CORS,
  correlación, timeouts y circuit breakers, si los hay).
- `despliegue/nginx/aportaya.conf`: hace proxy a `gateway:8080` con `proxy_next_upstream`. Resolvé AMB-3.
- `servicios/identidad`: emite los JWT. Buscá la clave pública o el JWKS que expone.

## Decisiones fijas
Kong Gateway **OSS**, **DB-less**, `kong.yml` **generado** (no a mano), validado con `kong config parse` y/o
`deck file validate`. Versión fijada y verificada contra docs.konghq.com, con la URL en la evidencia. OIDC es
Enterprise: se usa el plugin `jwt` con la clave pública RS256 de identidad. Rate limit con `rate-limiting`
(policy redis). Plugins `correlation-id`, `cors` y `opentelemetry`. **Balanceo**: un `upstream` por servicio,
`targets` por réplica, `healthchecks.active` contra `/actuator/health/readiness` y `healthchecks.passive`, y el
algoritmo declarado y justificado.

## Microtareas
H3.S1.M1 → H3.S4.M4 del `PLAN.md`. H3.S3.M3 (failover) **exige `docker stop` real** de una réplica: no se mockea.
H3.S4.M3 (retirar `plataforma/gateway`) solo después de que M1 y M2 estén en `HECHO`. H3.S4.M4 (VPS TEST) solo si
tenés acceso; si no, queda `A MEDIAS` con el comando exacto para el orquestador.

## Acuerdo con el MVP (posterior al lanzamiento)
`despliegue/nginx/aportaya.conf`, `scripts/modelo.py` y `docker-compose.coolify.yml` también los cambian todas las ramas del MVP: esperá conflictos. El PR no mergea hasta #562 y la tanda 2; después va H3.S4.M5 (rebase + regenerar rutas con los endpoints nuevos).

## Insumo del MVP para H3.S4.M5 y H3.S2.M6 (2026-12-03 11:50 UTC)
- Generar Kong con el `scripts/modelo.py` de **dev después del merge de la tanda 2** (cambia en nice-mayer).
- H3.S2.M6: rutas de la pasarela simulada (EJEC-18, en `aportes.yaml`), solo fuera de producción:
  `/qr/simulador/pagos/{pagoId}`, `/qr/simulador/pagos/{pagoId}/aviso`, `/qr/simulador/grupos/{grupoId}/pagos`,
  `/qr/simulador/grupos/{grupoId}/avisos-de-pago`.
- Altas de la tanda 2: `/cuentas-bancarias/{cuentaId}/verificacion-operador`, `/entregas/mi-cobro`, `/entregas/{entregaId}`,
  `/desembolsos/estado-de-las-firmas`, `/desembolsos/{ordenId}/anulacion`, `/entregas/{entregaId}/refondeo`,
  `/billetera/retiros/{ordenId}`, `/reputacion/calificaciones/de-personas`.
- Bajas (EJEC-11): `/grupos/{grupoId}/sorteo`, `/grupos/{grupoId}/sorteo/revelacion`, `/turnos/permutas`,
  `/grupos/{grupoId}/cupos/{cupoId}/subastabilidad`, `/grupos/{grupoId}/elegibilidad-para-subasta`,
  `/grupos/{grupoId}/cupos/{cupoId}/traspasos-por-subasta`.
- Ninguna rama del MVP toca `despliegue/` ni `nginx/aportaya.conf`: el retiro de B no choca.
- Orden de merge acordado: A, D, B, I, después del merge de la tanda 2 a dev y test.
