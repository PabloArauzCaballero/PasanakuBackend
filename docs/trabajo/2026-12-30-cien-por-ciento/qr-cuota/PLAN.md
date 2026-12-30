# Plan — emisión de la orden de cobro de una cuota por QR externo

- Fecha: 2026-12-30 · Repos afectados: PasanakuBackend · Predecesor: `2026-12-27-cierre-recorridos` H1.S2.M4 (origen: a1 H4.S3.M11)
- Rama: `claude/cien-qr-cuota-20261230` (desde `claude/f1-union-nube-20261230`, con `origin/dev` unida)
- Resultado observable: quien tiene una cuota propia puede pedir su QR externo y la cuota se acredita solo con el aviso firmado de la pasarela.
- Kill-test: pedir la orden de una cuota por HTTP contra la pila desechable; si no existe la ruta o el mayor no cuadra, no está hecho.

## Alcance
- IN: emisión desde `aportes`, contrato, interruptor apagado por defecto, pruebas, recorrido del grupo.
- OUT: `garantia`, ERP, `tarifas`; encender interruptores; servidor, `main`, `dev`, `test`, ramas ajenas; PR.

## H1 — La cuota se puede cobrar por QR externo (nace apagado)
**CA:** Dado un participante con una cuota propia pendiente y el interruptor encendido en pruebas, cuando pide la orden dos veces, entonces recibe la misma orden; el aviso firmado la acredita una vez.
**DoD:** `:contractTest`, `:integrationTest`, `testBarrido`, `scripts/verificar_*.py`, recorrido del grupo con 0 MAL.
**Estado:** EN CURSO

### H1.S0 — Rama y descubrimiento
**CA:** la rama se puede empujar y se conoce lo existente. **DoD:** `git push` con salida 0. **Estado:** EN CURSO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S0.M1 | Comprobar que se puede empujar | el push no responde 403 | `git push -u origin claude/cien-qr-cuota-20261230` → 0 | EN CURSO |
| H1.S0.M2 | Inventario de lo que ya existe | rutas y archivos citados | `grep` sobre aportes, contrato y app | TODO |

El detalle de la emisión (H1.S1 en adelante) se escribe al cerrar H1.S0.M2.

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| La decisión del 2026-12-27 dejó la cuota por QR externo como camino cerrado (410 AP-CU21-11) | Puede haber contradicción con este pedido | Verificarlo en H1.S0.M2 antes de escribir código |
