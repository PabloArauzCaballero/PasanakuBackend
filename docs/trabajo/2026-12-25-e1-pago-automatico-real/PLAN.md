# Plan — El pago automático de la cuota, de verdad

- Fecha: 2026-12-25 · Servicio: `aportes` · Predecesores: #1040, #1052 y `…-h8` · Origen: condición 49
- Resultado observable: quien lo enciende con su segundo factor ve su cuota cobrada el día que vence, a su nombre; si no le alcanza, se entera y la cuota sigue pendiente.
- Kill-test: con todo conectado, el pago sale a nombre del proceso, o la cuota figura pagada sin débito.

## Diseño
1. El trabajo de las 00:30 busca las cuotas que vencen hoy o ya vencieron, con el pago encendido, impagas y sin un pago en proceso.
2. A `grupos` le pregunta, con la identidad de servicio, **quién es hoy la persona** de esa participación y si el período sigue abierto. No se guarda al encender: una participación puede cambiar de manos.
3. Pide el débito a nombre de esa persona, igual que si lo hubiera tocado ella (#1052). **No pregunta el saldo**: quien decide es `nucleo-financiero`, al debitar. Así no hay un segundo saldo que pueda discrepar.
4. Si no alcanza, el pago queda `RECHAZADO` y sale `aportes.aporte_compensado`, que `notificaciones` convierte en aviso (rama de E12). Se intenta una vez por día mientras dure la gracia; después, nunca más. El evento trae `avisar`: solo el primer fallo y el del último día.

La clave es `auto:<fecha>`: un intento por cuota y por día, aunque corran dos réplicas.

## Alcance
- IN: lo de arriba; el pacto con `grupos`; el interruptor de despliegue.
- OUT: la ruta de `grupos` (es de E17: va contra un doble hasta que exista); las pantallas; pagar una cuota ya en mora.
- Decisión provisional de la orquestadora (2026-12-25; ella la informa al usuario): un intento por día hasta la mora, con aviso solo del primer fallo y del último intento. Si la persona paga a mano o lo apaga, no se intenta más.

## H1 — La cuota se cobra sola, a nombre de la persona
**CA:** Dada una persona con el pago encendido y saldo, cuando vence su cuota, entonces se pide un débito a su nombre y la cuota queda pagada con el débito hecho. **DoD:** pruebas con el rol real y regresión de `aportes`. **Estado:** HECHO

### H1.S1 — El cobro
**CA:** una vez por cuota y día, a nombre de quien corresponde. **DoD:** las de abajo. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Preguntar por la persona y el período a `grupos`, con pacto | Correcto, límite e inválido; sin respuesta no se cobra | `:servicios:aportes:test --tests '*TitularParaCobroPorHttp*'` | HECHO (`evidencia/pruebas.txt`) |
| H1.S1.M2 | Pedir el débito a nombre de la persona | `usuarioId` es el suyo; la cuota queda pagada recién con el débito | `:servicios:aportes:integrationTest --tests '*CU21PagoAutomatico*'` | HECHO (`evidencia/pruebas.txt`) |
| H1.S1.M3 | No alcanza: aviso, y se reintenta al día siguiente | Un intento por día; dos réplicas, uno solo | idem | HECHO (`evidencia/pruebas.txt`) |
| H1.S1.M4 | Interruptor de despliegue, apagado por omisión | Apagado, encender responde AP-CU21-16; encendido sin credencial, el servicio no arranca | `--tests '*ArranquePagoAutomatico*'` | HECHO (`evidencia/pruebas.txt`) |
| H1.S1.M5 | Avisar solo el primer fallo y el del último día; nada después de la gracia | Con cuatro intentos fallidos salen dos avisos; un pago a mano rechazado se avisa siempre | `--tests '*CU21PagoAutomatico*'` | HECHO (`evidencia/pruebas.txt`) |
| H1.S1.M7 | Si se apaga con la tanda empezada, no cobrar (P1 de R6) | Apagada o tomada por otra persona en el medio: ningún pago; a la vez, después de apagada no aparece ningún cobro | `--tests '*CU21PagoAutomatico*'` | HECHO (`evidencia/pruebas.txt`) |
| H1.S1.M8 | Contar aparte el débito de un pago que figura rechazado (P2 de R6) | La métrica sube con ese resultado | `:servicios:aportes:test --tests '*ConsumidorDeAportesAplicados*'` | HECHO (`evidencia/pruebas.txt`) |
| H1.S1.M9 | Espera de 24 horas tras recuperar la clave | Lo de antes se cobra; lo nuevo no se enciende | `*CU21PagoAutomaticoRechazos*` | HECHO |
| H1.S1.M10 | Unión con dev y -h7 | 0 pruebas fallidas | `union.txt` | HECHO |
| H1.S1.M6 | Regresión de `aportes` | 0 fallas | los cinco corredores | HECHO (`evidencia/pruebas.txt`) |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Se enciende antes de que `grupos` tenga la ruta | No cobra, y la persona cree que sí | El interruptor va último en el orden de despliegue; la métrica `aportes_pago_automatico_sin_datos` lo muestra |
