---
tags:
  - caso-uso
  - modulo/14-publicidad-campanas
codigo: CU-168
criticidad: media
actores: [Socio comercial, Participante]
normas: [Política comercial interna, RFC 7946 (coordenadas), Regla 90.1.3 (objeto)]
---

# CU-168 — Administrar las sucursales del socio

> **Objetivo.** Que un negocio verificado cargue dónde atiende, con ubicación y horario, y que quien
> compra elija ahí mismo dónde retirar. La tienda usa la misma ubicación para ordenar por cercanía.

## Actores y disparador

- **Actor principal:** un usuario `ADMIN` del socio (crea y edita).
- **Actores secundarios:** `VENTAS` y `ATENCION` (miran) y el participante (elige al comprar).
- **Disparador:** «Sucursales» en el portal; «Dónde retirar» en la tienda.

## Precondiciones

1. El usuario tiene un [[representante_socio_comercial]] `ACTIVO` en ese [[socio_comercial]].

## Flujo principal

1. El `ADMIN` crea una [[sucursal_socio]] (`crearSucursal`, con `Idempotency-Key`): nombre, dirección,
   ciudad, coordenadas WGS 84 y horario por tramos. Nace `ACTIVA`.
2. La edita (`editarSucursal`) o la pasa a `INACTIVA`.
3. Quien compra ve las `ACTIVAS` de un negocio `ACTIVO` (`listarSucursalesDeSocio`) y elige una al comprar
   ([[CU-139 Comprar a un aliado con saldo retenido]]).

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 1a | Un tramo cierra antes de abrir, o dos tramos del mismo día se pisan | 422 `AP-CU168-02`, con el tramo |
| 1b | Ya tiene una sucursal con ese nombre | 409 `AP-CU168-03` |
| 1c | Ya tiene 100 sucursales | 422 `AP-CU168-04` |
| 1d | La misma clave repetida | La misma sucursal, sin otra fila |
| 2a | Quien no tiene el permiso `SUCURSALES_GESTIONAR` (`VENTAS` o `ATENCION`) intenta crear o editar | 403 `AP-CU168-01` |
| 2b | Quien trabaja solo en algunas sucursales (CU-145) mira, edita otra o abre una nueva | Ve solo las suyas · 404 · 403 `AP-CU168-01` |
| 2c | El paquete del negocio ya no admite otra sucursal (CU-165) | 409 `AP-CU165-05` y `R-PUB-32` en la base |
| 2b | La sucursal es de otro negocio | 404 |
| 2c | Se desactiva una con compras pendientes | Deja de ofrecerse; esas compras la conservan |
| 3a | El negocio no está `ACTIVO` | 404 igual que si no existiera |

## Postcondiciones

- Una sucursal no se borra: sus compras la siguen nombrando.

## Contrato · `openapi/publicidad.yaml`

Publicidad 3.0.0: `listarSucursalesDeSocio` (`PARTICIPANTE`), `listarSucursalesDelPortal`,
`crearSucursal` y `editarSucursal` (`PORTAL_SOCIO`).

```ts
const Tramo = z.object({
  dia: z.number().int().min(1).max(7), // ISO 8601: 1 = lunes
  abre: z.string().regex(/^([01]\d|2[0-3]):[0-5]\d$/),
  cierra: z.string().regex(/^(([01]\d|2[0-3]):[0-5]\d|24:00)$/),
}).strict()

export const EntradaCU168 = z.object({
  nombre: z.string().min(2).max(80),
  direccion: z.string().min(5).max(250),
  ciudad: z.string().min(2).max(60),
  referencia: z.string().max(200).nullable().optional(),
  latitud: z.string(),
  longitud: z.string(),
  horario: z.array(Tramo).max(21),
}).strict()

export const ErroresCU168 = {
  ROL_INSUFICIENTE: 'AP-CU168-01',
  HORARIO_INVALIDO: 'AP-CU168-02',
  NOMBRE_REPETIDO: 'AP-CU168-03',
  LIMITE_DE_SUCURSALES: 'AP-CU168-04',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `ROL_INSUFICIENTE` | Quien pide no es `ADMIN` del negocio |
| `HORARIO_INVALIDO` | Un tramo no cierra después de abrir, o dos del mismo día se pisan |
| `NOMBRE_REPETIDO` | El negocio ya tiene una sucursal con ese nombre |
| `LIMITE_DE_SUCURSALES` | El negocio llegó a 100 sucursales |

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `HorarioDeAtencion` | Valida, ordena y serializa los tramos |
| Molécula | `SucursalesRepositorio` | Lectura y escritura; nombre único en la base |
| Organismo | `CU168Sucursales` | Rol, límite y alta idempotente |
| Página | Sucursales del portal | Lista, alta y edición |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| — | — | `PORTAL_SOCIO` + `ADMIN` (escribe) · cualquier rol del socio o `PARTICIPANTE` (lee) |

## Interfaz

- **Portal:** lista con estado y horario; formulario con el error en su campo o en su tramo.
- **App:** lista para elegir dónde retirar, con horario y distancia.

## Restricciones aplicables

`R-PUB-17` (ubicación en rango, nombre único, y la compra solo en una sucursal activa de ese negocio).

## Evidencia que deja

[[sucursal_socio]] · [[compra_a_aliado]].

## Criterios de aceptación

```gherkin
Dado un ADMIN del negocio
Cuando crea una sucursal dos veces con la misma clave
Entonces queda una sola sucursal ACTIVA y se ve en la tienda

Dado un horario con dos tramos del lunes que se pisan
Cuando el ADMIN guarda la sucursal
Entonces recibe 422 AP-CU168-02 y no se guarda nada

Dada una sucursal que pasa a INACTIVA
Cuando alguien intenta comprar para retirar ahí
Entonces la compra se rechaza y las compras anteriores la conservan

Dado un usuario limitado a una sucursal
Cuando mira, edita otra o intenta abrir una nueva
Entonces ve solo la suya y recibe 404 y 403

Dado un usuario VENTAS o un ADMIN de otro negocio
Cuando intenta editar la sucursal
Entonces recibe 403 o 404 y nada cambia

Dado un negocio con una sucursal inactiva
Cuando una persona mira dónde retirar
Entonces ve solo las activas, y ninguna si el negocio no está ACTIVO
```

## Ver también

[[CU-139 Comprar a un aliado con saldo retenido]] · [[CU-140 Explorar la tienda por categorías, búsqueda y filtros]] ·
[[CU-167 Entregar una compra con un código de un solo uso]]
