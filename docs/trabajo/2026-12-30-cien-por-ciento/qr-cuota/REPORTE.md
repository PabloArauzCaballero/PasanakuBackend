> **AVANCE: 8 / 10 — 80,0 %.**

# Reporte — emisión de la orden de cobro de una cuota por QR externo

- Fecha: 2026-12-30 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/cien-qr-cuota-20261230`
- Peldaño: emisión en `aportes` `REGRESSION_VERIFIED` (apagada). Recorrido del grupo: `VERIFIED_FUNCTIONAL_ONLY` con un paso en FAIL.
- **No encender el interruptor todavía**: el criterio «registro al sumar» no se cumple cuando la cuota se paga por QR.
- **H1.S2.M4 queda A MEDIAS** y no se cerró ninguna fila de origen.

## Qué quedó
- `POST /aportes/obligaciones/{obligacionId}/orden-de-cobro` (`aportes` 5.4.0): solo la cuota propia, con sesión plena; importe leído por el
  servidor con su moneda, sin comisión; `Idempotency-Key`; una sola orden vigente por cuota; vencimiento; estado validado con la cuota bloqueada.
- Se acredita solo con el aviso firmado de la pasarela (camino que ya existía).
- `CUOTA_POR_QR_HABILITADO=false` por omisión (`422 AP-CU21-21`). Encendido exige `CUOTA_POR_QR_VIGENCIA`; sin ella `aportes` no arranca.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S0.M1 | La rama se puede empujar | `git push -u origin claude/cien-qr-cuota-20261230` | rama creada |
| H1.S0.M2 | Inventario de lo existente | `grep` | ver PLAN |
| H1.S1.M1–M3 | Contrato, caso de uso, pruebas (15 nuevas) | `./gradlew :servicios:aportes:{test,webTest,contractTest,integrationTest}` | 0 fallos · `evidencia/gates.txt` |
| H1.S1.M4 | Generados al día | `scripts/regenerar.sh` | sin divergencia |
| H1.S1.M5 | Gates | `testBarrido`, `scripts/verificar_*.py`, `registrar_esquemas.py extraer --verificar` | todos rc=0, 0 deriva |
| H1.S2.M1 | Pila completa desechable | `despliegue/ensayos/ciclo_central_stack.sh` | 18 sanos |

## A medias
### H1.S2.M2 — Ciclo de grupo con cuota por QR
- Qué anda: cuotas de los periodos 1 y 3 por QR (la del 2 con saldo); dos pedidos una orden; cuota ajena, sin sesión e importe dictado
  rechazados; aviso con importe distinto `SIN_APLICAR`; aviso repetido `DUPLICADO`; grupo `FINALIZADO`, tres pozos enteros, 12 asientos del grupo
  con debe = haber = 72000.00 y 0 descuadrados.
- Qué no anda: el paso P5u («registro al sumar») en FAIL. El detalle no se publica en este repositorio; se entrega al dueño.
- Qué falta: decisión de Cumplimiento, el cambio que salga de ella y repetir el guion.
- Dónde quedó: rama de arriba; compila; interruptor apagado.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S2.M3 | BLOQUEADO (DECISION_REQUIRED) | Cumplimiento, sobre el registro con cuota por QR |

## Asientos, idempotencia, cuadre, reversa y redondeo (regla 91.6)
- Asientos y cuadre: `evidencia/grupo-cuota-qr.txt` (cuota por QR: debe 1.1.01 custodia / haber 2.1.02 grupos).
- Idempotencia: misma orden con la misma clave y con otra; ocho pedidos a la vez, una orden; mismo aviso dos veces, un pago.
- Reversa: **no ejercitada** en este trabajo (el reverso de una cuota por QR tiene su propio interruptor apagado).
- Redondeo: no hay división ni comisión; la orden es el pendiente exacto.

## Cruce de servicios (regla 98.8)
Saltos: `aportes` → `grupos` (¿es tu cuota?) → pasarela → `nucleo-financiero` por outbox. No hay contrato nuevo entre servicios.
`grupos` sin contestar responde `AP-CU21-07` y no emite (probado con doble, no apagando el contenedor).

## Evidencia
`evidencia/gates.txt` · `evidencia/grupo-cuota-qr.txt` · `guiones/cuota_por_qr.py`

## No cubierto
- Ningún proveedor real: la pasarela y el banco son dobles (regla 65). El adaptador real no existe.
- La app no tiene pantalla para pedir este QR.
- No se llena `aportes.qr_cobro` (pide datos del banco que no hay); el contenido del QR se vuelve a pedir a la pasarela.
- Traza con `correlationId` de punta a punta y caída real de `grupos`: no ejercitadas.

## Desvíos del plan
- Se envolvió `grupo_umbral.py` en vez de usarlo solo: así el paso P8, que antes nunca había terminado, corre con el autenticador ya enrolado.
- Precondiciones sintéticas en la base desechable: límites, tipo de cambio USD/BOB del día (las semillas dev traen BOB/USD) y `search_path`.
- El primer recorrido falló además en P8 por el guion y sin tipo de cambio; se corrigió y se repitió entero.

## Riesgos residuales
- Pagar con saldo mientras hay un QR abierto: el aviso del QR queda sin aplicar y lo resuelve Tesorería (camino existente).
- Los avisos de órdenes ya emitidas se acreditan aunque el interruptor se apague (a propósito: la plata ya entró).

## Preguntas de negocio (con recomendación)
1. ¿Cómo debe quedar el registro de una cuota pagada por QR? (Cumplimiento). **Recomiendo no encender hasta resolverlo.**
2. ¿Los límites de aporte valen para la cuota por QR? Recomiendo decidirlo antes de encender, y que sí.
3. ¿Cuánto vive el QR? Recomiendo 30 minutos.
4. ¿Una cuenta suspendida puede pedir el QR? Hoy no (403). Recomiendo dejarlo así hasta que Cumplimiento diga otra cosa.
5. El 2026-12-27 este camino se había dado por retirado. Confirmar que se revive; si sí, la pantalla de la app es el paso siguiente.
6. Una sola orden vigente por cuota: confirmar.
