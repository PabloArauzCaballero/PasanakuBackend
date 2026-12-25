---
tags:
  - caso-uso
  - modulo/14-publicidad-campanas
codigo: CU-142
criticidad: media
actores: [Participante, Socio comercial]
normas: [Política comercial interna, Regla 90.2.1 (datos personales), Regla 91.2 (invariante en la base)]
---

# CU-142 — Sugerir al socio

> **Objetivo.** Que un cliente le diga a un socio qué producto le gustaría o qué mejorar, con
> 1 a 5 estrellas, sin que eso se publique en la Tienda: la sugerencia la lee el socio en su
> portal y entra en su analítica (Ola 2). Solo sugiere quien **le compró algo** a ese socio y lo
> recibió. Decisión D1 de Pablo (2026-12-05); el sentimiento se calcula por reglas y estrellas,
> sin IA ni proveedor externo (D3).

## Actores y disparador

- **Actor principal:** el participante con una compra entregada a ese socio.
- **Actor secundario:** un [[representante_socio_comercial]] `ACTIVO` del socio (lee).
- **Disparador:** el botón «Sugerir al socio» en la página del socio o en «Mis compras».

## Precondiciones

1. La persona tiene al menos una [[compra_a_aliado]] de ese [[socio_comercial]] en
   `ENTREGA_CONFIRMADA` o `PAGADA` (R-PUB-11).

## Flujo principal

1. La persona envía `sugerirAlSocio` con `Idempotency-Key`, `tipo` (`PRODUCTO`, `MEJORA`, `OTRO`),
   `estrellas` y `texto`.
2. El sistema elige la compra entregada más reciente de la persona con ese socio (la persona no
   la elige: no hay identificador de compra que manipular), filtra el texto como en
   [[CU-141 Calificar y reseñar una compra]] y guarda la [[sugerencia_socio]] `RECIBIDA`; el
   trigger de R-PUB-11 vuelve a verificar la elegibilidad en la escritura.
3. La persona ve sus sugerencias en `listarMisSugerencias`.
4. Un representante activo del socio las lista con `listarSugerenciasDelSocio` (lectura sin
   efecto) y marca las que abrió con `marcarSugerenciasLeidas` (lista de ids; `RECIBIDA` → `LEIDA`
   con la precondición en el UPDATE, idempotente por estado: repetirla no cambia nada).

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 1a | El socio no existe o no está `ACTIVO` | 404, sin contar por qué |
| 2a | La persona no tiene compras entregadas de ese socio | 409 `AP-CU142-01` |
| 2b | La misma `Idempotency-Key` repetida | La misma sugerencia (201), sin otra fila |
| 2c | La clave ya identifica otra operación | 422 `AP-CU142-02` |
| 2d | El texto queda vacío después de filtrar | 422 `AP-CU142-03` |
| 4a | Lista o marca alguien que no es representante activo del socio | 404 (BOLA) |
| 4c | Lo representa sin `SUGERENCIAS_VER` (listar) o `SUGERENCIAS_GESTIONAR` (marcar) | 403 `AP-CU150-02` |
| 4b | Marca ids ajenos, inexistentes o ya `LEIDA` | 200 con `marcadas` = 0 para esos; no cambian |
| — | Sin sesión / con otro rol | 401 / 403 |

## Postcondiciones

- La sugerencia no aparece en la Tienda: es privada entre el cliente y el socio. El socio ve a quien
  sugiere como «Comprador verificado» (A10): nunca su nombre, su id ni su contacto.

## Contrato · `openapi/publicidad.yaml` 1.4.0

Operaciones (aditivas, todas `PARTICIPANTE`): `sugerirAlSocio`
(`POST /publicidad/socios/{socioId}/sugerencias`, con `Idempotency-Key`), `listarMisSugerencias`
(`GET /publicidad/sugerencias/mias`), `listarSugerenciasDelSocio`
(`GET /publicidad/socios/{socioId}/sugerencias`, solo representante activo, sin efecto) y
`marcarSugerenciasLeidas` (`POST /publicidad/socios/{socioId}/sugerencias/leidas`, 1.4.0, solo
representante activo, idempotente por estado).

```ts
export const EntradaCU142 = z.object({
  tipo: z.enum(['PRODUCTO', 'MEJORA', 'OTRO']),
  estrellas: z.number().int().min(1).max(5),
  texto: z.string().min(1).max(1000),
}).strict()

export const ErroresCU142 = {
  SIN_COMPRA_ENTREGADA_AL_SOCIO: 'AP-CU142-01',
  CLAVE_DE_OTRA_OPERACION: 'AP-CU142-02',
  TEXTO_NO_PUBLICABLE: 'AP-CU142-03',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `SIN_COMPRA_ENTREGADA_AL_SOCIO` | La persona no le compró nada a ese socio, o nada le llegó todavía |
| `CLAVE_DE_OTRA_OPERACION` | La clave ya identifica otra sugerencia u otra operación |
| `TEXTO_NO_PUBLICABLE` | Después de enmascarar groserías y datos personales no queda texto |

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `FiltroDeTexto` | El mismo de CU-141 |
| Molécula | `SugerenciaAlSocioRepositorio` | Inserta con la elegibilidad en la escritura; marca leídas con precondición |
| Organismo | `CU142SugerirAlSocio` | Elige la compra que habilita, filtra y guarda idempotente |
| Página | Hoja «Sugerir al socio» en `apps/movil` | Tipo, estrellas y texto |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `publicidad.sugerencia_recibida` (outbox; la consume la analítica de la Ola 2) | — | `PARTICIPANTE` · representante `ACTIVO` del socio para listar y marcar leídas las del socio |

## Interfaz

- **App:** hoja con selector de tipo, estrellas accesibles y texto; botón bloqueado mientras se
  envía; confirmación «Tu sugerencia le llegó a <socio>». El botón solo aparece si «Mis compras»
  tiene una entregada de ese socio (y el servidor igual rechaza si no).
- **Portal del socio (Ola 2):** bandeja de sugerencias y analítica.

## Restricciones aplicables

`R-PUB-11` (la habilita una compra entregada del mismo socio y de quien sugiere).

## Evidencia que deja

[[sugerencia_socio]] · [[compra_a_aliado]] · [[socio_comercial]].

## Criterios de aceptación

```gherkin
Dada una persona con una compra PAGADA del socio
Cuando le sugiere un producto con 5 estrellas dos veces con la misma clave
Entonces queda una sola sugerencia RECIBIDA

Dada una persona sin compras entregadas de ese socio
Cuando intenta sugerirle algo
Entonces recibe 409 AP-CU142-01 y no se crea nada

Dado un participante que no representa al socio
Cuando pide las sugerencias del socio
Entonces recibe 404 y no ve ninguna

Dado un representante activo del socio con dos sugerencias RECIBIDA
Cuando las lista dos veces y después las marca leídas dos veces
Entonces el listado no cambia su estado, la primera marca devuelve 2 y la segunda 0
```

## Ver también

[[CU-140 Explorar la tienda por categorías, búsqueda y filtros]] · [[CU-141 Calificar y reseñar una compra]]
