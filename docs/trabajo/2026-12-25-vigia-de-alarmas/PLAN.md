# Plan — Que alguien se entere si las alarmas dejan de andar (condición 173)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: #1123 (`-h22`)
- Resultado observable: si el evaluador de alarmas deja de completar vueltas, Sistemas lo ve en la campana a los 10 minutos; y una alarma de prueba deja anotado quién la vio.
- Kill-test: apagar el contenedor `alarmas` y que pasen 11 minutos sin ningún aviso.

## Alcance
- IN: señal del evaluador a `notificaciones`, vigía en ese servicio, alarma de prueba a pedido, quién vio cada aviso, correo de las críticas agrupado.
- OUT: `POST /interno/avisos/superusuarios` (E13); «tomar» una alarma y escalarla a las 4 horas (condición 140, PRODUCCIÓN); un botón en el backoffice para la prueba.
- Ambigüedades registradas: 10 minutos, dicho por la orquestadora. Se repite cada 4 horas, hasta 6 veces, como las demás alarmas.

## H1 — Las alarmas no pueden callarse sin que nadie se entere
**CA:** Dado el evaluador apagado, cuando pasan 10 minutos, entonces Sistemas recibe un aviso; cuando vuelve, recibe otro.
**DoD:** pruebas contra la base real, evaluador y recorrido con los procesos levantados.
**Estado:** HECHO

### H1.S1 — Vigía y prueba
**CA:** quien vigila es otro proceso; el aviso no se duplica con dos réplicas.
**DoD:** los comandos de la tabla.
**Estado:** HECHO

SIMULACION-65: la operación de correo de E13 se probó primero con un doble y después contra su código (`ec33ec3e7`). El doble de `test_avisos.py` cubre correcto (200/202), límite (muchas juntas, sin superusuarios) e inválido (503 y sin respuesta).

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | La señal queda guardada | solo la cuenta de las alarmas la deja; nunca retrocede | `:servicios:notificaciones:integrationTest --tests '*Vigia*'` → verde | HECHO |
| H1.S1.M2 | El vigía avisa a los 10 minutos y cuando vuelve | 9:59 calla, 10:00 avisa una vez por rol; dos réplicas no duplican | mismo comando → verde | HECHO |
| H1.S1.M3 | Queda quién vio cada aviso | el primero que lo marca queda, y nadie lo pisa | `integrationTest --tests '*AvisoInterno*'` → verde | HECHO |
| H1.S1.M4 | El evaluador deja la señal solo tras una vuelta completa | con una regla sin evaluar no la deja | `python3 -B test_avisos.py` → OK | HECHO |
| H1.S1.M5 | Alarma de prueba a pedido (ALR-43) | suena enseguida y se apaga sola | mismo comando → OK | HECHO |
| H1.S1.M6 | Las críticas de una misma vuelta van en un solo correo | ocho críticas, un pedido | mismo comando → OK | HECHO |
| H1.S1.M7 | Recorrido con procesos reales | evaluador apagado → aviso → vuelve → prueba vista por una persona | recorrido → salida pegada | HECHO |
| H1.S1.M8 | Las alarmas de Cumplimiento van reservadas | fuera de Cumplimiento no se ve código, detalle ni cantidad, tampoco en el log | `python3 -B test_avisos.py` y `:plataforma:comun-pruebas:test --tests '*AlarmasContratoTest'` → verde | HECHO |
| H1.S1.M9 | Lo que pidieron R3 y R4 | primer aviso tarde, correo caído y arranque, con su prueba | `test_avisos.py` e `integrationTest --tests '*Vigia*'` → verde | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Se cae `notificaciones` | se caen el vigía y la campana juntos | el contenedor `alarmas` queda «no sano» y las críticas van por correo desde `identidad` |
