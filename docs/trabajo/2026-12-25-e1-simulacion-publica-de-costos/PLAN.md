# Plan — La página pública de tarifas muestra lo mismo que se cobra

- Fecha: 2026-12-25 · Servicio: `tarifas` · Predecesor: condición 98 (`…-h18`, #1121) · Origen: condición 146 (PRODUCCIÓN)
- Resultado observable: un visitante sin cuenta pregunta cuánto cuesta cargar saldo o retirar, y ve el mismo número que se cobraría hoy.
- Kill-test: simular y cotizar el mismo importe dan distinto, aunque sea un centavo.

## Hallazgos
- El simulador de la web pide `cotizarComision`, que exige sesión: un visitante recibe 401. Además pregunta por hechos que no existen.
- La cuenta estaba escrita dentro de la cotización: hacer otra para simular la duplicaría.

## Diseño
1. `PrecioDeUnaOperacion` es la única cuenta; la usan la cotización y la simulación.
2. `GET /comisiones/costo`, pública y de solo lectura: no guarda, no emite.
3. Solo cargar saldo y retirar (cobrar el turno espera la decisión de su tarifa, condición 147), solo BOB, de 0,01 a 999.999,99. Lo cierra el contrato.
4. Kong la corta por tasa, como a las otras rutas sin sesión; se guarda en caché cinco minutos.

## Alcance
- IN: `tarifas`, su contrato y la entrada pública. OUT: la pantalla (E12); el precio congelado de un grupo, que es de ese grupo.
- Ambigüedades: la tarifa del turno (0,30 % parejo o tramos) la decide el usuario. Hasta entonces la ruta no la publica.

## H1 — El costo se puede saber antes
**CA:** Dado un importe, cuando un visitante lo simula, entonces ve lo mismo que se cobraría. **DoD:** los de abajo. **Estado:** EN CURSO

### H1.S1 — Los cambios
**CA:** sin tarifa es un error, nunca cero. **DoD:** los de abajo. **Estado:** EN CURSO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Una sola cuenta | Las pruebas de la cotización pasan sin cambiarlas | `*CU30*` | TODO |
| H1.S1.M2 | La ruta pública | Al centavo y línea por línea igual que cotizar; no escribe nada | `*CU30SimulacionPublica*` | TODO |
| H1.S1.M3 | Lo que no es público | Otros hechos, otra moneda o importe fuera de rango: 400 | `*CU30SimulacionPublica*` | TODO |
| H1.S1.M4 | Límite de pedidos | La ruta tiene el límite por IP en los tres archivos de Kong | `test_generar_gateway.py` | TODO |
| H1.S1.M5 | Regresión | 0 fallas | cinco corredores y `testBarrido` | TODO |
