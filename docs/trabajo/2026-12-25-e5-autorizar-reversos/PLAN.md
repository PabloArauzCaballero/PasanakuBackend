# Plan — Pedir y autorizar reversos, devoluciones y reembolsos desde el backoffice

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend (`nucleo-financiero`, `tarifas`, `aportes`, `apps/backoffice`) · Predecesor: `2026-12-25-e5-beneficiario-no-decide` (#1088)
- Resultado observable: quien tiene `REVERSO_AUTORIZAR` ve lo pendiente con importe, motivo, quién lo pidió y el asiento que
  genera; autoriza o rechaza, y si no puede, la fila dice por qué.
- Kill-test: pedir un reverso y que otra persona no tenga dónde verlo.

## Hallazgos (con ruta)
- `POST /billetera/reversos`, `/autorizacion` y `/rechazo` existen; `GET /contabilidad/reversos` lista los hechos, no lo pendiente.
- `POST /comisiones/{devengoId}/devoluciones` y `/autorizacion`: no hay lista. `POST /pagos/reembolsos/{id}/aprobacion`: tampoco.
- `ContraAsientoDelReverso` invierte el asiento original línea por línea: la vista previa sale de esas mismas líneas.
- `/operacion/reversos` es de solo lectura, con `AUDITORIA_LEER`.

## Alcance
- IN: tres lecturas de pendientes con `REVERSO_AUTORIZAR`; la pantalla con pedir, autorizar y rechazar; borrar sus cinco líneas de
  `tareas-que-no-cierran.txt` al unir la rama de E13.
- OUT: permisos y roles; incidentes y riesgo, y disputas (otra rama).
- Decidido por la orquestadora: quien pidió no autoriza; si nadie puede, se dice y lo resuelve otra persona del cargo. La reversa
  de una compra entregada va solo por Soporte, y la de un pago QR espera la confirmación de la persona: sin botón.
- Ambigüedades: ¿esas dos también las rechaza el servidor? Supuesto: sí debería, porque la pantalla no es barrera (95.6.1).
  Confirmado: también las rechaza el servidor (condición 132, `-h14`).
- El reembolso y la devolución de comisión no tienen cómo rechazarse: solo se autorizan. A confirmar: orquestadora.
- Lo ya devuelto de una transacción de billetera sale del cálculo único de E11 (condición 135). Falta sumarlo acá cuando suba.

## H1 — Lo pendiente se ve y se resuelve
**CA:** Dada una solicitud pendiente, cuando otra persona del cargo abre Reversos, entonces la ve con su importe, motivo,
solicitante y asiento, y la autoriza o la rechaza.
**DoD:** suites de los tres servicios y del backoffice, E2E completos, controles; capturas miradas.
**Estado:** TODO

### H1.S1 — Lecturas
**CA:** solo con el permiso, paginadas, las más viejas primero, con el motivo por el que esta sesión no puede decidir.
**DoD:** pruebas con el rol real y matriz negativa.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Reversos pendientes con la vista previa del asiento | la vista previa es igual al contra-asiento que se escribe después | prueba de integración → PASS | HECHO |
| H1.S1.M2 | Devoluciones de comisión pendientes | importe, moneda, motivo y solicitante | prueba de integración → PASS | HECHO |
| H1.S1.M3 | Reembolsos solicitados | igual | prueba de integración → PASS | HECHO |

### H1.S2 — Pantalla
**CA:** cargando, vacío, error, sin permiso y «no podés, porque…» resueltos.
**DoD:** unitarias, axe y E2E.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Lista de pendientes con las tres clases | cada fila dice de qué clase es | unitaria → PASS | TODO |
| H1.S2.M2 | Autorizar y rechazar con confirmación y sin doble envío | un solo pedido por acto | unitaria + E2E → PASS | TODO |
| H1.S2.M3 | Pedir un reverso desde una transacción | sin escribir identificadores | unitaria + E2E → PASS | TODO |
| H1.S2.M4 | Prueba visual | sin recortes, consola limpia | 3 anchos × 2 temas, miradas | TODO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| #1088 cambia al unirse | códigos y contratos se mueven | esta rama va encima de esa |
