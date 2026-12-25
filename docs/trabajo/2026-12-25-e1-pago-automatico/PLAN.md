# Plan — El pago automático no se ofrece mientras no cobre

- Fecha: 2026-12-25 · Servicio: `aportes` · Predecesor: #1037 · Origen: hallazgo de E12, leído en el código
- Resultado observable: nadie puede encender un pago automático que no cobra, y a quien ya lo tenía encendido se le apaga y se le avisa.
- Kill-test: con el adaptador que corre hoy, encenderlo responde 200.

## Causa
El adaptador que trae el saldo y el período (`DatosAjenosNoDisponibles`) responde siempre vacío. La persona puede encenderlo, pero el trabajo diario no cobra ninguna cuota y no avisa. Además, el cobro sale con el identificador del proceso y no con el de la persona.

## Alcance
- IN: rechazar el encendido; apagar y avisar lo ya encendido; decirle a la app que no lo ofrezca; la consulta para operación.
- OUT: conectarlo de verdad. Va en otro PR, junto con «pagada solo cuando el débito ocurrió» y con el pago a nombre de la persona.
- Ambigüedades: ninguna. No hay bandera: quien dice si se puede ofrecer es el propio adaptador.

## H1 — Nadie cree que su cuota se paga sola si no es cierto
**CA:** Dado el servidor de hoy, cuando una persona enciende el pago automático, entonces lee que todavía no está disponible y que pague antes de la fecha. **DoD:** pruebas con el rol real y regresión de `aportes`. **Estado:** HECHO

### H1.S1 — El corte
**CA:** no se enciende y lo encendido se apaga con un aviso. **DoD:** las de abajo. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Reproducir los dos defectos | Encendido, vencido y sin cobro ni aviso; y el cobro a nombre del proceso | prueba temporal sobre el código anterior | HECHO (`evidencia/pruebas.txt`) |
| H1.S1.M2 | Rechazar el encendido con AP-CU21-16; apagar siempre se puede | No escribe | `:servicios:aportes:integrationTest --tests '*CU21PagoAutomaticoDeLaPersona*'` | HECHO (`evidencia/pruebas.txt`) |
| H1.S1.M3 | Apagar lo encendido y avisar una vez, con rastro | Un aviso con dos corridas y con dos a la vez | `:servicios:aportes:integrationTest --tests '*CU21PagoAutomaticoApagado*'` | HECHO (`evidencia/pruebas.txt`) |
| H1.S1.M4 | Contrato 2.4.0: `disponible` y el código nuevo | La app sabe si ofrecerlo | `:servicios:aportes:webTest --tests '*PagoAutomatico*'` | HECHO (`evidencia/pruebas.txt`) |
| H1.S1.M5 | Regresión de `aportes` | 0 fallas | `check webTest integrationTest contractTest sagaTest` | HECHO (`evidencia/pruebas.txt`) |
