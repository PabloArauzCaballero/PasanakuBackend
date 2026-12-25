# Plan — La edad del atraso del outbox no puede dar NaN (T1)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: rojo intermitente visto en #1028 · Revisa: R3
- Resultado observable: `aportaya.outbox.edad_mas_viejo_segundos` da un número siempre que el servicio esté vivo.
- Kill-test: forzar la recolección de memoria y leer el medidor. Si da NaN, el defecto sigue.

## Alcance
- IN: `Relevo` (la medición pasa a `EdadDelAtraso`) y su prueba. OUT: los medidores de otros servicios: se revisan, no se cambian si no fallan.
- Ambigüedades registradas: ninguna de negocio.

## H1 — El medidor no depende de quién sostenga el valor
**CA:** Dado un `Relevo` que nadie referencia, cuando se recolecta la memoria, entonces el medidor da un número.
**DoD:** prueba en rojo sin el cambio y en verde con él. **Estado:** HECHO

### H1.S1 — Causa y corrección
**CA:** se sabe si afecta a producción. **DoD:** ensayo en los dos casos. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Reproducir y ver si pasa como componente de Spring | Una respuesta para cada caso | ensayo con `System.gc()` → NaN / número | HECHO |
| H1.S1.M2 | Referencia fuerte en `Relevo` | La prueba fuerza la recolección y pasa | `:plataforma:comun-mensajeria:integrationTest` → verde | HECHO |
| H1.S1.M3 | Revisar los demás medidores | Se sabe quién sostiene cada uno | lista en el reporte | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Que una referencia fuerte retenga memoria | Fuga | Solo se retiene un número, no el `Relevo` |
