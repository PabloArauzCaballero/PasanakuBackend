# Consumidores donde lo que corrige puede llegar antes que lo corregido

Por lectura del código en `dev` (`d3d7f9ca5`); ninguno se ejercitó ni se arregló.

## Se marcan consumidos sin efecto (misma forma)
| Consumidor | Qué pasa | Daño |
|---|---|---|
| `publicidad` · `ConsumidorDeLiberacionesKafka` → `EntregaDeCompra.alLiberarseLaRetencion` | `retencion_liberada` llega con la compra aún en `PENDIENTE_RETENCION` (núcleo retuvo y la respuesta se perdió): no coincide `retencionId`, devuelve `false` y el evento queda marcado | El stock queda reservado y la compra sin cerrar. La plata ya volvió a la persona |
| `notificaciones` · `AvisosDelCiclo.alNoAplicarAporte` | `aporte_no_aplicado` antes que `aporte_cobrado`: no cancela nada y queda marcado; después el aviso se prepara y nadie lo cancela | Un aviso queda en `CREADA` para siempre. No se envía nada falso |
| `aportes` · `CU14RevertirAporte` (`noAplicada`) | Si no encuentra el pago, no reintenta | No es silencioso: deja una fila en la bitácora para operaciones |

## Parecidos, con otra causa
| Lugar | Qué pasa |
|---|---|
| `garantia` · `AperturaAutomaticaDelExpediente` | `cuota_en_mora` procesada tarde, con la cuota ya pagada, abre igual el expediente: no pregunta el saldo actual. Nace apagado |
| `aportes` · `ReversaDePagoRepositorio.vigenteDeImporte` | Elige el pago por obligación e importe, no por transacción: con dos pagos iguales de una cuota podría marcar el otro. El saldo de la cuota queda bien |
| `aportes.reembolso_ejecutado` | Lo consume solo `nucleo-financiero`. Si CU-19 reembolsa un recargo por mora, la billetera del fondo baja y `garantia` no se entera. No vi un control que lo impida: **a confirmar, es dinero** |

## Se protegen: lanzan, no marcan el evento y se reintentan
`nucleo-financiero`: `AsentarEnElMayorLoDelSocio`, `ConsumoDeComisionDevuelta`, `ConsumoDeReembolsos`, `ConsumoDeDevolucionDelFondo`;
`notificaciones`: `aporte_aplicado` antes que `aporte_cobrado`. Dependen de que alguien reprocese la cola muerta si se agotan los reintentos.

## Sin este riesgo
`ConsumoDeAsientos` (`recargo_anulado` y `recargo_aplicado` son asientos independientes: suman igual en cualquier orden) ·
`CU21CompensarAporte` (el pago es local y existe antes de publicarse) · `ActivacionPorVerificacionKyc` · `auditoria` (solo anota) ·
`grupos` · `ConsumidorDeRevocacionesKafka` · `transparencia` (sellos y logros) · `entregas`.
