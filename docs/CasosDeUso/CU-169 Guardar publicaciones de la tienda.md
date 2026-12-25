---
tags:
  - caso-uso
  - modulo/14-publicidad-campanas
codigo: CU-169
criticidad: baja
actores: [Participante]
normas: [Política comercial interna, Regla 90.2 (datos personales)]
---

# CU-169 — Guardar publicaciones de la tienda

> **Objetivo.** Que una persona guarde lo que le interesa de la tienda y lo encuentre después, desde
> cualquier teléfono. Es dato suyo: no se le informa al negocio ni a nadie más.

## Actores y disparador

- **Actor principal:** el participante con sesión.
- **Disparador:** el corazón en una oferta y la lista «Guardados».

## Precondiciones

1. Para guardar, la [[publicacion_comercial]] está a la venta ([[CU-140 Explorar la tienda por categorías, búsqueda y filtros]]).

## Flujo principal

1. Guarda una oferta (`guardarPublicacion`): queda una [[publicacion_guardada]] por persona y publicación.
2. Las lista (`listarGuardados`), de la última a la primera, con desempate por id.
3. La quita (`quitarGuardado`).

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 1a | Ya estaba guardada | 204, sin otra fila |
| 1b | La oferta no existe o no está a la venta | 404 |
| 1c | La persona ya guardó 500 | 422 `AP-CU169-01` |
| 2a | Una guardada ya no está a la venta | Sigue en la lista con `disponible` en falso |
| 2b | Moderación la retiró | No se muestra |
| 3a | No estaba guardada | 204, nada cambia |

## Postcondiciones

- Cada persona ve solo lo suyo: lo impone la política de fila, no la consulta.

## Contrato · `openapi/publicidad.yaml`

Publicidad 4.0.0: `guardarPublicacion`, `quitarGuardado` y `listarGuardados` (`PARTICIPANTE`). El catálogo
trae `guardada` en cada oferta.

```ts
export const ConsultaCU169 = z.object({
  limite: z.number().int().min(1).max(50).default(20),
  cursor: z.string().max(200).optional(),
}).strict()

export const ErroresCU169 = {
  LIMITE_DE_GUARDADOS: 'AP-CU169-01',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `LIMITE_DE_GUARDADOS` | La persona ya tiene 500 publicaciones guardadas |

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Molécula | `GuardadosRepositorio` | Alta y baja idempotentes, y la página |
| Organismo | `CU169Guardados` | Exige que esté a la venta y el límite |
| Página | Guardados en `apps/movil` | Lista y corazón |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| — | — | `PARTICIPANTE` |

## Interfaz

- **App:** corazón en la tarjeta y en el detalle; lista «Guardados» con las que ya no están a la venta marcadas.
- **Backoffice y portal:** sin pantalla: es dato de la persona.

## Restricciones aplicables

`R-PUB-19` (una vez por persona, y solo ella lo ve).

## Evidencia que deja

[[publicacion_guardada]].

## Criterios de aceptación

```gherkin
Dada una oferta a la venta
Cuando la persona la guarda dos veces
Entonces queda guardada una sola vez y el catálogo la marca como guardada

Dadas dos personas con guardados distintos
Cuando cada una lista los suyos con el rol real de la base
Entonces ninguna ve lo que guardó la otra

Dada una oferta guardada que el negocio pausó
Cuando la persona abre sus guardados
Entonces la ve como no disponible

Dada una persona con más guardados que los de una página
Cuando recorre todas las páginas
Entonces ve cada uno una sola vez, del último al primero
```

## Ver también

[[CU-140 Explorar la tienda por categorías, búsqueda y filtros]]
