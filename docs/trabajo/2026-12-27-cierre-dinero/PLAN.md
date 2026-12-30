# Plan — Cierre de dinero: votación frenada, transferencias, cuenta suspendida y avisos

- Fecha: 2026-12-27 · Repos afectados: PasanakuBackend (grupos, identidad, notificaciones, nucleo-financiero, garantia, aportes, backoffice y app) · Predecesor: los seis planes de origen que se nombran abajo
- Rama: `claude/f1-cierre-dinero-20261227`, desde `dev` 01862b914. Corte: 23:00 UTC del 27/12.
- Resultado observable: Soporte o Riesgos frenan una votación abusiva con motivo y el grupo se entera; quien transfiere entiende por qué no se pudo; quien tiene la cuenta suspendida o restringida sabe qué puede hacer.
- Kill-test: buscar una votación en el backoffice y no poder frenarla; transferirse a una misma y recibir un 201.

## Alcance
- IN: las tareas de abajo, en ese orden, cada una terminada antes de la siguiente.
- OUT: encender disolución, reemplazo o traspaso; cambiar la regla de la cuota con saldo (no pide código); ramas ajenas, `dev`, `test` y `main`.
- Reutiliza: `e12-autenticador…-h28` (condición 195, H1), `e4-app-marketplace…-h6` (pantalla de cuenta suspendida) y `…-h23` (textos), que no están en `dev`.
- Ambigüedades registradas: las de cada plan de origen; las nuevas, en el REPORTE.

## H1 — Lo pedido para hoy
**CA:** Dado cada caso del plan de origen, cuando ocurre, entonces la persona ve lo que ese plan pide.
**DoD:** la prueba de cada fila en verde, y en rojo sin su cambio; al final el módulo entero de lo tocado y los `scripts/verificar_*.py`.
**Estado:** HECHO (2026-12-30, plata-hecha)

### H1.S1 — Tareas, en orden
**CA:** los de origen. **DoD:** la tabla. **Estado:** HECHO (2026-12-30, plata-hecha)

| ID | Microtarea (origen) | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M0 | Traer la condición 195 (e12y H1) | Una votación la cancela solo quien la propuso y sin votos | `:servicios:grupos:integrationTest --tests '*CU63Cancelar*'` → verde | HECHO |
| H1.S1.M1 | Permiso propio (e12y H2.S1.M1) | Otro rol recibe 403 | prueba web de `grupos` y semilla dos veces → verde | HECHO |
| H1.S1.M2 | Frenar con motivo, quién y cuándo (e12y H2.S1.M2) | Sin motivo 400; el rastro no se edita | prueba de base con el rol del servicio → verde | HECHO |
| H1.S1.M3 | Aviso a todo el grupo (e12y H2.S1.M3) | Uno por integrante, sin nombres ni motivo interno | prueba de `notificaciones` → verde | HECHO |
| H1.S1.M4 | Buscar y frenar en el backoffice (e12y H2.S2.M1) | Cuatro estados, sin doble envío | specs del backoffice y capturas miradas | HECHO |
| H1.S1.M5 | La app avisa antes de votar (e12y H2.S2.M2) | Antes de confirmar y solo a quien propuso | `flutter test` y capturas miradas | HECHO |
| H1.S1.M6 | Mensajes al transferir (e1 H4.S2.M18) | «No se pudo comprobar» ≠ «no existe»; a una misma se rechaza; importe cero y texto inválido, claros | pruebas de `nucleo-financiero` y de la app → verde | HECHO |
| H1.S1.M7 | El correo del código dice qué se autoriza (e1 H4.S2.M7) | Un texto por operación, sin cuenta ni importe | `:servicios:identidad:test --tests '*PlantillaCorreo*'` → verde | HECHO |
| H1.S1.M8 | «Ver cómo va» en una cuota en proceso (e4 suspendida H1.S2.M5) | No se ofrece un segundo pago | `flutter test test/cuenta_suspendida` → verde | HECHO |
| H1.S1.M9 | Botón de soporte según el servidor (e4 suspendida H1.S2.M6) | 403 `AP-SEG-02`: sin botón; encendido: abre, lee y contesta | `flutter test test/cuenta_suspendida` → verde | HECHO |
| H1.S1.M10 | El enlace avisa si ya hay un pedido tuyo (e4 288 H1.S1.M6) | Se ve al abrirlo | pruebas de `grupos` y de la app → verde | HECHO |
| H1.S1.M11 | Avisos de restricción y levantada (e12q H2.S1.M1) | Un aviso por restricción | prueba con el pacto → verde | HECHO |
| H1.S1.M12 | Aviso de recargo (e12q H2.S1.M2) | Uno por recargo; importe solo en la app y el correo | prueba con el pacto → verde | HECHO |
| H1.S1.M13 | Cierre | 0 fallos nuevos | módulos enteros y `scripts/verificar_*.py` | HECHO (2026-12-30, plata-hecha): backend entero, app y web en verde y los `verificar_*.py` en 0. `CU83TopeDeCorreoTest`, que había fallado una vez de cinco, pasó hoy en esta corrida; la causa sigue sin encontrarse. `servicios/notificaciones/src/test/java/bo/aportaya/notificaciones/CU83TopeDeCorreoTest.java:14`. Evidencia: `evidencia/cien-plata-hecha-20261230.txt` |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| El corte llega antes que la última tarea | Algo queda afuera | Punta estable por tarea; lo que falte se lista |
| Otras sesiones suben la versión de los mismos contratos | Choque al unir | La unión reacomoda el número; cada subida se anota en el REPORTE |
