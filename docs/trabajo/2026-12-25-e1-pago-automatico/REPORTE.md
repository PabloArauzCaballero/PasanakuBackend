> **AVANCE: 5 / 5 — 100,0 %.**

# Reporte — El pago automático no se ofrece mientras no cobre

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e1-dinero-servidor-20261225-h11`, sobre #1037
- Peldaño de evidencia: `TESTED`, con el rol real de la base

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Reproducidos los dos defectos: no cobra ni avisa; y, conectado contra un doble, la cuota queda `PAGADO` a nombre del proceso | prueba temporal sobre `f0b3d2aa4` | `evidencia/pruebas.txt` |
| H1.S1.M2 | Encenderlo responde AP-CU21-16 y no escribe. Apagarlo se puede siempre. Lo ajeno sigue respondiendo como lo inexistente | `integrationTest --tests '*CU21PagoAutomaticoDeLaPersona*'` | PASS |
| H1.S1.M3 | El trabajo diario apaga lo encendido, deja rastro y avisa una sola vez, también con dos réplicas a la vez | `integrationTest --tests '*CU21PagoAutomaticoApagado*'` | PASS |
| H1.S1.M4 | Contrato 2.4.0, aditivo: `disponible` le dice a la app si ofrecerlo | `webTest --tests '*PagoAutomatico*'` | PASS |
| H1.S1.M5 | Regresión de `aportes`: 652 pruebas, 0 fallas | `check webTest integrationTest contractTest sagaTest` | PASS |

## A medias
ninguna.

## Pendiente
ninguna microtarea. Conectarlo de verdad quedó fuera de este plan: ver «Riesgos residuales».

## Dinero (regla 91.6)
No mueve plata, no crea asientos y no toca cuotas ni importes. Los cinco puntos no aplican, salvo la idempotencia: dos corridas seguidas o a la vez dejan un solo apagado y un solo aviso.

## Seguridad (regla 90.6)
- Amenaza: que el rechazo sirva para saber si una participación ajena existe. Control: la pertenencia se comprueba antes. Prueba: `sinConectarNoSeEnciende`.
- El aviso lleva solo identificadores y el motivo. `usuarioId` va si la persona ya pagó alguna cuota con su saldo; si no, `aportes` no sabe quién es y el campo no sale.

## No cubierto
- La regresión completa se corrió antes de sumar `usuarioId`; después, solo las pruebas dirigidas.
- Que `notificaciones` mande el aviso: lo hace E12, y todavía no está.
- La corrida en un servidor desplegado.

## Desvíos del plan
ninguno.

## Riesgos residuales
- **Sigue sin haber pago automático.** Conectarlo va en el PR siguiente, con el pago a nombre de la persona y «pagada» solo cuando el débito ocurrió.
- El aviso sale en la corrida de las 00:30. Quien lo tenga encendido no se entera antes de esa hora.
- Una cuota que ya cayó en mora por esto no se corrige sola: la consulta de `docs/operacion/pago-automatico-apagado.md` la encuentra.

## Decisiones y ambigüedades
- Se apaga la preferencia en vez de dejarla encendida y avisar, porque la pantalla tiene que decir la verdad. Cuando exista, la persona lo enciende de nuevo.
