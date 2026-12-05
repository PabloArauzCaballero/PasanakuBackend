---
tags:
  - caso-uso
  - modulo/14-publicidad-campanas
codigo: CU-138
criticidad: media
actores: [Participante]
normas: [Política comercial interna]
---

# CU-138 — Consultar el catálogo de aliados

> **Objetivo.** Que un participante vea, desde la pestaña «Tienda» de la app, lo que
> los comercios aliados de AportaYa ofrecen y a cuánto, sin que nada de eso mueva su
> saldo: este caso de uso es **solo lectura**. La compra con retención es otro caso de
> uso (decisión de Pablo, 2026-12-04: el catálogo entra en TestFlight 4 y la compra en
> el build siguiente).

## Actores y disparador

- **Actor principal:** el participante con sesión.
- **Disparador:** abre la pestaña «Tienda» o el detalle de una oferta.

## Precondiciones

1. El participante tiene sesión (rol `PARTICIPANTE`).
2. Para que algo se vea: existe una [[publicacion_comercial]] `PUBLICADA` y vigente,
   de un [[socio_comercial]] `ACTIVO`, cuya [[pieza_creativa]] está `APROBADA`
   (R-PUB-04) y fue subida por un [[anunciante]] `ACTIVO` de ese mismo socio.

## Flujo principal

1. El participante pide el catálogo; el sistema devuelve una página de publicaciones a
   la venta, de la más nueva a la más vieja (`vigente_desde`, `id`), con el precio
   como cadena decimal y su moneda, el nombre del socio, la entrega estimada y la
   vigencia.
2. Si la página vino llena, devuelve el cursor (`proximoFecha`, `proximoId`) para
   pedir la siguiente.
3. Al tocar una oferta, el sistema devuelve su detalle con las mismas condiciones.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 1a | No hay nada a la venta | Página vacía (200); la app orienta |
| 1b | Cursor a medias (fecha sin id o al revés) o límite fuera de 1..50 | 400 `AP-VAL-02`, sin consultar |
| 3a | La oferta no existe, venció, se retiró, o su socio o su pieza dejaron de estar habilitados | 404, igual en todos los casos: no se cuenta por qué |
| — | Sin sesión / con otro rol | 401 / 403 |

## Postcondiciones

- Nada cambia: no se escribe ninguna fila, no se reserva stock, no se mueve saldo.

## Contrato · `openapi/publicidad.yaml`

```ts
export const SalidaCU138 = z.object({
  items: z.array(z.object({
    publicacionId: z.string().uuid(),
    aliado: z.object({ socioId: z.string().uuid(), nombre: z.string() }),
    titulo: z.string(),
    descripcion: z.string().nullable(),
    imagenUrl: z.string().nullable(),
    precio: z.object({ monto: z.string().regex(/^\d+\.\d{2}$/), moneda: z.literal('BOB') }),
    entregaEstimadaDias: z.number().int().min(1),
    publicadaDesde: z.string().datetime(),
    vigenteHasta: z.string().datetime().nullable(),
  }).strict()),
  proximoFecha: z.string().datetime().nullable(),
  proximoId: z.string().uuid().nullable(),
}).strict()
```

Operaciones: `listarCatalogoDeAliados` (`GET /publicidad/catalogo`) y
`verPublicacionDeAliado` (`GET /publicidad/catalogo/{publicacionId}`).

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Molécula | `CatalogoDeAliadosRepositorio` | La consulta de lo que está a la venta, sin leer documento ni contacto del socio |
| Organismo | `CU138ConsultarCatalogoDeAliados` | Página con cursor y detalle, con el reloj del sistema |
| Página | Pestaña «Tienda» y detalle de la oferta en `apps/movil` | Cargando, con ofertas, vacío, error, sin permiso; compra apagada con su motivo |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| — | — | Rol `PARTICIPANTE` |

## Interfaz

- **App:** pestaña «Tienda» de la barra (lista con precio en Bs y entrega estimada,
  «Ver más ofertas») y detalle de la oferta, con «Comprar con mi saldo» apagado y su motivo.
- **Backoffice:** ninguna pantalla nueva; las publicaciones se cargan hoy por semilla.

## Restricciones aplicables

`R-PUB-07` (vigencia coherente, moneda BOB y orden estable del listado) · `R-PUB-04`.

## Evidencia que deja

Ninguna: es una lectura. Se lee [[publicacion_comercial]] · [[socio_comercial]] ·
[[pieza_creativa]] · [[anunciante]].

## Criterios de aceptación

```gherkin
Dada una publicacion_comercial PUBLICADA y vigente de un socio ACTIVO con su pieza APROBADA
Cuando un participante abre el catálogo
Entonces la ve con su precio, su moneda y el nombre del socio

Dada una publicación que todavía no empezó o que ya venció
Cuando un participante abre el catálogo
Entonces no la ve

Dadas varias publicaciones a la venta
Cuando el participante pagina de a una
Entonces las recorre de la más nueva a la más vieja sin repetir ni saltear

Dada una publicación en borrador, pausada o retirada, de un socio no ACTIVO o con la pieza de otro socio
Cuando un participante abre el catálogo o su detalle
Entonces no la ve

Dada una publicación con precio cero, moneda distinta de BOB o vigencia al revés
Cuando se intenta guardar
Entonces la base la rechaza
```

## Ver también

[[CU-110 Dar de alta un anunciante y su cuenta publicitaria]] · [[CU-112 Moderar una pieza creativa]] · [[CU-139 Comprar a un aliado con saldo retenido]] · [[CU-140 Explorar la tienda por categorías, búsqueda y filtros]]
