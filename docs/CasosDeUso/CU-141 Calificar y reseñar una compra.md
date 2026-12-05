---
tags:
  - caso-uso
  - modulo/14-publicidad-campanas
codigo: CU-141
criticidad: alta
actores: [Participante, Socio comercial, Moderador]
normas: [Política comercial interna, Regla 90.1.3 (objeto), Regla 90.2.1 (datos personales), Regla 91.2 (invariante en la base)]
---

# CU-141 — Calificar y reseñar una compra

> **Objetivo.** Que las estrellas de la Tienda sean de compradores verificados: quien recibió una
> compra (`ENTREGA_CONFIRMADA` o `PAGADA`) califica el producto y al socio de 1 a 5 y escribe una
> reseña opcional, **una vez por compra**; la reseña se publica al instante con el filtro
> automático (groserías y datos personales enmascarados), cualquiera la puede denunciar y el
> socio la puede responder una vez. Decisión D8 de Pablo (2026-12-05). Es la puerta de entrada:
> «Mis compras» lista lo que la persona compró y si todavía puede calificar.

## Actores y disparador

- **Actor principal:** el participante que compró (califica, reseña, denuncia, ve «Mis compras»).
- **Actor secundario:** un [[representante_socio_comercial]] `ACTIVO` del socio (responde).
- **Moderador:** resuelve las denuncias (la bandeja es la Ola 2; hoy la denuncia pasa la reseña a
  `EN_REVISION` y la saca de la tienda).

## Precondiciones

1. La [[compra_a_aliado]] es de quien califica (`comprada_por`) y está `ENTREGA_CONFIRMADA` o
   `PAGADA` ([[CU-139 Comprar a un aliado con saldo retenido]]).
2. La compra todavía no tiene [[resena_compra]] (R-PUB-10).

## Flujo principal

1. La persona abre «Mis compras» (`listarMisCompras`): sus compras, de la más nueva a la más
   vieja, con `puedeCalificar` y, si ya calificó, el id de su reseña.
2. Elige una compra entregada y envía `calificarCompra` con `Idempotency-Key`,
   `estrellasProducto`, `estrellasSocio` y `texto` opcional.
3. El sistema pasa el texto por el filtro automático (groserías, teléfonos, correos y números de
   documento → `***`), marca `textoFiltrado` si enmascaró algo y guarda la reseña `PUBLICADA` con
   el producto y el socio **copiados de la compra**; el trigger de R-PUB-10 vuelve a verificar
   la elegibilidad en la escritura.
4. La reseña aparece en la publicación (`listarResenasDePublicacion`) y en el socio
   (`listarResenasDeSocio`), y entra en los promedios de [[CU-140 Explorar la tienda por categorías, búsqueda y filtros]].
5. Un representante activo del socio responde una vez (`responderResena`, filtrado igual).
6. Cualquier participante denuncia una reseña ajena (`denunciarResena`, una vez por persona): se
   crea la [[denuncia_resena]] y la reseña pasa a `EN_REVISION`, fuera de la tienda.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 2a | La compra no existe o es de otra persona | 404, sin contar por qué (BOLA) |
| 2b | La compra no está entregada (`RETENIDA`, `LIBERADA`, `RECHAZADA`…) | 409 `AP-CU141-01` |
| 2c | La compra ya tiene reseña, con otra clave | 409 `AP-CU141-02` |
| 2d | La misma `Idempotency-Key` repetida | La misma reseña (201), sin otra fila |
| 2e | La clave ya identifica otra operación o otra compra | 422 `AP-CU141-06` |
| 3a | El texto queda vacío después de filtrar | 422 `AP-CU141-03`; la persona reescribe (las estrellas no se pierden en la app) |
| 5a | Responde alguien que no es representante activo del socio | 404 (BOLA) |
| 5b | La reseña ya tiene respuesta | 409 `AP-CU141-04` |
| 6a | La misma persona denuncia otra vez | 409 `AP-CU141-05` |
| 6b | El autor denuncia su propia reseña | 422 `AP-CU141-07` |
| — | Sin sesión / con otro rol | 401 / 403 |

## Postcondiciones

- Una compra, a lo sumo una reseña; la reseña no cambia de compra ni de autor (R-PUB-10).
- El texto guardado ya está filtrado: el original con datos personales no se guarda ni se loguea
  (regla 90.2.1).

## Contrato · `openapi/publicidad.yaml` 1.3.0

Operaciones (aditivas, todas `PARTICIPANTE`; las de escritura con `Idempotency-Key`):
`listarMisCompras` (`GET /publicidad/compras/mias`), `calificarCompra`
(`POST /publicidad/compras/{compraId}/resena`), `listarResenasDePublicacion`
(`GET /publicidad/catalogo/{publicacionId}/resenas`), `listarResenasDeSocio`
(`GET /publicidad/socios/{socioId}/resenas`), `responderResena`
(`POST /publicidad/resenas/{resenaId}/respuesta`) y `denunciarResena`
(`POST /publicidad/resenas/{resenaId}/denuncia`). La reseña pública muestra el nombre de pila y la
inicial del apellido del autor, nunca su id ni su contacto.

```ts
export const EntradaCU141 = z.object({
  estrellasProducto: z.number().int().min(1).max(5),
  estrellasSocio: z.number().int().min(1).max(5),
  texto: z.string().max(1000).optional(),
}).strict()

export const ErroresCU141 = {
  COMPRA_NO_CALIFICABLE: 'AP-CU141-01',
  COMPRA_YA_CALIFICADA: 'AP-CU141-02',
  TEXTO_NO_PUBLICABLE: 'AP-CU141-03',
  RESENA_YA_RESPONDIDA: 'AP-CU141-04',
  RESENA_YA_DENUNCIADA: 'AP-CU141-05',
  CLAVE_DE_OTRA_OPERACION: 'AP-CU141-06',
  NO_SE_DENUNCIA_LA_PROPIA: 'AP-CU141-07',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `COMPRA_NO_CALIFICABLE` | La compra existe y es de la persona, pero la entrega no está confirmada |
| `COMPRA_YA_CALIFICADA` | La compra ya tiene su reseña (una por compra) |
| `TEXTO_NO_PUBLICABLE` | Después de enmascarar groserías y datos personales no queda texto |
| `RESENA_YA_RESPONDIDA` | El socio ya respondió esa reseña |
| `RESENA_YA_DENUNCIADA` | La persona ya denunció esa reseña |
| `CLAVE_DE_OTRA_OPERACION` | La clave ya identifica otra reseña, respuesta o denuncia |
| `NO_SE_DENUNCIA_LA_PROPIA` | El autor intenta denunciar su propia reseña |

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `FiltroDeTexto` | Enmascara groserías, teléfonos, correos y documentos; dice si enmascaró |
| Molécula | `ResenaDeCompraRepositorio` | Inserta con la elegibilidad en la escritura y las transiciones con precondición |
| Molécula | `MisComprasRepositorio` | Compras del actor, paginadas, con `puedeCalificar` |
| Organismo | `CU141CalificarCompra` | Califica, responde y denuncia, idempotente por clave |
| Página | «Mis compras» y hoja de calificación en `apps/movil` | Estrellas de producto y socio, reseña, denuncia |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `publicidad.resena_publicada`, `publicidad.resena_denunciada` (outbox; los consume la analítica de la Ola 2) | — | `PARTICIPANTE` · representante `ACTIVO` del socio para responder |

## Interfaz

- **App:** «Mis compras» con el botón «Calificar» solo en las entregadas sin reseña; hoja con dos
  filas de estrellas accesibles (producto y socio), texto opcional con contador, botón bloqueado
  mientras se envía; la reseña propia se ve publicada al volver. Menú «Denunciar» en cada reseña
  ajena.
- **Portal del socio (Ola 2):** responder desde el portal; hoy se expone por API.

## Restricciones aplicables

`R-PUB-10` (una reseña por compra entregada, de quien compró, inmutable en autor y compra; una
denuncia por persona) · `R-PUB-08` (la compra cambia de estado con precondición).

## Evidencia que deja

[[resena_compra]] · [[denuncia_resena]] · [[compra_a_aliado]] · [[representante_socio_comercial]].

## Criterios de aceptación

```gherkin
Dada una compra PAGADA de la persona
Cuando la califica con 5 y 4 estrellas dos veces con la misma clave
Entonces queda una sola reseña PUBLICADA

Dada una compra RETENIDA de la persona
Cuando intenta calificarla
Entonces recibe 409 AP-CU141-01 y no se crea nada

Dada una compra de otra persona
Cuando alguien ajeno intenta calificarla
Entonces recibe 404 y no se crea nada

Dada una reseña cuyo texto incluye un número de teléfono
Cuando se publica
Entonces el teléfono aparece enmascarado y textoFiltrado es verdadero

Dada una reseña publicada
Cuando una persona la denuncia dos veces
Entonces hay una sola denuncia, la reseña queda EN_REVISION y la segunda recibe 409 AP-CU141-05
```

## Ver también

[[CU-139 Comprar a un aliado con saldo retenido]] · [[CU-140 Explorar la tienda por categorías, búsqueda y filtros]] ·
[[CU-142 Sugerir al socio]]
