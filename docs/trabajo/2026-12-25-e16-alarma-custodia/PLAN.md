# Plan — Función para la alarma de custodia

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: `-h17` de E6 (`7d859e4dc`), de donde sale esta rama
- Resultado observable: el evaluador de alarmas puede saber si en alguna moneda falta o sobra plata en custodia, sin ver importes.
- Kill-test: un asiento que saca plata de la custodia sin bajar lo que se debe, y la función que siga en cero.

## Alcance
- IN: `fn_ops_diferencia_de_custodia()` y su prueba.
- OUT: las reglas ALR-33 y ALR-34, el aviso y su procedimiento (los escribe E6).
- Ambigüedades registradas: si lo que va en camino (1.1.02) respalda, que responde Contabilidad: la función devuelve los dos casos. La comisión retenida cuenta como explicada, por decisión provisoria de la orquestadora.

## H1 — La alarma puede leer la diferencia
**CA:** Dado un mayor con una diferencia, cuando el rol de alarmas consulta, entonces recibe cuántas monedas y qué cuentas ajenas están en negativo, nunca cuánto.
**DoD:** prueba dirigida, esquema aplicado dos veces y verificadores en verde.
**Estado:** HECHO

### H1.S1 — La función
**CA:** como el hito.
**DoD:** M1 y M2.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Cuenta faltantes y sobrantes, con y sin lo que va en camino | cuadra, falta, sobra y en camino dan lo esperado | `:servicios:nucleo-financiero:integrationTest --tests '*DiferenciaDeCustodia*'` → 0 fallas | HECHO |
| H1.S1.M2 | Solo `rol_alarmas` la ejecuta | `svc_nucleo_financiero` recibe permiso denegado, y `rol_alarmas` no lee la tabla | mismo comando | HECHO |
| H1.S1.M3 | Lo cobrado y retenido (comisiones e impuestos) se espera en custodia | con 100 de comisión y 60 de faltante, avisa que falta | mismo comando | HECHO |
| H1.S1.M4 | Una cuenta o un hecho contable nuevo no entra sin decidir cómo cuenta en la custodia (condición 151) | al agregar `TRASPASO_COMISION` o una cuenta al plan, la prueba falla | `:servicios:nucleo-financiero:test --tests '*CustodiaClasificada*'` → 0 fallas | HECHO |
| H1.S1.M5 | Lo que el moroso le debe al fondo (1.2.02) no se espera en custodia (P1 de R1 y R3) | cada hecho contable de hoy, solo y en la secuencia del moroso, deja «sin explicar» en cero contando lo que va en camino | `:servicios:nucleo-financiero:integrationTest --tests '*HechosEnCustodia*'` → 0 fallas | HECHO |
| H1.S1.M6 | Una cuenta ajena en negativo no tapa el faltante de otra, y se dice cuál es (P2 de R6, pedido de R1) | a personas se les deben 999,99, el fondo está en −0,01 y hay 999,98: falta en una moneda y nombra 2.1.03 | `:servicios:nucleo-financiero:integrationTest --tests '*Custodia*'` → 0 fallas | HECHO |
| H1.S1.M7 | La deuda del moroso solo explica lo que le falta al fondo, y lo retenido no baja de cero (P2 de R1); se aplica sobre la versión anterior | sin plata en el fondo, después de la entrega se deben 700, hay 600 y avisa | `:servicios:nucleo-financiero:integrationTest --tests '*Custodia*'` → 0 fallas | HECHO |
