# Plan — Avisar cuando una restitución queda esperando (ALR-19)

- Fecha: 2026-12-25 · Rama: `claude/e6-observabilidad-proveedores-20261225-h10` (parte de las alarmas de #1026) · Predecesor: `2026-12-25-restitucion-pendiente` (#1041)
- Resultado observable: Tesorería recibe un aviso en la campana si un reverso lleva más de 24 horas sin poder hacerse.
- Kill-test: un pendiente de 25 horas no hace sonar nada.

## Alcance
- IN: la función de conteo, la regla, el procedimiento y, en `avisos.py`, el aviso por casos nuevos.
- OUT: cobrar o cerrar la restitución (lo decide Pablo).

## H1 — El pendiente avisa
**CA:** Dado un reverso que no se pudo hacer hace más de 24 horas, cuando corre el evaluador, entonces avisa a Tesorería. **DoD:** abajo. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Contar los pendientes | 25 horas cuenta; 2 horas, un reverso hecho y uno rechazado, no | base real, como `rol_alarmas` | HECHO |
| H1.S1.M2 | Regla y procedimiento | El contrato de alarmas los acepta | `AlarmasContratoTest`, `test_avisos.py` | HECHO |
| H1.S1.M3 | Avisar los casos nuevos con la alarma ya encendida (R3), en todas las que cuentan casos | Había 1, aparecen 3 más: avisa | `test_avisos.py` | HECHO |
