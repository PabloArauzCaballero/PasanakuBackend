---
tags:
  - caso-uso
  - modulo/09-auditoria-reportes-y-cumplimiento
codigo: CU-241
criticidad: media
actores: [Dirección, Tesorería, Contabilidad, Comercial, Sistemas, Auditoría]
normas: [ISO 27001 A.5.15 control de acceso, control interno]
---

# CU-241 — Compartir un tablero con un área

> **Objetivo.** Que un área entera abra el mismo tablero, sin que nadie reciba un dato que no
> podía ver.

## Actores y disparador

- **Quien armó el tablero**, con `TABLERO_COMPARTIR`: elige las áreas.

## Precondiciones

1. El tablero es suyo ([[CU-240 Armar un tablero propio]]).

## Flujo principal

1. La pantalla dice, antes de elegir, qué indicadores del tablero no ve cada área. La lista es completa: vacía, deja de compartirlo.
2. El servidor comprueba que cada área ya ve **todos** los indicadores del tablero.
3. Reemplaza las `area_de_tablero` solo si el tablero no cambió desde que se leyó.
4. En la misma transacción queda un `CAMBIO_CONFIGURACION` en [[bitacora_evento]].
5. Quien tiene el permiso de esa área lo encuentra en su lista. Puede verlo y copiarlo, no cambiarlo.
6. Si quien lo armó se fue o cambió de área, la jefatura (`TABLERO_COMPARTIR` y el permiso del área) lo toma: pasa a
   ser suyo, sigue compartido, y la bitácora guarda las dos personas.

## Flujos alternativos

| Paso | Condición | Respuesta |
| --- | --- | --- |
| 1 | No tiene `TABLERO_COMPARTIR` | 403 |
| 1 | No es quien lo armó | 403 `AP-CU240-05`, o 404 `AP-CU240-01` si tampoco lo ve |
| 2 | El área no ve algún indicador | 422 `AP-CU241-01`, con el área y los códigos; no se comparte |
| 3 | Cambió después de leerlo | 409 `AP-CU240-03` |
| 5 | Después se le agrega un indicador que el área no ve | 422 `AP-CU241-01`; el cambio no se guarda |
| 6 | Quien lo toma ya tiene el máximo de tableros | 422 `AP-CU240-04` |
| 5 | La persona pierde el permiso del área | Deja de verlo en el momento |

## Postcondiciones

El área ve el armado. Los valores los sigue decidiendo CU-98 en cada lectura.

## Contrato · `openapi/auditoria.yaml`

```ts
export const EntradaCU241 = z.object({
  areas: z.array(z.enum(['FINANCIERO','CONTABILIDAD','RIESGOS','CUMPLIMIENTO','OPERACIONES','SOPORTE','MARKETING','COMERCIAL','SISTEMAS'])).max(10),
  version: z.number().int().min(1),
}).strict()
```

`PUT /indicadores/tableros/{tableroId}/areas` → el tablero, con su versión nueva.
`PUT /indicadores/tableros/{tableroId}/dueno?version=` → el tablero, ya propio.

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `AreaDeTablero` | Qué permiso y qué familias son de cada área; puro |
| Molécula | `TableroRepositorio` | Reemplaza las áreas con la versión como condición |
| Organismo | `CU241CompartirTablero` | Comprueba que el área lo vea todo y deja la bitácora |
| Página | `RutasDeTableros` | Traduce y delega |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| Bitácora `CAMBIO_CONFIGURACION` | — | `TABLERO_COMPARTIR` |

## Interfaz

- **App:** sin pantalla.
- **Backoffice:** Tablero → Mis tableros → Compartir.

## Restricciones aplicables

Ninguna regla nombrada propia.

## Evidencia que deja

`area_de_tablero` · [[bitacora_evento]]

## Criterios de aceptación

```gherkin
Dado un tablero con indicadores financieros
Cuando quien lo armó lo comparte con el área financiera
Entonces otra persona de esa área lo ve, no puede cambiarlo y queda en la bitácora

Dado un tablero con un indicador financiero
Cuando se intenta compartir con el área comercial
Entonces se rechaza con AP-CU241-01 y nadie más lo ve

Dado un tablero compartido cuya dueña dejó el área
Cuando la jefatura de esa área lo toma
Entonces pasa a ser suyo, el área lo sigue viendo y queda en la bitácora

Dada una persona que veía un tablero compartido
Cuando pierde el permiso de esa área
Entonces deja de verlo en el momento
```

## Ver también

[[CU-240 Armar un tablero propio]] · ADR-098
