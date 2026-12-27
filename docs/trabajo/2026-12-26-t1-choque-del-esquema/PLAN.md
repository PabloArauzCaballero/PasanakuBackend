# Plan — El despliegue repite el cambio de base si choca con un servicio en marcha

- Fecha: 2026-12-26 · Repos afectados: PasanakuBackend · Predecesor: ensayo del pase del 2026-12-26 (condición 299)
- Resultado observable: si el cambio de base da `deadlock detected`, el guion espera, repite hasta tres intentos y lo deja anotado.
- Kill-test: `despliegue/host/pruebas/probar_choque_del_esquema.sh` con fallos.

## Alcance
- IN: `reconstruir-si-cambio.sh`, su prueba y una prueba nueva con el choque de verdad.
- OUT: cualquier otro error del esquema, que frena como hoy; detener los servicios antes, que es un paso de la guía.

## H1 — Un choque pasajero no frena el pase
**CA:** Dado un servicio que consulta mientras cambia la base, cuando chocan, entonces el guion repite solo; con otro error, frena.
**DoD:** los comandos de la tabla. **Estado:** HECHO

### H1.S1 — Guion del servidor
**CA:** lo de la tabla. **DoD:** lo de la tabla. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Reintento acotado, sólo para el esquema y sólo ante el choque | tres intentos como máximo, cada uno anotado | `probar_choque_del_esquema.sh` → `fallos: 0` | HECHO |
| H1.S1.M2 | La prueba del guion completo vuelve a correr | incluye el portal de socios | `probar_reconstruir.sh <carpeta>` → `fallos: 0` | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Repetir sobre una base a medias | base distinta del código | PostgreSQL deshace la transacción entera; la prueba exige «la base quedo como estaba» |
