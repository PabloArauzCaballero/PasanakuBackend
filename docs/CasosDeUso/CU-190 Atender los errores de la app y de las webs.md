---
tags:
  - caso-uso
  - modulo/09-auditoria-reportes-y-cumplimiento
codigo: CU-190
criticidad: media
actores: [Sistemas]
normas: [Regla 96.3 — transiciones atómicas; regla 96.6 — listados paginados]
---

# CU-190 — Atender los errores de la app y de las webs

> **Objetivo.** Que quien arregla vea qué le falla a la gente, cuántas veces, a cuántas sesiones y desde qué versión, y
> que quede dicho quién lo tomó y quién lo dio por resuelto.

## Actores y disparador

- **Actor principal:** persona de Sistemas con `TABLERO_SISTEMAS_VER`; para cambiar el estado, `INCIDENTE_GESTIONAR`.
- **Actores secundarios:** auditoría interna, que solo lee.
- **Disparadores:** una revisión de rutina, una alarma o un reclamo.

## Precondiciones

1. La persona tiene sesión y el permiso.
2. Para cambiar el estado, el error está en el que la persona vio.

## Flujo principal

1. Se listan los [[grupo_error_cliente]], del más reciente al más viejo, por estado y superficie.
2. Se abre uno: pasos del código, versiones y los últimos pedidos del servidor que fallaron.
3. Se lo pasa a `EN_CURSO` o a `RESUELTO` con una nota. El cambio lleva el estado visto como precondición y deja su
   fila `CAMBIO_ESTADO` en [[bitacora_evento]].

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 3a | Se pide un cambio que no existe, como marcar `REAPARECIO` a mano | 422 `CAMBIO_NO_ADMITIDO` |
| 3b | El error cambió mientras se lo miraba | 409 `ERROR_CAMBIO_DE_ESTADO`, sin efecto |
| 2a | El error no existe | 404 `ERROR_INEXISTENTE` |
| 1a | No hay errores con ese filtro | Lista vacía, con total cero |
| 3c | Sin `INCIDENTE_GESTIONAR` | 403: puede mirar, no cambiar |

## Postcondiciones

- El error tiene un estado vigente y su historia en la bitácora encadenada.

## Contrato · `openapi/auditoria.yaml`

`GET /plataforma/errores-de-cliente`, `GET /plataforma/errores-de-cliente/{errorId}` y
`POST /plataforma/errores-de-cliente/{errorId}/estado` (con `Idempotency-Key`).

```ts
export const EntradaCambiarEstadoDeError = z.object({
  desde: z.enum(['NUEVO', 'EN_CURSO', 'RESUELTO', 'REAPARECIO']),
  hacia: z.enum(['NUEVO', 'EN_CURSO', 'RESUELTO', 'REAPARECIO']),
  nota: z.string().min(5).max(1000),
}).strict()

export const ErroresCU190 = {
  CAMBIO_NO_ADMITIDO: 'AP-CU190-01',
  ERROR_CAMBIO_DE_ESTADO: 'AP-CU190-02',
  ERROR_INEXISTENTE: 'AP-CU190-03',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `CAMBIO_NO_ADMITIDO` | `hacia` no es un cambio que una persona pueda pedir desde `desde` |
| `ERROR_CAMBIO_DE_ESTADO` | El error ya no está en `desde` |
| `ERROR_INEXISTENTE` | No hay error con ese identificador |

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `EstadoDeError` | Qué cambios se admiten; puro |
| Molécula | `GruposDeErroresRepositorio` | Lista, ficha y `UPDATE` condicionado |
| Molécula | `BitacoraRepositorio` | La fila encadenada del cambio |
| Organismo | `CU190AtenderErroresDeClientes` | Transacción: cambio y bitácora juntos |
| Página | `RutasDeErroresDeCliente` (en `PlataformaController`) | Traduce y delega |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| — (la bitácora es el rastro) | — | `TABLERO_SISTEMAS_VER` o `AUDITORIA_LEER`; para cambiar, `INCIDENTE_GESTIONAR` |

## Interfaz

- **App:** Sin pantalla en la app.
- **Backoffice:** Sistemas › Errores: lista, ficha y cambio de estado.

## Restricciones aplicables

Ninguna propia.

## Evidencia que deja

[[grupo_error_cliente]] · [[bitacora_evento]]

## Criterios de aceptación

```gherkin
Dado un error visto en dos versiones
Cuando se abre su ficha
Entonces dice cuantas veces, a cuantas sesiones y desde que versiones

Dado errores de varias superficies
Cuando se filtra y se pagina
Entonces cada uno sale una sola vez

Dado un error nuevo
Cuando se lo toma y se lo resuelve
Entonces queda RESUELTO con su fecha
Y la bitácora tiene una fila por cada cambio

Dado un error que ya cambió
Cuando otra persona lo mueve con el estado viejo
Entonces responde 409 ERROR_CAMBIO_DE_ESTADO y la bitácora no suma

Dado un error
Cuando se pide marcarlo REAPARECIO a mano
Entonces responde 422 CAMBIO_NO_ADMITIDO

Dado un identificador que no existe
Cuando se pide su ficha o moverlo
Entonces responde 404 ERROR_INEXISTENTE
```

## Ver también

[[CU-189 Registrar un error de la app o de las webs]] · [[CU-191 Atender los mensajes que nadie pudo procesar]] · [[grupo_error_cliente]] · [[bitacora_evento]]
