# Plan — Un aviso de pago rechazado no puede dejar la cuota pagada (condición 110)

- Fecha: 2026-12-25 · Rama: `claude/e6-observabilidad-proveedores-20261225-h16`, desde dev · Predecesor: hallado al hacer #1079
- Resultado observable: si la pasarela avisa que un pago fue rechazado, la cuota sigue pendiente y no se mueve dinero.
- Kill-test: un aviso firmado con `"evento":"pago.rechazado"`. Hoy la cuota queda PAGADA.

## Alcance
- IN: `aportes`, el aviso de la pasarela: solo el que confirma un pago mueve dinero.
- OUT: qué hacer con la plata que entra y no corresponde a la cuota (#1079).

## Decisión
El adaptador del proveedor dice si el aviso confirma un pago, porque es quien conoce sus nombres. Un tipo desconocido no confirma: se guarda y no acredita.

## H1 — Solo una confirmación mueve dinero
**CA:** Dado un aviso firmado que no confirma, cuando llega, entonces queda guardado y la cuota no cambia. **DoD:** pruebas con base. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Reproducir sobre dev | La prueba falla porque la cuota queda pagada | `integrationTest` en rojo | HECHO |
| H1.S1.M2 | Acreditar solo si confirma | Rechazado, vencido, vacío o desconocido: DESCARTADO, sin pago ni evento | la misma prueba en verde | HECHO |
| H1.S1.M3 | Repetidos, desordenados y a la vez | Un solo cobro si hay confirmación, en cualquier orden | pruebas con base | HECHO |
| H1.S1.M4 | Suites, guardias y reporte | En verde | cinco tareas de `aportes` | HECHO |
