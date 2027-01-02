# Plan — restricciones y último pago (CU-27)

- Fecha: 2027-01-01 · Repo: backend · Predecesor: #1302 (levantamiento al pagar)
- Resultado observable: un pago de deuda entra siempre, y nadie queda restringido después de haber pagado todo.
- Kill-test: con dos restricciones vigentes, el abono del último pago falla.

## Alcance
- IN: `servicios/garantia` (restringir, consultar, levantar al pagar), CU-27 y su flujo.
- OUT: índice único sobre la lista, limpieza de datos guardados, pantallas, servidores.
- Ambigüedades: con varias vigentes la consulta informa el nivel más severo (supuesto, a confirmar con el dueño).

## H1 — Restringir y pagar no se traban ni se cruzan
**CA:** Dado un restringido con más de una fila vigente o una restricción en curso, cuando paga, entonces el pago entra y
solo queda restringido quien todavía debe. **DoD:** CI del PR en verde (en la Mac no se compila ni se prueba).

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Tolerar varias filas vigentes | el abono entra y levanta solo las de cobranza | CI: `CU27RestriccionesYPagoTest` | HECHO |
| H1.S1.M2 | Candado por persona al restringir y al levantar por pago | dos expedientes a la vez dejan una vigente | CI: ídem | HECHO |
| H1.S1.M3 | No restringir a quien ya pagó | en paralelo con el último pago no queda restringido | CI: ídem | HECHO |
| H1.S1.M4 | Pruebas: otro origen, castigada, sin confirmar, a mano contra pago | las cuatro pasan | CI: ídem | HECHO |

### H1.S2 — Cierre de la revisión (rama claude/f1-cierre-restricciones-20270102)

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | `puede`, origen no de cobranza y nivel sin depender del orden | las cuatro pruebas pasan | CI: `CU27OrigenYNivelTest` | A MEDIAS |
| H1.S2.M2 | Pruebas de candado deterministas | pasan con el candado y fallan sin él | CI: `CU27CandadoPorPersonaTest` y corrida con el candado vacío | A MEDIAS |
| H1.S2.M3 | Alcance del candado escrito como es | CU-27 y el comentario coinciden con el código | CI: criterios | A MEDIAS |

## Riesgos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Orden de candados persona → expediente | interbloqueo si un pago tomara el del expediente | hoy ninguno lo toma; anotado en el código |
