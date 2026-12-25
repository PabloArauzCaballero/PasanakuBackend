# Plan — Las alarmas críticas llegan por correo a los superusuarios

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend (`identidad`, `notificaciones`) · Predecesor: `2026-12-25-e13-roles-segregacion` (H3.S1.M4)
- Resultado observable: cuando suena una alarma crítica, cada superusuario de sistemas recibe un correo con los códigos de las alarmas.
- Kill-test: pedir el aviso y que ningún superusuario tenga su notificación.

## Alcance
- IN: la operación que pide el evaluador de alarmas de E6, a quién se avisa, el tope propio y el correo.
- OUT: el evaluador y la cuenta que lo usa (E6); que cada operador compruebe su correo (E12, #1103); pantallas.
- Ambigüedades: los 40 correos por día son sintéticos; lo confirma quien opera la plataforma.

## H1 — El aviso sale
**CA:** Dadas dos alarmas críticas, cuando el evaluador pide avisar, entonces cada superusuario tiene un solo correo con las dos.
**DoD:** pruebas de los dos servicios con su rol real, y el recorrido con los servicios levantados.
**Estado:** EN CURSO

### H1.S1 — Servidor
**CA:** solo la cuenta de alarmas lo puede pedir y ningún texto libre llega al correo. **DoD:** suites en verde. **Estado:** EN CURSO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Operación en `identidad`: destinatarios, clave repetida, tope y sin superusuarios | Un pedido por clave; sin nadie, `AP-CU08-19`; pasado el tope, 429 | `CU08AvisoASuperusuariosTest` y `AvisoASuperusuariosWebTest` | HECHO |
| H1.S1.M2 | Correo en `notificaciones` | Uno por persona, sin gastar la parte reservada a los códigos | `CU80AvisoDeAlarmasTest` y `ConsumidorDeAvisosDeAlarmasTest` | HECHO |
| H1.S1.M5 | Observaciones de R4: cupo en correos, propio en los dos sentidos | Con el de alarmas lleno salen los avisos comunes, y al revés | `CU83TopeDeCorreoTest` | HECHO |
| H1.S1.M6 | Observaciones de R4: la prueba la dice el pedido; más de 50 personas; clave con otras alarmas; día en UTC | Ningún número escrito en el código decide que es prueba | `CU08AvisoASuperusuariosTest`, `CU80AvisoDeAlarmasTest` | HECHO |
| H1.S1.M7 | Aviso cuando las alarmas dejan de revisarse (evento de E6) | Un correo por evento, sin cuenta de servicio | `ConsumidorDeAlarmasSinRevisarTest`; falta el productor, que está en la rama de E6 | HECHO |
| H1.S1.M8 | La matriz de roles del backoffice conoce la cuenta de alarmas, sin ninguna sección | El rol nuevo no abre pantallas | `yarn turbo run test:front --filter=@aportaya/backoffice` | HECHO |
| H1.S1.M9 | Alarma reservada de Cumplimiento (`ALR-00`): correo aparte, sin código ni cantidad | El correo no dice cuál es | `CU80AvisoDeAlarmasTest` | HECHO |
| H1.S1.M3 | Recorrido con los servicios levantados | Pedido por HTTP, evento por Kafka y notificación en la base, una sola vez | pedido real, `evidencia/recorrido.txt` | HECHO |
| H1.S1.M4 | Un correo de verdad llega a una casilla | El correo está en la casilla | `ALR-41` en TEST, con #1103 y la rama de E6 | BLOQUEADO (acción sobre TEST: la hace quien lo despliega) |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Un superusuario sin correo comprobado | No le llega; queda registrado como no enviado | #1103 lo pide al entrar al backoffice |
