---
tags:
  - caso-uso
  - modulo/14-publicidad-campanas
codigo: CU-147
criticidad: media
actores: [Socio comercial, Operaciones]
normas: [Política comercial interna, Regla 96.3.2 (precondición en la escritura), Regla 91.1.1 (precio exacto)]
---

# CU-147 — Gestionar los productos del socio

> **Objetivo.** Que el socio dé de alta productos uno por uno, cambie precio, stock y texto, los
> pause, los reanude y los retire (baja), con la moderación previa de siempre y sin que un cambio de
> precio toque las compras ya hechas.

## Actores y disparador

- **Actor principal:** un usuario `ADMIN` o `VENTAS` del socio (o el operador durante el alta).
- **Disparador:** «Productos» en el portal.

## Precondiciones

1. El [[socio_comercial]] está `POSTULADO` o `ACTIVO`; para publicar, `ACTIVO`.

## Flujo principal

1. Lista sus productos en cualquier estado (`listarProductosDelSocio`).
2. Crea uno (`crearProductoDelSocio`): nace la [[pieza_creativa]] `EN_REVISION` y la
   [[publicacion_comercial]] `BORRADOR` con precio en BOB (cadena decimal), stock, entrega y
   [[categoria_comercial]]; sube la imagen (`subirImagenDeProducto`, tipo real JPEG/PNG/WebP ≤ 5 MB).
3. Operaciones modera la pieza (CU-112).
4. Con la pieza aprobada, publica (`cambiarEstadoDeProducto`, `PUBLICAR`); la publicación entra a
   la tienda (CU-138/140).
5. Edita (`editarProductoDelSocio`): precio y stock al instante; título, texto o imagen vuelven a
   moderación. Las compras ya hechas conservan el precio copiado (CU-139).
6. Suma hasta nueve fotos más (`agregarFotoDeProducto`), las ordena y las quita. Cada una es una
   [[publicacion_imagen]] con su propia [[pieza_creativa]]: se ve en la tienda cuando la aprueban, sin sacar
   el producto de la venta. A toda imagen se le quitan los metadatos (ubicación incluida) antes de guardarla.
7. Pausa, reanuda o retira con la precondición en la escritura (`UPDATE … WHERE estado = …`).

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 2a | Categoría inexistente o inactiva | 422 `AP-CU147-03` |
| 2b | Imagen con tipo real no admitido, que no se puede abrir, WebP animado, o de más de 25 megapíxeles u 8000 px de lado / de más de 5 MB | 422 `AP-CU147-05` / 413 |
| 6e | Producto retirado o negocio suspendido | Sus fotos dejan de servirse; quien ya compró conserva los datos de su compra sin la imagen |
| 4a | Publicar con la pieza sin aprobar | 409 `AP-CU147-02` |
| 6c | Una foto más de las nueve | 422 `AP-CU147-06` |
| 6d | El orden enviado no nombra exactamente las fotos actuales | 409 `AP-CU147-07` |
| 6a | Una acción que no aplica al estado (p. ej. reanudar algo publicado o tocar algo retirado) | 409 `AP-CU147-01` |
| 6b | Dos acciones a la vez sobre el mismo producto | Gana la primera; la otra recibe 409 `AP-CU147-01` |
| — | Un usuario `ATENCION` | 403 `AP-CU147-04` |
| — | Producto de otro socio | 404 |

## Postcondiciones

- El producto queda en el estado pedido o en el que tenía; nunca en uno intermedio.

## Contrato · `openapi/publicidad.yaml`

Publicidad 1.4.0: `listarProductosDelSocio`, `crearProductoDelSocio`, `editarProductoDelSocio`,
`subirImagenDeProducto`, `cambiarEstadoDeProducto` (`PORTAL_SOCIO` o `PUBLICIDAD_ANUNCIANTES`, rol
`ADMIN`/`VENTAS`).

```ts
export const EntradaCU147 = z.object({
  titulo: z.string().min(3).max(120),
  texto: z.string().max(1000).nullable().optional(),
  precio: z.string().regex(/^\d+\.\d{2}$/),
  stock: z.number().int().min(0).nullable().optional(),
  entregaEstimadaDias: z.number().int().min(1).max(30),
  categoria: z.string().regex(/^[A-Z][A-Z0-9_]{1,39}$/),
  vigenteHasta: z.string().date().nullable().optional(),
}).strict()

export const ErroresCU147 = {
  TRANSICION_NO_ADMITIDA: 'AP-CU147-01',
  PIEZA_SIN_APROBAR: 'AP-CU147-02',
  CATEGORIA_DESCONOCIDA: 'AP-CU147-03',
  ROL_INSUFICIENTE: 'AP-CU147-04',
  IMAGEN_NO_ADMITIDA: 'AP-CU147-05',
  LIMITE_DE_FOTOS: 'AP-CU147-06',
  FOTOS_CAMBIARON: 'AP-CU147-07',
  FOTO_NO_DISPONIBLE: 'AP-CU147-08',
  FOTO_NO_GUARDADA: 'AP-CU147-09',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `TRANSICION_NO_ADMITIDA` | La acción no aplica al estado actual del producto |
| `PIEZA_SIN_APROBAR` | Se intenta publicar sin la pieza aprobada |
| `CATEGORIA_DESCONOCIDA` | La categoría no existe o está inactiva |
| `ROL_INSUFICIENTE` | El rol del usuario en el socio no gestiona productos |
| `IMAGEN_NO_ADMITIDA` | La imagen no es JPEG, PNG ni WebP por su contenido, no se puede abrir o tiene demasiados píxeles |
| `LIMITE_DE_FOTOS` | El producto ya tiene nueve fotos además de la portada |
| `FOTOS_CAMBIARON` | Las fotos cambiaron mientras se ordenaban: hay que volver a leerlas |
| `FOTO_NO_DISPONIBLE` | La foto existe y el almacén no la entregó: 404 sin caché; el resto de la tienda sigue |
| `FOTO_NO_GUARDADA` | El almacén no recibió la foto: 503 y no cambia nada |

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `AccionSobreProducto` | Transiciones válidas (PUBLICAR, PAUSAR, REANUDAR, RETIRAR) |
| Molécula | `ProductosDelSocioRepositorio` | Escrituras con precondición; precio `BigDecimal` |
| Organismo | `CU147GestionarProductos` | Alta, edición, imagen y transiciones |
| Página | Portal «Productos» | Tabla/tarjetas, formulario, acciones con confirmación |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `publicidad.oferta_publicada` / `_pausada` / `_retirada` (outbox) | Moderación (CU-112) cuando cambia el contenido | `PORTAL_SOCIO` + `ADMIN`/`VENTAS` |

## Interfaz

- Lista con estado de publicación y de moderación (texto e ícono), filtro por estado, acciones por
  fila; formulario con precio como texto decimal y error asociado al campo.

## Restricciones aplicables

`R-PUB-07` (precio en bolivianos y vigencia coherente) · `R-PUB-04` (moderación previa) ·
`R-PUB-09` (categoría codificada) · `R-PUB-18` (hasta nueve fotos, cada una con su pieza).

## Evidencia que deja

[[publicacion_comercial]] · [[pieza_creativa]] · [[revision_creativa]] · [[categoria_comercial]].

## Criterios de aceptación

```gherkin
Dado un producto BORRADOR con la pieza APROBADA
Cuando el ADMIN lo publica
Entonces el producto queda PUBLICADA y aparece en la tienda

Dado un producto BORRADOR con la pieza EN_REVISION
Cuando el ADMIN intenta publicarlo
Entonces recibe 409 AP-CU147-02 y sigue en BORRADOR

Dado un producto PUBLICADA
Cuando dos usuarios lo pausan y lo retiran al mismo tiempo
Entonces una de las dos acciones gana y la otra recibe 409 AP-CU147-01

Dado un usuario ATENCION del socio
Cuando intenta crear un producto
Entonces recibe 403 AP-CU147-04

Dado un producto PUBLICADA
Cuando el negocio le suma una foto
Entonces el producto sigue a la venta y la foto se ve recién cuando moderación la aprueba

Dado un producto con varias fotos adicionales
Cuando el negocio las reordena
Entonces quedan en ese orden, y una lista que ya no coincide recibe 409 AP-CU147-07 sin cambiar nada
```

## Ver también

[[CU-144 Cargar el catálogo de un socio]] · [[CU-146 Editar el perfil del socio]] ·
[[CU-175 Definir paquetes y habilitárselos a un socio]]
