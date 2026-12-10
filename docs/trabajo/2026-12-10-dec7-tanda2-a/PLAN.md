# Plan — dec7-tanda2-a: filas abiertas de dec6-tanda2-a, l3l5 y dec5-tanda2

- Fecha: 2026-12-10 · Repos afectados: PasanakuBackend (rama `claude/dec7-tanda2-a-20261210`, desde `origin/pablo/tren2-20261210`) · Predecesor: `2026-12-10-dec6-tanda2-a`, `2026-12-10-dec5-tanda2`
- Resultado observable: cada fila abierta queda HECHA con salida pegada, o abierta con su motivo.
- Kill-test: `python3 .claude/hooks/plan_status.py` sobre este plan.
- Peldaño de partida: DISCOVERED.

## Alcance
- IN: filas abiertas de los tres planes, en la medida que cabe en la sesión.
- OUT: `apps/movil` (iPhone), despliegues, merge, push a dev/test/main, DDL contra TEST/producción, parámetros financieros sin fuente.

## H1 — Cerrar filas abiertas
**CA:** Dado el estado de los tres planes, cuando termina la sesión, entonces cada fila tocada tiene estado y evidencia honestos.
**DoD:** gates + un PR a dev.
**Estado:** EN CURSO

| ID | Fila origen | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|---|
| H1.S1.M1 | l3l5 H1.S2.M7 | Sorteo con entropías reveladas (dominio) | un cupo que no abre su compromiso no entra; el resultado verifica sin cambios | `:servicios:grupos:test --tests '*EntropiaDeParticipantesTest'` | HECHO (evidencia/H1-M1-sorteo-entropias.txt; solo dominio, sin endpoints ni tabla) |
| H1.S1.M2 | l3l5 H1.S2.M1 / H1.S2.M12 | Excepciones de matriz negativa de publicidad | huecos de publicidad bajan 4 | verificar_matriz_negativa.py | A MEDIAS · el clasificador del modo automático denegó por segunda vez declarar las excepciones: necesita aprobación de Pablo. Qué anda: nada nuevo. Qué falta: aprobar o escribir 4 pruebas negativas. Dónde quedó: sin cambios de código |
| H1.S1.M3 | dec6 H1.S1.M5 / l3l5 H1.S2.M9 | Comisión: cuatro ojos con dos peticiones | autorizante ≠ solicitante | webTest | TODO · exige tabla, estados y contrato versionado de tarifas (96.4); no cabe |
| H1.S1.M4 | dec6 H1.S1.M6 / l3l5 H1.S2.M11 | `Idempotency-Key` en servicios de apoyo | mismo key dos veces → un efecto | webTest | TODO · un lote por servicio |
| H1.S1.M5 | dec6 H1.S1.M16 / l3l5 H3.S1.M4 | Pantalla de tarifario | cuatro estados | test + capturas | TODO · Angular con prueba visual en 3 viewports × 2 temas |
| H1.S1.M6 | dec6 H1.S1.M9–M11, M14 | D25, aprobaciones, partición de webhook, anexo L2 | — | — | TODO · ver REPORTE |
