---
tags:
  - caso-uso
  - modulo/03-aportes-pagos-qr-y-conciliacion
codigo: CU-173
criticidad: critica
actores: [Tesorería, Sistema]
normas: [Ley 393 (libros y conservación), Ley 453 (derechos del consumidor)]
---

# CU-173 — Resolver un pago por QR sin aplicar

> **Objetivo.** Que toda plata que la pasarela confirma quede registrada y tenga quien la resuelva, aunque no se pueda acreditar a una cuota.

## Actores y disparador

- **Actor principal:** dos personas de Tesorería. El sistema registra y, cuando puede, aplica solo.
- **Disparador:** un aviso de la pasarela con firma válida que no se puede acreditar a la cuota de su [[orden_cobro]].

## Precondiciones

1. La firma y la ventana del aviso son válidas. Sin eso no se escribe nada.
2. El aviso confirma un pago. Uno de rechazo o de vencimiento se guarda como `DESCARTADO` y no mueve dinero.

## Flujo principal

1. El aviso llega y la orden venció, pero la cuota se sigue debiendo: se acredita como cualquier pago. La persona pagó y la plata entró.
2. Si no se puede acreditar, en la misma transacción queda una fila en `pago_sin_aplicar` con su motivo, su asiento (custodia contra «pagos por aplicar», que es un pasivo) y el aviso a la persona si
   se sabe quién es.
3. Tesorería lo ve en la bandeja y propone cómo resolverlo, con su motivo: acreditarlo a la cuota, o anularlo.
4. Otra persona lo aprueba. En la misma transacción se ejecuta y el asiento provisorio se deshace con un contra-asiento.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 1a | La misma cuota se estaba pagando con saldo | Espera. Si ese débito no sale, se aplica solo; si sale, queda para Tesorería |
| 2a | El aviso llega repetido | Un solo efecto |
| 2b | El importe no se puede leer | Queda registrado sin asiento: no hay importe que asentar |
| 3a | El extracto del banco muestra que esa plata no entró (aviso repetido con otro identificador) | Se propone `ANULAR` |
| 4a | Quien aprueba es quien propuso | `MISMA_PERSONA`; no se mueve nada |
| 4b | La cuota ya no lo admite | `NO_SE_PUEDE_ACREDITAR`; el pago sigue pendiente |
| 4c | La plata entró y no es de la cuota | Sigue pendiente. A dónde vuelve es una decisión que todavía no se tomó |

## Postcondiciones

- Ningún aviso con firma válida e importe queda sin una fila: o es un [[pago]] o es un `pago_sin_aplicar`.
- El saldo de «pagos por aplicar» en el libro es la suma de los que siguen pendientes.

## Contrato · `openapi/aportes.yaml`

`GET /pagos/sin-aplicar`, `POST /pagos/sin-aplicar/{id}/resoluciones`, `POST /pagos/sin-aplicar/resoluciones/{id}/aprobacion` y `…/rechazo`.

```ts
export const ErroresCU173 = {
  PAGO_INEXISTENTE: 'AP-CU173-01',
  YA_RESUELTO: 'AP-CU173-02',
  MISMA_PERSONA: 'AP-CU173-03',
  NO_SE_PUEDE_ACREDITAR: 'AP-CU173-04',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `PAGO_INEXISTENTE` | No hay un pago sin aplicar, o una propuesta, con ese identificador |
| `YA_RESUELTO` | El pago ya se resolvió, ya tiene una propuesta sin revisar, o la propuesta ya se revisó |
| `MISMA_PERSONA` | Quien revisa es quien propuso |
| `NO_SE_PUEDE_ACREDITAR` | La cuota no lo admite, o no se sabe de quién es |

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `MotivoSinAplicar` | El catálogo cerrado de motivos |
| Molécula | `PagoSinAplicarRepositorio` · `ResolucionDePagoRepositorio` | La precondición va en la escritura |
| Organismo | `PagosSinAplicar` · `AplicarPagosEnEspera` · `CU173ResolverPagoSinAplicar` | Registrar, aplicar solo y resolver entre dos |
| Página | `apps/backoffice` — Operación › Pagos sin aplicar | Bandeja, propuesta y revisión |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `aportes.pago_por_aplicar_registrado` · `aportes.pago_por_aplicar_reversada` | El asiento y su contra-asiento en `nucleo-financiero` | — |
| `aportes.pago_sin_aplicar` · `aportes.pago_sin_aplicar_resuelto` | Los avisos a la persona | — |
| — (bandeja, propuesta y revisión) | — | `TESORERIA_OPERAR`; la bandeja también con `AUDITORIA_LEER` |

## Interfaz

- **App:** Sin pantalla; la persona recibe el aviso.
- **Backoffice:** Operación › Pagos sin aplicar.

## Restricciones aplicables

`R-BIL-41`

## Evidencia que deja

`pago_sin_aplicar` · `resolucion_pago_sin_aplicar` · [[pago]] · [[asiento_contable]] · [[bitacora_evento]]

## Criterios de aceptación

```gherkin
Dado un QR vencido cuya cuota se sigue debiendo
Cuando la pasarela confirma el pago
Entonces la cuota queda pagada una sola vez y nada queda sin aplicar

Dado un pago confirmado de una cuota que ya estaba pagada
Cuando llega el aviso, una o más veces
Entonces queda una sola fila con su asiento y nadie cobra dos veces

Dado un aviso con otro importe, sin importe legible, o de una orden que no existe
Cuando llega con firma válida
Entonces queda registrado con su motivo y la cuota no cambia

Dado un QR pagado mientras la misma cuota se estaba pagando con saldo
Cuando ese débito no sale
Entonces el QR se aplica solo; si sale, queda para Tesorería

Dado un pago por menos que la cuota
Cuando una persona propone acreditarlo y otra lo aprueba
Entonces entra a la cuota tal cual y se deshace el asiento provisorio

Dado un aviso repetido de una orden ya pagada
Cuando dos personas confirman que esa plata no entró
Entonces se deshace su asiento y no se le avisa a nadie que se resolvió
```

## Ver también

[[CU-21 Cobrar el aporte del período]] · [[CU-24 Registrar el asiento contable de una operación]] · [[CU-19 Reembolsar un pago y atender una disputa]] · [[CU-174 Resolver una recarga sin acreditar]]
