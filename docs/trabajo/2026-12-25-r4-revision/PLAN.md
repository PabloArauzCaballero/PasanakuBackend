# Plan — Revisión independiente R4

- Fecha: 2026-12-25 · Repos afectados: pasanakubackend · Predecesor: ninguno
- Resultado observable: quien fusiona sabe qué commit exacto revisó R4, qué se ejecutó y qué falta.
- Kill-test: un visto sin commit exacto, o un pendiente que no figura en el reporte.

## Alcance
- IN: leer, ejecutar pruebas y dar o negar el visto.
- OUT: corregir código, fusionar, desplegar.
- Lo reservado no está acá: lo tiene la orquestadora.

## H1 — Vistos para TEST y PRODUCCIÓN
**CA:** Dado un cambio asignado, cuando R4 lo revisa, entonces queda su veredicto sobre un commit exacto.
**DoD:** el commit y lo ejecutado figuran en el `REPORTE.md`.
**Estado:** A MEDIAS

### H1.S1 — Revisiones
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Última unión para TEST (#1196) | Veredicto sobre `a40bdfc84` | Suites en verde | HECHO |
| H1.S1.M2 | 299 (#1201) | Veredicto sobre `c5b65fb87` | `probar_choque_del_esquema.sh` → fallos 0 | HECHO |
| H1.S1.M3 | 285 y 296 | Veredicto sobre `6d8dae675` | Suites de conversaciones, publicidad y comun-archivos | HECHO |
| H1.S1.M4 | 262, partes 2 y 3, y 300 | Veredicto sobre `6d8dae675` | Suites de conversaciones y notificaciones, y prueba de acceso ajeno | HECHO |
| H1.S1.M5 | 116, 120, 216 y 218 no empeoran respecto de `test` | Respuesta escrita para D1 | Comparación `origin/test` contra la punta | HECHO |
| H1.S1.M6 | Revisiones de PRODUCCIÓN pendientes | Veredicto sobre cada punta | Suites de cada una | TODO |
| H1.S1.M7 | 303, semillas sin repetidos | Veredicto sobre `c1d62f3a0` | Esquema dos veces, siembra dos veces y controles | HECHO |
| H1.S1.M8 | 302, invitar por número | Veredicto sobre `18e035a6c` | Suites de grupos, identidad y notificaciones | HECHO |
