---
tags:
  - caso-uso
  - modulo/14-publicidad-campanas
codigo: CU-175
criticidad: alta
actores: [Operaciones, Socio comercial]
normas: [Regla 96.3 (precondición en la escritura), Regla 97.6 (sin tarifas inventadas)]
---

# CU-175 — Definir paquetes y habilitárselos a un socio

> **Objetivo.** Que un negocio aprobado venda y use solo lo que se le habilitó —categorías, cantidad de
> productos, sucursales y usuarios, chat, publicidad e importación— y que lo haga cumplir el servidor.

## Actores y disparador

- **Actor principal:** un operador con `PUBLICIDAD_ANUNCIANTES`.
- **Actor secundario:** el negocio, que ve su paquete y cuánto lleva usado.
- **Disparador:** el paso «Paquete» del alta, o un cambio acordado con el negocio.

## Precondiciones

1. El socio está aprobado (`ACTIVO` o `SUSPENDIDO`) para habilitarle un paquete (R-PUB-31).

## Flujo principal

1. El operador lista los paquetes (`listarPaquetesDeSocio`), crea uno (`crearPaqueteDeSocio`) o lo edita
   con la versión que leyó (`editarPaqueteDeSocio`). Un tope vacío es «sin tope».
2. Se lo habilita al negocio (`habilitarPaqueteAlSocio`): el anterior queda cerrado con su fecha y el
   nuevo, vigente, en la misma transacción.
3. El negocio y el operador ven el paquete y lo usado (`verPaqueteDelSocio`).
4. En cada alta de producto o de usuario, la base cuenta contra el tope con la asignación bloqueada: dos
   altas a la vez en el último lugar dejan entrar a una (R-PUB-32).

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 1a | Código ya usado por otro paquete | 409 `AP-CU175-03` |
| 1b | Otra persona editó el paquete mientras tanto | 409 `AP-CU175-02` |
| 1c | Una categoría no existe | 422 `AP-CU175-06` |
| 2a | El paquete no existe o está retirado | 409 `AP-CU175-01` |
| 2b | El negocio no está aprobado | 409 `AP-CU175-04` |
| 4a | Ya usó todos los lugares | 409 `AP-CU175-05` con el máximo (usuarios: `AP-CU145-13`) |
| 4b | El paquete no incluye esa capacidad o categoría | 409 `AP-CU175-06` |

## Postcondiciones

- Un solo paquete vigente por negocio y la historia de los anteriores. Bajar un tope no borra nada de lo
  que ya existe: impide sumar.

## Contrato · `openapi/publicidad.yaml`

Publicidad 3.0.0: `listarPaquetesDeSocio`, `crearPaqueteDeSocio`, `editarPaqueteDeSocio`,
`habilitarPaqueteAlSocio` (`PUBLICIDAD_ANUNCIANTES`) y `verPaqueteDelSocio` (también `PORTAL_SOCIO`, cualquier
usuario del negocio).

```ts
export const EntradaCU175 = z.object({
  codigo: z.string().regex(/^[A-Z][A-Z0-9_]{1,39}$/),
  nombre: z.string().min(2).max(60),
  descripcion: z.string().min(2).max(300),
  maxProductos: z.number().int().min(1).nullable(),
  maxSucursales: z.number().int().min(1).nullable(),
  maxUsuarios: z.number().int().min(1).nullable(),
  incluyeChat: z.boolean(),
  incluyePublicidad: z.boolean(),
  incluyeImportacion: z.boolean(),
  todasLasCategorias: z.boolean(),
  categorias: z.array(z.string()),
}).strict()

export const ErroresCU175 = {
  PAQUETE_NO_DISPONIBLE: 'AP-CU175-01',
  VERSION_DESACTUALIZADA: 'AP-CU175-02',
  CODIGO_REPETIDO: 'AP-CU175-03',
  SOCIO_NO_APROBADO: 'AP-CU175-04',
  TOPE_ALCANZADO: 'AP-CU175-05',
  NO_INCLUIDO: 'AP-CU175-06',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `PAQUETE_NO_DISPONIBLE` | No existe o está retirado |
| `VERSION_DESACTUALIZADA` | Otra persona editó el paquete mientras tanto |
| `CODIGO_REPETIDO` | Ya hay un paquete con ese código |
| `SOCIO_NO_APROBADO` | El negocio todavía no está aprobado |
| `TOPE_ALCANZADO` | No quedan lugares de ese tipo en el paquete |
| `NO_INCLUIDO` | El paquete no incluye esa capacidad o categoría |

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `PaqueteDeSocio` | Topes, capacidades y categorías |
| Molécula | `PaquetesDeSocioRepositorio` | Paquetes y asignaciones, con la versión en la escritura |
| Molécula | `LimitesDelPaquete` | `exigirCupo`, `exigirIncluido`, `exigirCategoria` para cualquier caso de uso |
| Organismo | `CU175PaquetesDeSocio` | Crear, editar, habilitar y mostrar lo usado |
| Página | Backoffice «Paquetes» y paso «Paquete» del alta | Definirlos y habilitarlos |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| Bitácora de cada cambio, con autor | — | `PUBLICIDAD_ANUNCIANTES` · `PORTAL_SOCIO` para ver el propio |

## Interfaz

- **Backoffice:** lista de paquetes con lo que incluye cada uno en texto; formulario con «Sin tope» como
  opción explícita; en el alta, elegir uno muestra qué habilita antes de confirmar.

## Restricciones aplicables

`R-PUB-31` (un paquete vigente, solo con el negocio aprobado; sin paquete no se publica) ·
`R-PUB-32` (los topes, en la base).

## Evidencia que deja

[[paquete_socio]] · [[paquete_socio_categoria]] · [[paquete_asignado_socio]].

## Criterios de aceptación

```gherkin
Dado un negocio con su expediente sin aprobar
Cuando el operador intenta habilitarle un paquete
Entonces recibe 409 AP-CU175-04

Dado un negocio con un solo lugar libre para productos
Cuando dos personas cargan uno cada una al mismo tiempo
Entonces entra uno y el otro es rechazado por R-PUB-32

Dado un negocio que ya operaba antes de que existieran los paquetes
Cuando se aplica la migración, una o más veces
Entonces queda con GENERAL, sin topes, y sigue pudiendo lo mismo
```

## Decisión pendiente

Qué incluye y cuánto cuesta cada paquete es una decisión comercial sin tomar. Solo existe `GENERAL`, sin
topes. No hay ningún precio en el modelo.

## Ver también

[[CU-143 Dar de alta un socio comercial con su expediente KYB]] ·
[[CU-145 Invitar y administrar a los usuarios del socio]] ·
[[CU-147 Gestionar los productos del socio]]
