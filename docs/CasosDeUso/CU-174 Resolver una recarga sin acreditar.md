---
tags:
  - caso-uso
  - modulo/10-billetera-custodia-y-dinero-electronico
codigo: CU-174
criticidad: critica
actores: [Tesorería, Sistema]
normas: [Ley 393 (libros y conservación), Ley 453 (derechos del consumidor)]
---

# CU-174 — Resolver una recarga sin acreditar

> **Objetivo.** Que toda recarga que el banco cobró llegue al saldo de la persona o quede registrada con quien la resuelva, aunque el pago haya llegado tarde.

## Actores y disparador

- **Actor principal:** dos personas de Tesorería. El sistema pregunta, acredita y registra.
- **Disparador:** el banco confirma una [[orden_recarga]] que no se puede sumar al saldo.

## Precondiciones

1. El banco confirma el cobro de esa orden, con su propia referencia.
2. Se conoce la orden: una respuesta por otra referencia es una [[discrepancia_proveedor]] y no mueve dinero.

## Flujo principal

1. Una orden venció sin pago. El sistema le sigue preguntando al banco durante 72 horas, cada 15 minutos.
2. El banco dice que la cobró por el importe pedido: se acredita, una sola vez. Los topes y la fecha del movimiento son los del día en que la persona pagó; el asiento lleva la fecha de hoy.
3. Si no se puede acreditar, en la misma transacción queda una fila en `recarga_sin_acreditar` con su motivo y su asiento (custodia contra «pagos por aplicar», que es un pasivo).
4. Tesorería la ve en la bandeja y propone acreditarla o anularla, con su motivo.
5. Otra persona lo aprueba. En la misma transacción se deshace el asiento provisorio y, si corresponde, se acredita.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 1a | Dos réplicas preguntan a la vez | Cada orden la toma una sola |
| 1b | El banco no contesta | Se vuelve a preguntar a los 15 minutos |
| 3a | El banco repite la misma confirmación | Una sola fila y un solo asiento |
| 3b | Esa moneda no tiene cuenta para asentar | Queda registrada sin asiento, con motivo `SIN_CUENTA_CONTABLE` |
| 4a | El extracto del banco muestra que esa plata no entró | Se propone `ANULAR` |
| 5a | Quien aprueba es quien propuso | `MISMA_PERSONA`; no se mueve nada |
| 5b | Sigue superando el tope, o la billetera sigue cerrada | `NO_SE_PUEDE_ACREDITAR`; sigue pendiente. Aprobar entre dos no salta un tope |
| 5c | La plata entró y no se puede acreditar | Sigue pendiente. A dónde vuelve es una decisión que todavía no se tomó |

## Postcondiciones

- Ningún cobro confirmado de una orden queda sin rastro: o está en el saldo o es una fila de `recarga_sin_acreditar`.
- El mismo cobro nunca se suma dos veces.

## Contrato · `openapi/nucleo-financiero.yaml`

`GET /billetera/recargas-sin-acreditar`, `POST /billetera/recargas-sin-acreditar/{id}/resoluciones`, `POST /billetera/recargas-sin-acreditar/resoluciones/{id}/aprobacion` y `…/rechazo`.

```ts
export const ErroresCU174 = {
  RECARGA_INEXISTENTE: 'AP-CU174-01',
  YA_RESUELTA: 'AP-CU174-02',
  MISMA_PERSONA: 'AP-CU174-03',
  NO_SE_PUEDE_ACREDITAR: 'AP-CU174-04',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `RECARGA_INEXISTENTE` | No hay una recarga sin acreditar, o una propuesta, con ese identificador |
| `YA_RESUELTA` | Ya se resolvió, ya tiene una propuesta sin revisar, o la propuesta ya se revisó |
| `MISMA_PERSONA` | Quien revisa es quien propuso |
| `NO_SE_PUEDE_ACREDITAR` | Supera un tope, la billetera no opera o no hay cuenta para asentar |

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `MotivoSinAcreditar` | El catálogo cerrado de motivos |
| Molécula | `RecargaSinAcreditarRepositorio` · `ResolucionDeRecargaRepositorio` | La precondición va en la escritura |
| Organismo | `RecibirPagoDeRecarga` · `CU10ConsultarRecargasVencidas` · `CU174ResolverRecargaSinAcreditar` | Acreditar o registrar, preguntar por las vencidas y resolver entre dos |
| Página | `apps/backoffice` — Operación › Pagos sin aplicar | La misma bandeja de las cuotas |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `nucleo_financiero.recarga_acreditada` | Lo mismo que cualquier recarga | — |
| — (trabajo `ConsultaDeRecargasVencidas`) | Pregunta por las vencidas | — |
| — (bandeja, propuesta y revisión) | — | `TESORERIA_OPERAR`; la bandeja también con `AUDITORIA_LEER` |

## Interfaz

- **App:** Sin pantalla; la recarga aparece acreditada en los movimientos.
- **Backoffice:** Operación › Pagos sin aplicar › Recargas.

## Restricciones aplicables

`R-BIL-42` · `R-LIM-01`

## Evidencia que deja

`recarga_sin_acreditar` · `resolucion_recarga_sin_acreditar` · [[transaccion_billetera]] · [[asiento_contable]] · [[bitacora_evento]]

## Criterios de aceptación

```gherkin
Dada una recarga vencida que la persona sí pagó
Cuando el sistema le vuelve a preguntar al banco
Entonces el saldo le llega una sola vez, con la fecha y los topes del día en que pagó

Dada una recarga vencida que nadie pagó
Cuando pasan las 72 horas
Entonces el sistema deja de preguntar

Dada una recarga pagada que supera un tope, por otro importe, o de una orden cerrada
Cuando el banco la confirma, una o más veces
Entonces queda una sola fila con su motivo y su asiento, y el saldo no cambia

Dada una recarga que superaba un tope y ya no lo supera
Cuando una persona propone acreditarla y otra lo aprueba
Entonces entra al saldo y se deshace el asiento provisorio

Dada una recarga sin acreditar que el banco nunca cobró
Cuando dos personas lo confirman
Entonces se deshace su asiento y el saldo no cambia

Dada una orden pendiente que el banco cobro por otro importe
Cuando su titular la consulta
Entonces ve el cobro en revisión, sin QR, y la orden no cambió

Dada una recarga en revisión
Cuando otra persona pide esa orden
Entonces recibe que no existe

Dado un cobro que entra mientras se consulta
Entonces cada respuesta es coherente: o sin cobro o en revisión sin QR
```

## Ver también

[[CU-10 Recargar saldo]] · [[CU-173 Resolver un pago por QR sin aplicar]] · [[CU-24 Registrar el asiento contable de una operación]] · [[CU-40 Evaluar límites antes de una operación]]
