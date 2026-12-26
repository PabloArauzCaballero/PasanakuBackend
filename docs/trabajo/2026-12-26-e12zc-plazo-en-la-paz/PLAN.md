# Plan — Los plazos de defensa terminan a la medianoche de La Paz (condición 282)

- Fecha: 2026-12-26 · Repos afectados: pasanakubackend (identidad) · Predecesor: ninguno
- Resultado observable: la persona puede responder o apelar una medida sobre su cuenta hasta las 23:59:59 de La Paz del último día hábil.
- Kill-test: apelar a las 22:00 de La Paz del último día y recibir un rechazo.

## Alcance
- IN: límites de descargo, apelación y resolución de CU-134, y el calendario con el que se cuentan; la corrección de los plazos abiertos ya guardados (agregada: la decidió F1).
- OUT: el resto de los usos de la zona horaria (condición 281); la app y el backoffice, que ya muestran hora de La Paz.
- Ambigüedades registradas: F1 pide que los vencidos en las últimas 4 horas vayan a una bandeja. No hay una para expedientes de medida: supuesto, quedan en la bitácora y en la salida del guion para Cumplimiento. A confirmar por F1.

## H1 — El plazo es el de La Paz
**CA:** Dado el último día del plazo, cuando la persona apela a las 23:59:59 de La Paz, entonces se acepta; a las 00:00:00 del día siguiente, no.
**DoD:** suite de `identidad` en verde y las pruebas nuevas fallando con el cálculo anterior.
**Estado:** HECHO

### H1.S1 — Servidor
**CA:** el límite no depende de la zona en la que llega el momento.
**DoD:** la tabla.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Cálculo común de `PlazoHabil` | Los tres casos y los bordes dan 23:59:59 de La Paz | `PlazosDeMedidaTest` → PASS | HECHO |
| H1.S1.M2 | Apelar y decidir en el borde, con base real | 22:00 y 23:59:59 entran, 00:00:00 no | `CU134PlazoEnLaPazTest` → PASS; con el cálculo anterior → FAIL | HECHO |
| H1.S1.M3 | Sin regresión | 0 fallas | `:servicios:identidad:build` e `integrationTest` → 0 fallas | HECHO |

### H1.S2 — Plazos ya guardados
**CA:** los abiertos ganan 4 horas una sola vez; los demás no cambian.
**DoD:** la tabla.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Consulta de conteo | Separa abiertos de recién vencidos; sin permiso da error y no 0 | ensayo en PostgreSQL 16 → `evidencia/ensayo-guion.txt` | HECHO |
| H1.S2.M2 | Guion de corrección con rastro | Dos corridas: la segunda en 0; quien apela mientras corre no se toca | ensayo y `CU134PlazosGuardadosTest` → PASS | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Correr el guion antes de desplegar | Los plazos que se abran en el medio quedan con la hora anterior | Volver a correrlo: es seguro repetirlo |
