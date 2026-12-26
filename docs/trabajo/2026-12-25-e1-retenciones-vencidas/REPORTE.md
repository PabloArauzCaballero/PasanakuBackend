> **AVANCE: 6 / 6 — 100 %.**

# Reporte — El saldo apartado vuelve solo cuando vence

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e1-dinero-servidor-20261225-h54`
- Peldaño de evidencia: `REGRESSION_VERIFIED` en este servicio. En TEST, sin verificar.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Con la aplicación levantada y el rol real de la base, la retención vencida se libera sin que la prueba llame a nada | `*CU13VencenSolas*` | PASS, 1 prueba. Sin el `@Scheduled`, falla |
| H1.S1.M2 | Retiro, inversión, autoridad, disputa, antifraude, entrega confirmada, billetera congelada y no vencidas siguen igual | `*CU13RetencionesVencidas*` | PASS |
| H1.S1.M3 | Contra la entrega, contra la cancelación (40 vueltas) y dos copias a la vez: una sola, y el saldo coincide con el libro | `*CU13RetencionesVencidas*` | PASS |
| H1.S1.M4 | Una que falla no frena a las demás, se cuenta y sale en la corrida siguiente | `*CU13RetencionesVencidas*` | PASS |
| H1.S1.M5 | La entrega a tiempo que avisa 23 horas tarde se cobra; la que nadie entregó vuelve; con `-` no queda programado y el servicio arranca | `*CU13MargenDeLaCompra*`, `*CU13VencimientoApagado*` | PASS |
| H1.S1.M6 | Regresión | `nucleo-financiero`, `testBarrido` | PASS: 1.553 pruebas, 0 fallas |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
```text
./gradlew :servicios:nucleo-financiero:{check,webTest,integrationTest,contractTest,testBarrido}
test 179 · webTest 216 · integrationTest 1135 · contractTest 19 · testBarrido 4 -> 0 fallas, 0 omitidas

En la primera corrida, testBarrido dio 2 fallas de forma: una constante llamada TOPE y un archivo de prueba de 306 lineas.
Se renombro la constante y se partio el archivo. Despues de eso se repitieron test, webTest, contractTest, testBarrido y las
12 pruebas de integracion de este cambio (0 fallas); las otras 1123 de integracion son de antes de ese renombre.
```
Lo que pide la regla 91.6:
1. **Asientos:** ninguno, y es lo correcto. Apartar y soltar no mueven plata entre cuentas: el saldo pasa de retenido a disponible en la misma billetera (380,00 / 120,00 → 500,00 / 0,00).
2. **Idempotencia:** la segunda corrida libera 0 y sigue habiendo un solo aviso. Dos copias a la vez con 21 retenciones: 21 liberadas entre las dos, un aviso por cada una.
3. **Cuadre:** `SUM(CREDITO) - SUM(DEBITO)` de `movimiento_billetera` = disponible + retenido = 500,00, antes y después.
4. **Reversa:** no aplica, porque no hay asiento. El pago posterior de una ya devuelta se rechaza (`AP-CU13-03`) y no deja asiento.
5. **Redondeo:** no hay divisiones.

- Para antes de desplegar: `evidencia/contar-antes-de-desplegar.sql` (base de `nucleo-financiero`) y `evidencia/entregas-sin-pagar.sql` (base de `publicidad`).
- Artifact de capturas: ninguno, sin cambio visual.

## Para quien opera
1. Antes de encenderlo por primera vez, `entregas-sin-pagar.sql` tiene que dar cero. Si no, se despliega con `APORTAYA_RETENCION_VENCIMIENTO_CRON=-` y se resuelven esas compras.
2. Después de una caída de casi un día: arrancar con `-`, dejar que `publicidad` termine sus reintentos y volver a encenderlo.

## No cubierto
- El recorrido completo con `publicidad` real (cierre de la compra, stock y aviso). `publicidad` ya escucha el aviso y tiene sus propias pruebas.
- La caída se simuló con el reloj; no se apagó ningún servicio.
- Las dos consultas corrieron contra una base vacía.

## Desvíos del plan
- La primera versión esperaba la retención con la billetera tomada y se trababa con la cancelación. La encontró la prueba de carreras. Ahora no espera.
- El margen y el apagado se agregaron por la revisión.

## Riesgos residuales
- Una entrega que `publicidad` no logra avisar hasta más de 24 horas después de vencer se devuelve a quien compró, y el negocio queda sin cobrar. ALR-09 avisa a los 10 minutos de una entrega sin pagar: hay casi un día para actuar.
- `CU13RetenerSaldo.vencerCaducadas` sigue sin que nadie la llame y no distingue motivos. Conviene quitarla.
- Quien compró puede recuperar su saldo hasta un día después de la fecha que ve en la compra.

## Decisiones y ambigüedades
- Decidido por la orquestadora: una compra en reclamo, o de un negocio frenado, se suelta igual. Dónde iría el freno está en el plan.
- El margen de 24 horas es técnico. Si el negocio prefiere otro, cambia una variable (mínimo una hora).
