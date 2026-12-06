# Lote G — Kafka y Schema Registry (H5.S1)

Rama: `claude/kong-g-schema-registry` desde `origin/claude/nice-mayer-29szbv` (rama de integración del MVP, que ya
trae EJEC-12). Rol: `sesiones/EJECUTOR.md`. Decisión de Pablo del 2026-12-03 (~12:15 UTC): arrancar antes del merge
de la tanda 2 a dev para ganar tiempo; el PR va a `dev` y mergea **después** del merge de la tanda 2.

## Archivos tuyos (exclusivos)
`despliegue/infra.yml` (solo la parte de Kafka y el servicio nuevo del registry), `despliegue/compose/**` solo si el
registry tiene que declararse ahí, `scripts/generar_compose.py` solo si el compose es generado, un directorio nuevo
para los esquemas de eventos (proponé la ruta coherente con el repo y justificala), un script nuevo de registro de
esquemas, `inventario/kafka.md` dentro de la carpeta del trabajo, un ADR nuevo en `docs/Arquitectura/` y
`evidencia/H5.S1.*`.

## NO se toca
`plataforma/comun-mensajeria/**` y el código de `servicios/**` (es de EJEC-12 y del MVP): si hace falta un cambio,
va a `sesiones/pedidos/G.md`. Nada de `PLAN.md`, `REPORTE.md` ni del tablero.

## Decisiones fijas
- Registro de esquemas **open source** con versión fijada y verificada contra su documentación oficial (URL en la
  evidencia). Kafka hoy es `cp-kafka:7.7.1`: si elegís Confluent Schema Registry, verificá licencia (Confluent
  Community License) y compatibilidad de versión; si elegís otra opción (Apicurio, Karapace), justificala en el ADR.
- Compatibilidad **BACKWARD** por subject.
- Los esquemas salen de los payloads REALES de los eventos que hoy se publican (clases y mapeos en el código), nunca
  inventados. Si un evento no tiene payload estable, se registra como hallazgo, no se adivina.

## Microtareas
- H5.S1.M1: inventario de topics, productores y consumidores con su dueño (`kafka-topics --list` contra el compose
  real + rastreo en el código) en `inventario/kafka.md`, con cita `archivo:línea` por fila.
- H5.S1.M2: registry en infra, esquemas registrados con BACKWARD (`curl :8081/subjects` y `GET
  /config/<subject>`), y los TRES niveles del contrato: aceptado (esquema compatible), límite (campo opcional nuevo)
  e inválido (campo obligatorio quitado o tipo cambiado → 409 del registry).

## Cierre
`sesiones/entregas/G.md` con evidencia literal, PR draft a `dev` titulado `[kong-G] Kafka y Schema Registry`, y
comentario «EJECUTOR: listo para revisión».

## Decisión de Pablo (2026-12-03 13:20 UTC)
Registro de esquemas: **Confluent Schema Registry 7.7.1** (Confluent Community License; uso interno permitido), del
mismo origen que el broker `cp-kafka:7.7.1`. Karapace (Apache-2.0, API compatible) queda documentado en el ADR-064 como
reemplazo. La ambigüedad de licencia queda resuelta: el ADR-064 la registra como decisión tomada, no como pendiente.
