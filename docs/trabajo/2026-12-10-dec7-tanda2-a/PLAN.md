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
| H1.S1.M2 | l3l5 H1.S2.M1 / H1.S2.M12 | Excepciones de matriz negativa de publicidad | huecos de publicidad bajan 4 | verificar_matriz_negativa.py | HECHO (evidencia/H1-M2-matriz-publicidad.txt; 4 tests negativos reales, sin tocar EXCEPCIONES) |
| H1.S1.M3 | dec6 H1.S1.M5 / l3l5 H1.S2.M9 | Comisión: cuatro ojos con dos peticiones | autorizante ≠ solicitante | webTest | HECHO (evidencia/H1-M3-cuatro-ojos-comision.md; dos peticiones, solicitante ≠ autorizante, contrato 3.0.0; supuesto a confirmar con Pablo. Quedan fuera «sin descuentos» y el retiro de `anotarCobroDeComision`: esperan el consumidor por evento F3.L5.M37) |
| H1.S1.M4 | dec6 H1.S1.M6 / l3l5 H1.S2.M11 | `Idempotency-Key` en servicios de apoyo | mismo key dos veces → un efecto | webTest | HECHO (evidencia/H1-M4-idempotencia-apoyo.md; auditoría + `emitirAvisoInterno` y `publicarTarifario` con `Idempotency-Key` opcional; supuesto a confirmar con Pablo) |
| H1.S1.M5 | dec6 H1.S1.M16 / l3l5 H3.S1.M4 | Pantalla de tarifario | cuatro estados | test + capturas | HECHO (evidencia/H1-M5-pantalla-tarifario.md; la pantalla ya existía: verificada con backend simulado, defecto de tabla en tablet corregido, 17/17 E2E, capturas inspeccionadas) |
| H1.S1.M6 | dec6 H1.S1.M9–M11, M14 | D25, aprobaciones, partición de webhook, anexo L2 | — | — | TODO · no iniciada en esta sesión. M9 (D25): cruza grupos, organizador, identidad, esquema y 2 frontends. M10: decisión tomada y registrada, sin código (D7 manda sobre F2.L3.M10: la admisión humana se conserva; F2.L3.M15 queda pendiente de versión de contrato). M11: permitida abierta (convertir `webhook_pasarela` en tabla particionada reescribe datos vivos de TEST; sin pasarela contratada, plazo real 24 meses). M14 (7 IDs del anexo L2): depende del emisor de tokens de servicio; las 8 copias idénticas de `ClienteConCircuito` (F1.L2.M13) no se unificaron |
