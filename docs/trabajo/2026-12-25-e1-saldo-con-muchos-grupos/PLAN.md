# Plan — Ver el saldo tarda lo mismo con un grupo que con treinta

- Fecha: 2026-12-25 · `aportes` 4.7.0 y `nucleo-financiero` · Predecesor: el arreglo de Pablo en #1184 (`b7a5c228c`) · Origen: condición 228 (TEST)
- Resultado observable: una persona con 16 o 32 grupos ve su saldo tan rápido como una con uno, y con los mismos números.
- Kill-test: con 32 grupos, ver el saldo hace más de una llamada a `aportes`.

## Hallazgos (leídos en el código y medidos con los tres servicios reales)
- `nucleo-financiero` pedía a `grupos` las participaciones y a `aportes` el estado de cada una; `aportes`, cada vez, volvía a preguntarle a `grupos` de quién era. Con 16 grupos, 33 llamadas.
- Sin demora agregada: 1,26 s con 16 grupos y 2,33 s con 32. Con la demora que iguala a TEST: 5,05 s y 9,80 s.
- El mismo recorrido se hacía antes de cerrar una billetera.

## Diseño
1. `consultarMisCompromisos` en `aportes`: con el token de la persona, le pide a `grupos` sus participaciones una vez y suma en una sola consulta. Dos llamadas, sea cual sea la cantidad de grupos.
2. Nadie manda una participación ni un usuario: salen del token. No hay nada que falsificar.
3. Una fila por moneda: no se suman importes de monedas distintas.
4. `grupos` no contesta: 503, nunca cero. `nucleo-financiero` omite `comprometidoEnPozos` y `gastable`, como hasta ahora, y no cierra la billetera.
5. `consultarEstadoDelParticipante` sigue igual: lo usa `grupos`.

## Alcance
- IN: la operación nueva y quien la usa. OUT: la app, el libro y el cobro de la cuota (227).
- Ambigüedades: ninguna. Orden de despliegue: `aportes` antes que `nucleo-financiero`. Al revés no se rompe nada: el comprometido se omite y las billeteras no se cierran hasta que suba `aportes`.

## H1 — El saldo no depende de cuántos grupos hay
**CA:** Dada una persona con muchos grupos, cuando mira su saldo, entonces ve lo mismo que antes, sin esperar por cada uno. **DoD:** los de abajo. **Estado:** HECHO

### H1.S1 — Una sola pregunta
**CA:** ídem. **DoD:** ídem. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Los mismos números | Igual que sumar grupo por grupo, con cuotas en los once estados, un grupo terminado y uno sin cuotas; dos monedas no se suman | `*CU21MisCompromisos*` | HECHO |
| H1.S1.M2 | Solo lo propio | Lo de otra persona no se suma; sin permiso 403, sin token 401 | `*CU21MisCompromisos*`, `*MisCompromisosWeb*` | HECHO |
| H1.S1.M3 | Cuando no contestan | 503 y nunca cero; el saldo omite el comprometido; la billetera no se cierra | `*ParticipacionesDeLaSesion*`, `*HechosPorHttpPorUsuario*`, `*CU16CierreConDeuda*` | HECHO |
| H1.S1.M4 | Servicios reales | 0, 1, 16 y 32 grupos: mismos importes que antes; medida antes y después | ensayo con los tres servicios | HECHO |
| H1.S1.M5 | Regresión | 0 fallas | `aportes`, `nucleo-financiero`, `testBarrido`, `lint`, `test:front` | HECHO |
| H1.S1.M6 | Con lo que viene | E17 y #1180 se unen encima y compilan | unión de prueba | HECHO |
