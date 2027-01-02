# Plan — levantar la restricción al pagar (CU-27 criterio 3)

- Fecha: 2027-01-01 · Rama: `claude/f1-levantar-al-pagar-20270101` (desde `dev`)
- Resultado observable: quien salda su última deuda deja de estar restringido sin que nadie lo haga a mano.
- Kill-test: dos últimos pagos a la vez y la restricción queda puesta.

## Alcance
- IN: levantamiento en la misma transacción del abono, su evento e historial, `ck_lista_retiro_motivado`, CU-27 y flujos.
- OUT: cerrar expedientes por pago tardío y qué hacer ante una reversa posterior (decisiones del dueño); servidores.
- Ambigüedad: `pagarLaLevanta` es falso en cuanto no queda deuda; se toma como «la restricción es de las que se
  levantan pagando» (de cobranza). A confirmar con el dueño.

## H1 — La restricción se levanta sola
**CA:** dado un restringido, cuando se acredita el último pago, entonces queda levantada a nombre del sistema.
**DoD:** pruebas `CU27*` contra PostgreSQL y CI. **Estado:** EN CURSO

### H1.S1 — Levantamiento
**CA:** atómico e idempotente. **DoD:** `CU27LevantamientoAlPagarTest`. **Estado:** EN CURSO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Levantar en la transacción del abono | `retirado_en` con motivo y sin persona | `criterio3` | HECHO |
| H1.S1.M2 | Parcial, duplicado, concurrencia, reversa | cada caso como CA | pruebas de la clase | HECHO |
| H1.S1.M3 | CU-27, flujos y restricción de la base | `verificar_criterios` sin divergencias | salida del verificador | HECHO |
| H1.S1.M4 | CI en verde | todos los checks | PR | TODO |
