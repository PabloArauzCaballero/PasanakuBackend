---
tags:
  - caso-uso
  - modulo/14-publicidad-campanas
codigo: CU-176
criticidad: alta
actores: [Socio comercial, Participante, Agente de soporte, Operaciones, Sistema]
normas: [Regla 91 (dinero y debido proceso)]
---

# CU-176 — Reclamar una compra entregada sin confirmar

> **Estado: diseño, sin implementar.** Condición 254, PRODUCCIÓN. Hasta que exista rige lo de hoy: sin entrega
> confirmada, el saldo vuelve a quien compró al vencer la retención.

> **Objetivo.** Que el negocio que entregó y no recibió el código pueda reclamar antes de que el saldo vuelva a la
> persona, y que decida alguien con las dos versiones a la vista. El dinero no se mueve mientras se decide.

## Actores y disparador

- **Actor principal:** un usuario del socio con `VENTAS_ENTREGAR`, en la sucursal de la compra.
- **Actores secundarios:** quien compró; quien resuelve en soporte; quien da la segunda firma en Operaciones.
- **Disparador:** «Entregué y no me confirmaron» en una venta retenida del portal.

## Precondiciones

1. La [[compra_a_aliado]] está `RETENIDA`, su retención no venció y nadie pidió cancelarla.
2. No hay otro reclamo de esa compra, abierto ni resuelto: hay uno solo por compra.
3. El negocio adjunta al menos una prueba.

## Flujo principal

1. El negocio elige un motivo de la lista, escribe qué pasó y sube de una a tres fotos, con `Idempotency-Key`.
2. Se guarda el reclamo `ABRIENDO` con la compra bloqueada. Desde ahí la persona ya no puede cancelar.
3. Se le pide a núcleo que **frene** la retención: no vence sola, no se libera y no se paga. Con su confirmación el
   reclamo pasa a `EN_DESCARGO`.
4. La persona recibe el aviso y tiene **5 días hábiles** para aceptar o contar su versión, con hasta tres fotos.
5. Con su respuesta, o al terminar el plazo, el reclamo pasa a `EN_REVISION` y entra a la cola de soporte.
6. Soporte propone, con motivo escrito: pagar al negocio o devolver a la persona. Operaciones confirma con otra firma.
7. Las dos partes reciben la decisión y pueden apelar una vez. Sin apelación dentro del plazo queda `FIRME`.
8. Recién `FIRME` se mueve el dinero: se paga al negocio como en [[CU-139 Comprar a un aliado con saldo retenido]] o se
   libera el saldo de la persona. Siempre por el total.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 1a | La compra no está retenida, venció o se está cancelando | 409 `AP-CU176-01` |
| 1b | Ya hubo un reclamo de esa compra | 409 `AP-CU176-02`; la misma clave devuelve el mismo reclamo |
| 1c | Sin prueba, más de tres, o un archivo que no es una foto | 422 `AP-CU176-03` |
| 1d | Sin el permiso | 403 `AP-CU176-04`; de otro negocio o de una sucursal ajena, 404 |
| 3a | Núcleo contesta que la retención ya se cerró | El reclamo queda `NO_PROCEDE`; el saldo ya volvió. Se le dice al negocio |
| 3b | Núcleo no contesta | Sigue `ABRIENDO` y se reintenta; no se dice que el dinero está frenado hasta saberlo |
| 4a | La persona acepta | Queda `FIRME` a favor del negocio sin pasar por soporte |
| 4b | La persona no contesta | Pasa a revisión. El silencio no decide: decide una persona |
| 4c | La persona muestra el código y el negocio lo confirma | La entrega se paga por el camino normal y el reclamo se cierra |
| 4d | El negocio retira el reclamo | Se quita el freno; si la retención ya había pasado su fecha, vence |
| 4e | El descargo llega fuera de plazo o cuando ya se decidió | 409 `AP-CU176-05` |
| 6a | Quien resuelve o confirma está vinculado al negocio, o es quien compró | 403 `AP-CU176-06` |
| 6b | Quien confirma es la misma persona que propuso | 403 `AP-CU176-07` |
| 6c | Nadie decide en el plazo interno | Suena la alarma. No se resuelve solo |
| 8a | Núcleo no contesta al pagar o liberar | La decisión sigue `FIRME` y el trabajo programado la termina, una sola vez |

## Postcondiciones

- La compra queda `PAGADA` o `LIBERADA`, nunca las dos, y el reclamo cerrado con su decisión.
- Quién reclamó, qué dijo cada parte, quién propuso, quién confirmó y cuándo, sin poder editarse.

## Contrato · `openapi/publicidad.yaml`

Propuesta en `docs/trabajo/2026-12-25-e3-reclamo-de-compra/contrato-propuesto.yaml`. El número de versión lo da quien
arma la unión.

```ts
export const EntradaCU176 = z.object({
  motivo: z.enum(['ENTREGADO_SIN_CODIGO', 'CODIGO_NO_FUNCIONO', 'RETIRO_OTRA_PERSONA', 'OTRO']),
  relato: z.string().min(10).max(1000),
  pruebas: z.array(z.string().uuid()).min(1).max(3),
}).strict()

export const ErroresCU176 = {
  COMPRA_NO_RECLAMABLE: 'AP-CU176-01',
  YA_RECLAMADA: 'AP-CU176-02',
  PRUEBA_INVALIDA: 'AP-CU176-03',
  ROL_INSUFICIENTE: 'AP-CU176-04',
  FUERA_DE_PLAZO: 'AP-CU176-05',
  PARTE_INTERESADA: 'AP-CU176-06',
  MISMA_PERSONA: 'AP-CU176-07',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `COMPRA_NO_RECLAMABLE` | La compra no está retenida, venció o se está cancelando |
| `YA_RECLAMADA` | Ya hubo un reclamo de esa compra |
| `PRUEBA_INVALIDA` | Sin foto, más de tres, o un archivo que no es una foto |
| `ROL_INSUFICIENTE` | El usuario no tiene `VENTAS_ENTREGAR` |
| `FUERA_DE_PLAZO` | El descargo o la apelación llegan tarde, o ya se decidió |
| `PARTE_INTERESADA` | Quien resuelve está vinculado al negocio o es quien compró |
| `MISMA_PERSONA` | Quien confirma es quien propuso |

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | Estado del reclamo | Qué paso sigue a cuál y quién puede darlo |
| Molécula | Repositorio del reclamo | Cada paso con su precondición en la escritura |
| Organismo | Abrir, responder, decidir | Un caso por acción; el freno en núcleo va después de guardar |
| Página | Ventas del portal, «Mis compras» y cola de soporte | Las tres vistas del mismo reclamo |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `publicidad.compra_actualizada`, sin relatos ni fotos | Trabajo que reintenta el freno, cierra plazos y termina lo `FIRME` | `VENTAS_ENTREGAR` (reclama) · `PARTICIPANTE` dueño de la compra (responde) · un permiso para proponer y otro para confirmar |

## Interfaz

- **Portal:** en la venta retenida, qué va a pasar y hasta cuándo; lo escrito y las fotos se conservan ante un error.
- **App:** qué dice el negocio, sus fotos, cuánto tiempo queda y dos salidas claras: «Sí, lo recibí» y «No es así».
- **Soporte:** las dos versiones lado a lado, el importe y el plazo; sin documento ni cuenta de nadie.

## Qué necesita de cada servicio

| Servicio | Qué hace |
| --- | --- |
| `publicidad` | Dueña del reclamo: estados, plazos, pruebas, decisión y avisos |
| `nucleo-financiero` | Frenar y soltar una retención, con la precondición en la escritura y respuesta repetible |
| `conversaciones` | Muestra el caso en la cola de soporte; no guarda la decisión |
| `app` | Aviso, descargo y estado en «Mis compras» |

## Restricciones aplicables

`R-PUB-08` (idempotencia) y `R-PUB-21` (sin código usado no hay entrega confirmada). Por agregar: uno por compra · el dinero solo se mueve con el reclamo `FIRME` · propone y confirma gente distinta, y ninguna es parte ·
las versiones y la decisión no se editan · `R-PUB-21` pasa a admitir, además del código usado, un reclamo `FIRME` a favor
del negocio.

## Evidencia que deja

[[compra_a_aliado]] · [[compra_a_aliado_operacion]] · el reclamo, sus versiones, sus pruebas y sus firmas (tablas por crear).

## Criterios de aceptación

```gherkin
Dada una compra retenida que vence mañana
Cuando el negocio reclama con una foto
Entonces el saldo sigue apartado después de la fecha y la persona recibe el aviso

Dada una compra que la persona cancela y el negocio reclama al mismo tiempo
Cuando terminan las dos operaciones
Entonces gana una sola, y el saldo vuelve o queda frenado, nunca las dos cosas

Dado un reclamo sin respuesta de la persona
Cuando se cumplen los cinco días hábiles
Entonces pasa a revisión y el dinero no se mueve

Dado un reclamo propuesto a favor del negocio
Cuando lo confirma quien lo propuso o alguien vinculado al negocio
Entonces se rechaza y el dinero no se mueve

Dado un reclamo firme a favor del negocio
Cuando el pago se intenta dos veces
Entonces el negocio cobra una sola vez y el libro cuadra

Dado un reclamo firme a favor de la persona
Cuando se libera el saldo
Entonces recupera el total y el negocio no puede volver a reclamar esa compra
```

## Ver también

[[CU-139 Comprar a un aliado con saldo retenido]] · [[CU-167 Entregar una compra con un código de un solo uso]]
