# Reporte — La app dice cuando la invitación no se creó (`AP-CU69-20`)

> **AVANCE: 7 / 7 — 100 %.**

- Fecha: 2026-12-26 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e4-app-marketplace-20261225-h26`
- Peldaño de evidencia alcanzado: `TESTED` en el cambio de la app; la 269 se miró con servicios reales, sin cambiar código

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | «No pudimos crear la invitación y no se envió nada. Esperá un minuto y volvé a intentar.» | `flutter test test/pasanaku/pantalla_invitar_sin_crear_test.dart` | PASS |
| H1.S1.M2 | «Volver a intentar» manda la misma invitación con la misma clave; antes solo cerraba el aviso | el mismo archivo | PASS; con la pantalla anterior, 2 en rojo |
| H1.S1.M3 | Regresión de la app | `yarn workspace @aportaya/movil test:front` | PASS |
| H1.S1.M4 | La pantalla del rechazo se lee bien en celular claro y oscuro, tablet y escritorio | guion de navegador sobre la app compilada | PASS; conserva el teléfono y reintenta con la misma clave. El 503 lo contesta un doble |
| H2.S1.M1 | Salir de un grupo sin deber nada (tres personas) | guion de navegador contra los 17 servicios | PASS; ver Evidencia |
| H2.S1.M2 | Salir debiendo una cuota: dice cuánto debe, deja pagarla y después salir | guion de navegador contra los 17 servicios | PASS; ver Evidencia |
| H2.S1.M3 | El reparto al terminar: devolución a quien se fue y lo que faltaba a quien cobró de menos | guion de navegador contra los 17 servicios, dos ciclos completos | PASS; ver Evidencia |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
```text
pantalla_invitar_sin_crear_test.dart        00:01 +4: All tests passed!
  con la pantalla anterior                  00:02 +2 -2: Some tests failed.
flutter analyze                             No issues found!
test/unidad test/contrato                   00:35 +597: All tests passed!
@aportaya/movil test:front                  05:22 +2503: All tests passed!
```
```text
269, servicios reales sobre 50c9180b7: lo que contestó el servidor y lo que se lee
grupo sin iniciar, sin aportes   previa ACREEDORA AL_INSTANTE sin importe
  antes, hoja      «No debés nada y no queda nada por devolverte.»
  después          «En cero · No debés ni te deben.»          mis-retiros SIN_DEVOLUCION
grupo iniciado, sin aportes      previa NEUTRA AL_INSTANTE sin importe: los mismos textos
grupo iniciado, una cuota        previa ACREEDORA AL_CIERRE 100.00 BOB desde 2027-01-26
  antes, hoja, después  «Hasta Bs 100,00 · … previsto para el 26 ene 2027 …», igual en los tres
  Lo que te toca        «Hasta Bs 100,00 · Cuando termine el grupo»   mis-retiros ESPERA_AL_CIERRE 100.00

salir debiendo una cuota         previa 422 AP-CU65-06 100.00 BOB
  se lee           «Debés Bs 100,00 en este grupo» y «Aportar Bs 100,00 · venció el 24 dic 2026»
  paga por pantalla (saldo 200 -> 100) y vuelve a pedirlo: previa AL_CIERRE 200.00 desde 2027-01-11
  antes, hoja, después  «Hasta Bs 200,00 · … 11 ene 2027 …», igual en los tres
grupo terminado, pagó las dos    /billetera/repartos DEVOLUCION 200.00 PAGADO
  «Bs 200,00 · En tu saldo»      saldo 100.00 -> 300.00
grupo terminado, pagó solo una   COMPLETA_BOLSA 100.00 y DEVOLUCION 100.00, PAGADOS; queda en el grupo 0.00
  quien se fue «Bs 100,00 · En tu saldo»; quien cobró de menos «Lo que faltaba de tu bolsa · Bs 100,00 · En tu saldo»
  quien no tiene nada pendiente    «No te queda nada por recibir»
```
- Artifact de capturas: ninguno publicado; se miraron en la sesión.

## No cubierto
- De «Lo que te toca»: los estados «En camino», «Esperando al grupo» y «Falta tu billetera» (el pago tardó menos de un segundo), y la tarjeta de acceso desde Grupos.
- La 269 se miró en celular y tema claro. Los vencimientos y los cambios de periodo se adelantaron en la base de prueba.
- La respuesta de un servidor real con #1200: el 503 de las pruebas y del navegador es un doble.
- Lint del repositorio, accesibilidad y goldens no se corrieron sobre este cambio.

## Desvíos del plan
- Se sube antes de la revisión visual, a pedido de la coordinación de la unión.

## Riesgos residuales
- Invitar por número no crea la invitación cuando quien la pide creó el grupo sin tener el rol `ORGANIZADOR`. Es del servidor, anterior a este cambio, avisado a la coordinación. Mientras siga así, «esperá un minuto y volvé a intentar» no le va a servir a esa persona.
- En los demás rechazos de invitar, «Volver a intentar» sigue cerrando el aviso sin reenviar.

## Decisiones y ambigüedades
- El título es «No se creó la invitación»: el genérico «No pudimos cargarlo» no describe lo que pasó.
