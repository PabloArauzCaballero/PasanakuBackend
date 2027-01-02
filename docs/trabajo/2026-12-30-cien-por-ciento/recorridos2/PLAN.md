# Plan — recorridos finales (cien-recorridos2)

- Fecha: 2026-12-30 · Rama: `claude/cien-recorridos2-20261230` (desde `claude/f1-union-nube-20261230` + `dev`)
- Resultado observable: cada fila de recorrido queda probada en una pila desechable con servicios reales, o con lo que falta escrito.
- Kill-test: una fila en HECHO sin salida pegada en `evidencia/` de su plan.

## Alcance
- IN: las seis filas del encargo y los defectos que sus recorridos encuentren, con su prueba.
- OUT: servidor, `main`/`dev`/`test`, ramas ajenas, CI real, interruptores fuera de la pila, teléfono real, TEST, firmas.

## H1 — Recorridos y demostraciones en la pila desechable
**CA:** Dado cada fila, cuando se ejercita el camino real en la pila, entonces su resultado observado queda pegado.
**DoD:** salida del recorrido en `evidencia/` del plan de origen.
**Estado:** A MEDIAS

### H1.S1 — Filas
**CA:** cada fila tiene estado con evidencia. **DoD:** `python3 .claude/hooks/plan_status.py`. **Estado:** A MEDIAS

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | avisos-erp-y-huella H3.S1.M2: salida de plata con dictamen sintético solo en la pila | la salida de plata se recorre | salida pegada | HECHO — 28/28; `../../2026-12-27-avisos-erp-y-huella/evidencia/03-salida-de-plata-en-la-pila.txt` |
| H1.S1.M2 | e13-roles H4.S1.M5 y cierre-roles H1.S1.M11: recorrido por cargo en el backoffice | cada cargo recorrido | salida y capturas | HECHO (2027-01-01): los 37 cargos resueltos desde la pantalla (`../../2026-12-31-final-recorridos/`, `../../2027-01-01-pantalla-cobranza/evidencia/`) |
| H1.S1.M3 | cierre-roles H1.S1.M12: reclamo de entrega con servicios reales | el reclamo llega al final | salida pegada | HECHO — 41/41; `../../2026-12-27-cierre-roles/evidencia/H1.S1.M12-reclamo-de-entrega.txt` |
| H1.S1.M4 | cierre-tableros H1.S1.M12: Cumplimiento y Soporte sin reportes reservados | no aparecen | salida pegada | HECHO — 13/13 en la pila y 16/16 pruebas; `../../2026-12-27-cierre-tableros/evidencia/H1.S1.M12-sin-reservados.txt` |
| H1.S1.M5 | t2-integracion H3.S5.M10 y cierre-recorridos H1.S2.M10: seis casillas | cada casilla probada | salida pegada | A MEDIAS — tres casillas probadas por pantalla; faltan cargar rechazada, pagar por QR y errores de la entrega |
| H1.S1.M6 | octava-rescate H1.S1.M17: SBOM con escaneo de secretos en rojo | el SBOM sale igual | salida pegada | HECHO — `../../2026-12-28-octava-rescate/evidencia/H1.S1.M17-sbom-con-escaneo-rojo.txt` |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Pila completa en 15 GB | no arranca todo junto | levantar solo los servicios de cada recorrido |
