# Plan — El resto del chat, probado con el rol real, y quitar una reacción (T1)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: `2026-12-25-t1-chat-en-vivo-rol-real` (#1084)
- Resultado observable: quien reaccionó a un mensaje puede quitar su reacción con el servicio desplegado.
- Kill-test: `CU154ReaccionarTest` con `svc_conversaciones`. Sin el permiso, quitar falla con 42501.

## Alcance
- IN: DELETE sobre `reaccion_chat`, solo esa tabla; las pruebas del chat con el rol real; el tope.
- OUT: cualquier otro permiso, las políticas de fila y el modelo.
- Ambigüedades registradas: ninguna. El permiso lo decidió la orquestadora, con cuatro condiciones.

## H1 — El chat entero con el rol real
**CA:** Dado el servicio con su rol de base, cuando una persona quita su reacción, entonces se quita la suya, queda el evento
en el feed, y la de cualquier otra persona sigue igual.
**DoD:** integración completa en verde y sabotaje en rojo. **Estado:** HECHO

### H1.S1 — Permiso acotado y pruebas
**CA:** `svc_conversaciones` borra en una sola tabla. **DoD:** las cuatro microtareas. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Pruebas del chat con el rol real | Se ve qué falla en dev | integración completa → 1 roja, CU-154 | HECHO |
| H1.S1.M2 | `reaccion_chat` en BORRABLES | Aparece un solo GRANT nuevo | `generar_ddl.py` y `test_generar_permisos.py` → OK | HECHO |
| H1.S1.M3 | Nadie quita la reacción de otra persona | Ni del otro lado ni un extraño | `--tests '*CU154*'`; sin la condición de persona → 1 roja | HECHO |
| H1.S1.M4 | La lista de tablas borrables queda fijada | Solo `reaccion_chat` | integración completa → 157 verdes | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| D1 edita `generar_ddl.py` en #1071 | Conflicto al unir | Avisada; el cambio son dos líneas en BORRABLES |
