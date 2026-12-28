---
tags:
  - caso-uso
  - modulo/13-contabilidad-erp
codigo: CU-211
criticidad: alta
actores: [Dirección]
normas: [Código de Comercio]
---

# CU-211 — Fijar el tope de la segunda aprobación

> **Objetivo.** Que el importe desde el que una compra necesita otra persona más se pueda cambiar sin
> programar nada, y nunca por decisión de una sola.

## Actores y disparador

- **Actor principal:** quien tiene `CONTABILIDAD_ERP_APROBAR_COMPRA_GRANDE`. Todavía no se definió qué cargo lo lleva.
- **Disparador:** el importe vigente frena compras de todos los días, o deja pasar compras importantes.

## Precondiciones

1. No hay otro cambio esperando respuesta.

## Flujo principal

1. Una persona propone el importe, desde qué día rige y por qué: queda una fila en [[tope_de_compra]].
2. **Otra persona** lo confirma: queda una fila en [[resolucion_de_tope]] (`R-CTB-56`).
3. Rige desde su fecha o desde que se confirmó, lo que sea después. Mientras tanto vale el anterior.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 1a | Se propone desde un día que ya pasó, o un importe en cero | Se rechaza |
| 1b | Ya hay un cambio esperando | Se rechaza: primero se responde ese |
| 2a | Lo confirma quien lo propuso | Se rechaza; esa persona lo puede retirar |
| 1c | Hay otro confirmado que todavía no empezó | La pantalla dice cuál se cancela, a quien propone y a quien confirma. Al confirmarse, el programado queda cancelado; no se borra: se ve quién lo canceló y por qué |
| 2c | El programado cambió, o ya empezó, desde que se propuso | Se rechaza: se descarta y se propone de nuevo |
| 2b | Se descarta | Sigue el importe anterior |
| — | No hay ningún tope confirmado | Ninguna compra pide otra firma, y la pantalla lo dice |
| — | Hay facturas que ya pedían la segunda firma | No cambian: lo que hacía falta quedó fijado con la primera aprobación |

## Postcondiciones

- Se sabe quién propuso cada importe, quién lo confirmó, cuándo y por qué. Ninguno se edita ni se borra.

## Contrato · `openapi/erp.yaml`

```ts
export const EntradaCU211 = z.object({
  monto: z.string().regex(/^\d{1,12}\.\d{2}$/),
  vigenteDesde: z.string().date(),
  motivo: z.string().min(1).max(300),
  cancelaTopeId: z.string().uuid().optional(),
}).strict()

export const SalidaCU211 = z.object({
  topeId: z.string().uuid(),
}).strict()

export const ErroresCU211 = {
  TOPE_NO_ADMITIDO: 'AP-CU211-01',
  CAMBIO_YA_PROPUESTO: 'AP-CU211-02',
  MISMA_PERSONA: 'AP-CU211-03',
  NADA_QUE_RESOLVER: 'AP-CU211-04',
  CAMBIO_LO_PROGRAMADO: 'AP-CU211-05',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `TOPE_NO_ADMITIDO` | El importe no es mayor que cero, lleva más de dos decimales, no tiene motivo o rige hacia atrás |
| `CAMBIO_YA_PROPUESTO` | Ya hay un tope esperando respuesta |
| `MISMA_PERSONA` | Lo confirma quien lo propuso |
| `NADA_QUE_RESOLVER` | No existe, o ya se respondió |
| `CAMBIO_LO_PROGRAMADO` | El tope programado no es el que se miró al proponer |

`GET /erp/topes-de-compra` devuelve el que rige hoy y los últimos veinte cambios. Se propone con `POST` en la misma ruta y se
responde en `POST …/{topeId}/resolucion`.

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Molécula | `TopesDeCompraRepositorio` | Alta de topes y sus respuestas, y el vigente |
| Organismo | `CU211FijarTopeDeCompra` | La transacción: proponer, confirmar o descartar |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| — | — | `CONTABILIDAD_ERP_APROBAR_COMPRA_GRANDE`, incompatible con comprar, aprobar y pagar |

## Interfaz

- **App:** No tiene pantalla: es gestión interna.
- **Backoffice:** pestaña «Compras grandes» de Compras: el importe vigente, los cambios y quién falta que responda.

## Restricciones aplicables

`R-CTB-56`

## Evidencia que deja

[[tope_de_compra]] · [[resolucion_de_tope]]

## Criterios de aceptación

```gherkin
Dado un tope propuesto por Ana
Cuando lo confirma Ana
Entonces el sistema devuelve MISMA_PERSONA; con otra persona rige, y no cambia lo que ya estaba en curso

Dado un tope en cero o desde ayer
Cuando se propone
Entonces el sistema devuelve TOPE_NO_ADMITIDO

Dado que no hay ningún tope
Cuando se aprueba una compra de cualquier importe
Entonces alcanza con una aprobación

Dado un tope programado para dentro de diez días
Cuando se confirma otro
Entonces el programado queda cancelado, en el historial, y no vuelve en su día
```

## Ver también

[[CU-103 Registrar y pagar una factura de proveedor]] · [[CU-210 Anular un documento de compra o de cobro]]
