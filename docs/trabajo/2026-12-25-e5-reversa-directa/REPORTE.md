> **AVANCE: 4 / 5 — 80 %.** La quinta (M5) se descarta de este trabajo: falta definir el reclamo del que nacería.

# Reporte — La reversa directa no vale para compras entregadas ni pagos con QR (condición 132)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e5-soporte-20261225-h14`, encima de `-h10` (#1088)
- Peldaño de evidencia alcanzado: `VERIFIED` en el servicio, por HTTP y con el rol real de la base.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Pedir o autorizar a mano la reversa de una compra entregada se rechaza con AP-CU14-11 | `:servicios:nucleo-financiero:integrationTest --tests '*CU14ReversaDirectaTest'` | PASS |
| H1.S1.M2 | La de un pago con QR, a un negocio o entre personas, con importe o sin él, se rechaza con AP-CU14-12; con el interruptor encendido pasa | la misma, y `CU14BeneficiarioNoDecideTest` y `CU14RechazarReversoTest` con el interruptor | PASS |
| H1.S1.M3 | Una solicitud pendiente de antes no se ejecuta, y se puede rechazar | la misma | PASS |
| H1.S1.M4 | Los demás caminos siguen andando | suite completa del servicio | PASS, 1331 pruebas |

## A medias
Ninguna.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M5 | DESCARTADO de este trabajo; condición 134, para producción. Hasta entonces una compra entregada no tiene devolución manual | Definir el reclamo de una compra ya pagada al negocio. El que existe (CU-162) es de compras todavía retenidas |

## Evidencia
```text
./gradlew :servicios:nucleo-financiero:{test,integrationTest,webTest,contractTest} :plataforma:comun-pruebas:testBarrido --continue
BUILD SUCCESSFUL in 9m 44s
test 172 · integrationTest 945 · webTest 190 · contractTest 20 · testBarrido 4 · fallas 0 · salteadas 0
```
Quién usa la reversa directa: se buscó en todos los servicios quién llama a `/billetera/reversos` o a CU-14, y nadie lo hace; solo
personas. Los caminos que devuelven dinero solos tienen el suyo y sus pruebas están en la suite: reembolso de cuotas
(`ConsumoDeReembolsos`), comisión devuelta (`ConsumoDeComisionDevuelta`) y retención de una compra que se cancela (CU-13).

- **Asientos:** los rechazos no generan ninguno; se comprueba que no queda contra-asiento y que el saldo de quien pagó no cambia.
- **Reversa:** la transferencia común se pide, la autoriza otra persona, deja un contra-asiento y el saldo vuelve a 1000.00.
- **Idempotencia, cuadre y redondeo:** no cambian; los prueban las clases de CU-14 que ya existían.
- Artifact de capturas: ninguno, sin cambio visual.

## Seguridad
- **Control:** `ReversaDirecta`, que se mira al pedir y otra vez al autorizar, en el servidor.
- **Riesgo residual:** el QR sin importe entre dos personas no deja marca en la transacción; se reconoce por el evento que emitió el
  pago. Esa tabla hoy no se purga: si algún día se purga, hay que guardar antes el dato en otro lado. La consulta recorre los eventos
  sin índice, aceptable para una acción manual y poco frecuente.

## No cubierto
- El mensaje en pantalla: no hay pantalla de reversos en `dev`.
- El interruptor encendido en un entorno desplegado.

## Desvíos del plan
- M5 sale del trabajo por lo que se explica arriba.

## Riesgos residuales
- Con el interruptor apagado, un pago con QR hecho por error no se puede devolver por esta vía.

## Decisiones y ambigüedades
- Un pago con QR entre dos personas se trata como pago con QR. Confirmado por la orquestadora: cerrado por ahora.
- El interruptor (`REVERSO_DE_PAGO_CON_QR_HABILITADO`) nace apagado en todos los entornos. Encenderlo lo decide la persona dueña.
