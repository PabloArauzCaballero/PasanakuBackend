---
tags:
  - caso-uso
  - modulo/14-publicidad-campanas
codigo: CU-140
criticidad: media
actores: [Participante]
normas: [Política comercial interna, Regla 96.6 (listados y búsqueda), Regla 90.1.8 (respuesta mínima)]
---

# CU-140 — Explorar la tienda por categorías, búsqueda y filtros

> **Objetivo.** Que un participante recorra la Tienda como en cualquier marketplace: un
> carrusel de categorías con íconos 3D arriba, una caja de búsqueda que encuentra «café» aunque
> la oferta diga «Café», filtros (categoría, socio, precio, plazo de entrega, calificación) y la
> página de cada socio con sus productos y sus estadísticas públicas. Es **solo lectura**: amplía
> [[CU-138 Consultar el catálogo de aliados]] sin mover saldo. Decisiones de Pablo del
> 2026-12-05 (D6, D7, D13); la lista de categorías es **propuesta** y espera su OK (A1).

## Actores y disparador

- **Actor principal:** el participante con sesión (rol `PARTICIPANTE`).
- **Disparador:** abre la Tienda, toca una categoría del carrusel, escribe en el buscador, cambia
  un filtro o el orden, o toca el nombre de un socio en una tarjeta.

## Precondiciones

1. El participante tiene sesión.
2. Existe el catálogo de [[categoria_comercial]] sembrado (catálogo interno, R-PUB-09).
3. Lo que se muestra cumple lo mismo que en CU-138: [[publicacion_comercial]] `PUBLICADA` y
   vigente, de un [[socio_comercial]] `ACTIVO`, con su [[pieza_creativa]] `APROBADA`.

## Flujo principal

1. La app pide las categorías activas (`listarCategoriasDeLaTienda`) y dibuja el carrusel en su
   `orden`, con el ícono que nombra `iconoClave`.
2. El participante elige una categoría, escribe un texto o ajusta filtros; la app pide
   `listarCatalogoDeAliados` con `categoria`, `q`, `socio`, `precioMin`, `precioMax`,
   `entregaMaxDias`, `calificacionMin` y `orden` (lista blanca: `RECIENTES`, `PRECIO_ASC`,
   `PRECIO_DESC`, `MEJOR_CALIFICADOS`).
3. El sistema normaliza `q` (sin acentos ni mayúsculas, R-PUB-09) y la busca en el título y el
   texto de la pieza, la razón social del socio y el nombre de la categoría; aplica los filtros y
   ordena con desempate por `id` (regla 96.6.2).
4. Devuelve la página con cada publicación, su categoría y su calificación agregada (promedio con
   un decimal y cantidad de reseñas publicadas, [[CU-141 Calificar y reseñar una compra]]), y el
   cursor opaco `proximoCursor` si la página vino llena.
5. Al tocar un socio, la app pide `verPerfilDeSocio`: nombre, logo, descripción, categoría
   principal, calificación (promedio, conteo y distribución por estrellas), ventas confirmadas,
   plazo de entrega promedio y cantidad de publicaciones activas; y `listarCatalogoDelSocio`
   para sus tarjetas (mismos filtros y orden que el paso 2, fijado el socio).

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 2a | `orden` fuera de la lista blanca | 400 `AP-CU140-01`, sin consultar |
| 2b | `precioMin` mayor que `precioMax`, o un precio que no es decimal con dos cifras | 400 `AP-CU140-02` |
| 2c | `categoria` que no existe o está inactiva | 400 `AP-CU140-03` (la app solo ofrece las activas) |
| 2d | `q` con menos de 2 o más de 80 caracteres después de normalizar | 400 `AP-CU140-04` |
| 2e | `cursor` que no corresponde al `orden` pedido, o `cursor` junto con `despuesDeFecha`/`despuesDeId` | 400 `AP-CU140-05` |
| 2f | `lat` sin `lon` o al revés; `radioKm` o `orden=CERCANIA` sin ubicación | 400 `AP-CU140-06` |
| 3a | Nada coincide | Página vacía (200); la app dice qué filtro quitar |
| 5a | El socio no existe, no está `ACTIVO` o no tiene nada a la venta | 404 igual en todos los casos: no se cuenta por qué |
| — | Sin sesión / con otro rol | 401 / 403 |

## Postcondiciones

- Nada cambia: ninguna escritura, ningún saldo. La respuesta nunca trae documento, contacto,
  representante ni datos de compradores del socio (regla 90.1.8).

## Contrato · `openapi/publicidad.yaml` 1.3.0

Operaciones (aditivas, todas `PARTICIPANTE`): `listarCategoriasDeLaTienda`
(`GET /publicidad/categorias`), `listarCatalogoDeAliados` con filtros nuevos
(`GET /publicidad/catalogo`), `verPerfilDeSocio` (`GET /publicidad/socios/{socioId}`) y
`listarCatalogoDelSocio` (`GET /publicidad/socios/{socioId}/catalogo`). Los parámetros
`despuesDeFecha`/`despuesDeId` de 1.1.0 siguen valiendo para `RECIENTES` (compatibilidad); el
cursor nuevo es opaco. Precios como cadena decimal en BOB (R-PUB-07).

```ts
export const FiltrosCU140 = z.object({
  q: z.string().min(2).max(80).optional(),
  categoria: z.string().regex(/^[A-Z][A-Z0-9_]{1,39}$/).optional(),
  socio: z.string().uuid().optional(),
  precioMin: z.string().regex(/^\d+\.\d{2}$/).optional(),
  precioMax: z.string().regex(/^\d+\.\d{2}$/).optional(),
  entregaMaxDias: z.number().int().min(1).max(30).optional(),
  calificacionMin: z.number().int().min(1).max(5).optional(),
  orden: z.enum(['RECIENTES', 'PRECIO_ASC', 'PRECIO_DESC', 'MEJOR_CALIFICADOS', 'CERCANIA']).default('RECIENTES'),
  lat: z.string().optional(), // WGS 84, como mucho dos decimales: posición aproximada
  lon: z.string().optional(),
  radioKm: z.number().int().min(1).max(500).optional(),
  limite: z.number().int().min(1).max(50).default(20),
  cursor: z.string().max(200).optional(),
}).strict()

export const ErroresCU140 = {
  ORDEN_NO_ADMITIDO: 'AP-CU140-01',
  FILTRO_DE_PRECIO_INVALIDO: 'AP-CU140-02',
  CATEGORIA_DESCONOCIDA: 'AP-CU140-03',
  BUSQUEDA_FUERA_DE_RANGO: 'AP-CU140-04',
  CURSOR_INVALIDO: 'AP-CU140-05',
  UBICACION_INCOMPLETA: 'AP-CU140-06',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `ORDEN_NO_ADMITIDO` | El `orden` no está en la lista blanca: nunca se interpola en la consulta |
| `FILTRO_DE_PRECIO_INVALIDO` | Un precio mal formado o `precioMin` mayor que `precioMax` |
| `CATEGORIA_DESCONOCIDA` | El código de categoría no existe o está inactivo |
| `BUSQUEDA_FUERA_DE_RANGO` | `q` normalizado tiene menos de 2 o más de 80 caracteres |
| `CURSOR_INVALIDO` | El cursor no se puede leer, es de otro orden, o viene junto con el cursor de 1.1.0 |
| `UBICACION_INCOMPLETA` | Falta una de las dos coordenadas, o se pide radio o cercanía sin ubicación |

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `OrdenDelCatalogo` | Lista blanca de órdenes → columnas y desempate; rechaza lo demás |
| Átomo | `CursorDelCatalogo` | Codifica y valida el cursor opaco por orden |
| Molécula | `CatalogoDeAliadosRepositorio` | Consulta con filtros, búsqueda normalizada (la misma expresión del índice R-PUB-09) y agregados |
| Molécula | `PerfilDeSocioRepositorio` | Perfil público y estadísticas desde datos propios de publicidad |
| Organismo | `CU140ExplorarLaTienda` | Valida filtros y arma la página o el perfil |
| Página | Tienda y página del socio en `apps/movil` | Carrusel, buscador, chips de filtro, tarjetas y estadísticas |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| — (solo lectura) | — | `PARTICIPANTE` |

## Interfaz

- **App:** carrusel horizontal de categorías con ícono 3D (`assets/categorias/<iconoClave>.webp`
  del paquete de diseño), buscador con espera de 300 ms, chips de filtro con hoja de filtros,
  tarjetas con imagen, precio, estrellas y socio tocable; página del socio con cabecera,
  estadísticas y grilla de productos. Cuatro estados en cada vista; claro y oscuro.
- **Backoffice:** administrar categorías es la Ola 2 (H2.S2); hoy se cambian en la semilla.

## Restricciones aplicables

`R-PUB-09` (categoría codificada y búsqueda normalizada con índice) · `R-PUB-07` (orden estable y
precio en BOB) · `R-PUB-04` (solo piezas aprobadas).

## Evidencia que deja

[[categoria_comercial]] · [[publicacion_comercial]] · [[socio_comercial]] · [[pieza_creativa]] ·
[[resena_compra]] (agregados) · [[compra_a_aliado]] (ventas confirmadas) · [[compra_a_aliado_operacion]]
(plazo de entrega).

## Criterios de aceptación

```gherkin
Dada una oferta publicada cuyo título es «Café de Caranavi»
Cuando el participante busca «cafe»
Entonces la oferta aparece en la página

Dadas ofertas de las categorías ALMACEN y TECNOLOGIA
Cuando el participante filtra por categoria=ALMACEN
Entonces solo ve las de ALMACEN, ordenadas de la más nueva a la más vieja con desempate por id

Dado un pedido con orden=PRECIO
Cuando llega al catálogo
Entonces responde 400 AP-CU140-01 y no consulta la base

Dado un socio SUSPENDIDO
Cuando alguien pide su perfil
Entonces recibe 404 igual que para un socio que no existe

Dado un socio ACTIVO con dos compras entregadas y una reseña de 4 estrellas
Cuando el participante abre su página
Entonces ve ventasConfirmadas 2, promedio 4.0 con 1 reseña, y ningún dato de contacto ni documento

Dadas ofertas de negocios con sucursales a distintas distancias
Cuando el participante ordena por CERCANIA y recorre todas las páginas
Entonces ve cada oferta una sola vez, de la más cercana a la más lejana, y al final las que no tienen sucursal

Dadas ofertas con sucursal cerca y lejos de donde está la persona
Cuando filtra por un radio de 5 km con cualquier orden
Entonces solo ve las que tienen una sucursal activa adentro
```

## Ver también

[[CU-138 Consultar el catálogo de aliados]] · [[CU-141 Calificar y reseñar una compra]] ·
[[CU-142 Sugerir al socio]] · [[CU-161 Administrar las sucursales del socio]] ·
[[CU-162 Guardar publicaciones de la tienda]]
