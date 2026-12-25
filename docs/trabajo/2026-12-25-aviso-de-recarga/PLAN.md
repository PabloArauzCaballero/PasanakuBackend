# Plan — El aviso firmado de la pasarela para recargas (condición 123, partes a y b)

- Fecha: 2026-12-25 · Rama: `claude/e6-observabilidad-proveedores-20261225-h21` · Predecesor: #1107
- Resultado observable: cuando la pasarela avisa que una recarga se pagó, el saldo llega enseguida, sin esperar a la próxima pregunta.
- Kill-test: un aviso falso, repetido o de otra persona no puede sumar ni un centavo por sí solo.

## Alcance
- IN: la ruta del aviso en `nucleo-financiero`; la verificación de firma de las cuotas pasa a la plataforma para no copiarla.
- OUT: el adaptador de la pasarela real (c) y la conciliación (f), que esperan al usuario.

## Decisiones
| Decisión | Por qué |
|---|---|
| El aviso solo dispara la pregunta al banco por esa orden. No se lee su importe ni su estado | Lo único que acredita sigue siendo la respuesta del banco. Un aviso falso no vale nada, aunque se filtre el secreto |
| Si después de preguntar la orden sigue esperando, se responde 503 | La pasarela reintenta. Así también llega el pago de una orden de hace más de 72 horas |
| Sin un adaptador que lea el aviso, la ruta rechaza todo (401) | Cerrado por omisión en producción, hasta que exista la pasarela |
| No se guarda el cuerpo del aviso | No decide nada; lo que queda es lo que contestó el banco |

## H1 — El aviso apura, no acredita
**CA:** Dado un aviso con firma válida, cuando el banco confirma esa orden, entonces se acredita una sola vez. **DoD:** abajo. **Estado:** HECHO

SIMULACION-65 (no hay pasarela real): aceptado = firma válida y el banco confirma. limite = repetido, tres a la vez, borde de los 5 minutos, orden de hace más de 72 horas. invalido = firma mala, otro proveedor, cuerpo ilegible, orden inexistente, el banco no confirma, sin secreto.

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Firma en la plataforma | `aportes` se comporta igual | suites de `aportes` y `comun-dominio` | HECHO |
| H1.S1.M2 | Ruta y caso de uso | Acredita una vez; 401 y 503 donde corresponde | pruebas con base y web | HECHO |
| H1.S1.M3 | Suites, guardias, reporte y PR | En verde | suites | HECHO |
