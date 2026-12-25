# Lote C — Inventario de microservicios (H4.S1.M1 y H4.S1.M2) — SOLO LECTURA

Rama: `claude/kong-c-inventario` desde `origin/dev`. Rol: `sesiones/EJECUTOR.md`.

## Archivos tuyos
Solo `docs/trabajo/2026-12-02-kong-capturas-microservicios/inventario/matriz.md`, `inventario/propuesta.md`
y `evidencia/H4.*`. No tocás código.

## Qué hacer
1. **Matriz** de los 15 servicios de `servicios/` (aportes, auditoria, cumplimiento, entregas, erp, garantia,
   grupos, identidad, inversiones, notificaciones, nucleo-financiero, organizador, publicidad, tarifas,
   transparencia): tablas que posee (por las migraciones en `sql/` y por las entidades), endpoints
   (por el OpenAPI de cada servicio), eventos Kafka que produce y consume, llamadas HTTP salientes
   (`*PorHttp*`) y nivel (`descriptor.yml`). Contrastá contra `docs/CasosDeUso`, `docs/Modelos` y `docs/entidades`.
   DoD: el conteo de tablas de la matriz es igual al del modelo; las diferencias se listan.
2. Mirá también, en `origin/claude/nice-mayer-29szbv` (MVP en curso), qué agrega a cada servicio, para que la
   propuesta no choque con ese trabajo.
3. **Propuesta**: qué bounded contexts conviven hoy en un mismo servicio y conviene separar (candidatos a
   evaluar, **no a crear por defecto**: cobros/pagos QR y conciliación, sorteo u orden de cobro, reputación y
   debido proceso, KYC frente a identidad, archivos, disputas y reclamos, contabilidad). Por cada uno:
   - justificación 98.7 (ciclo de datos propio, perfil de riesgo, escala, o frontera de equipo) **o** "no
     conviene, porque…";
   - framework: Spring Boot + `plataforma/comun-*` por defecto; otro solo con una razón técnica concreta;
   - contrato OpenAPI esbozado, eventos, nivel ADR-037, dependencias sincrónicas (máximo 2 saltos, 98.2.5);
   - plan expand → migrate → contract de las tablas que se mudan y la saga si mueve dinero;
   - ruta y upstream en Kong.
   Incluí también el veredicto inverso: servicios actuales que **deberían fusionarse** (98.7: "siempre cambian juntos").
4. Terminá con la lista corta para que Pablo apruebe (H4.S1.M3), ordenada por valor/riesgo.
