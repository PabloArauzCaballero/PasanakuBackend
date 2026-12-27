---
tags:
  - caso-uso
  - modulo/09-auditoria-reportes-y-cumplimiento
codigo: CU-240
criticidad: media
actores: [Dirección, Tesorería, Contabilidad, Comercial, Sistemas, Auditoría]
normas: [ISO 27001 A.5.15 control de acceso, control interno]
---

# CU-240 — Armar un tablero propio

> **Objetivo.** Que cualquier persona del backoffice junte en una pantalla los indicadores que
> mira todos los días, sin pedírselo a sistemas.

## Actores y disparador

- **Quien tiene algún tablero de área** (`TABLERO_FINANCIERO_VER`, `TABLERO_COMERCIAL_VER`,
  `TABLERO_SISTEMAS_VER` o `AUDITORIA_LEER`): arma, cambia, copia o borra un tablero.

## Precondiciones

1. Los indicadores que elige están en el catálogo vigente ([[definicion_indicador]]) y son de un
   área que ya ve.

## Flujo principal

1. La persona pide los indicadores disponibles. El servidor le da solo los de sus áreas.
2. Elige un nombre, si mira el día, el mes o el año, y hasta 24 indicadores con su gráfico.
3. Guarda con una clave de idempotencia. Quedan un `tablero` y sus `tarjeta_de_tablero`.
4. Al abrirlo recibe el armado. Los valores los trae [[CU-98 Publicar el tablero de indicadores]],
   que decide en cada lectura qué ve quien pregunta.

## Flujos alternativos

| Paso | Condición | Respuesta |
| --- | --- | --- |
| 3 | Un indicador no existe, es de otra área o está repetido | 422 `AP-CU240-02`, con los códigos; no se guarda nada |
| 3 | Ya tiene 30 tableros | 422 `AP-CU240-04` |
| 3 | Se repite la clave | El mismo tablero, sin crear otro |
| 4 | No existe, o no es suyo ni se comparte con su área | 404 `AP-CU240-01` |
| 4 | Es compartido y quiere cambiarlo o borrarlo | 403 `AP-CU240-05`; puede copiarlo |
| 3 | Cambió después de leerlo | 409 `AP-CU240-03`; el guardado no cambia |
| 4 | Perdió el permiso de un indicador que ya estaba | La tarjeta viene marcada sin permiso, sin valor |

## Postcondiciones

El tablero vuelve igual al reabrirlo. No guarda valores ni permisos.

## Contrato · `openapi/auditoria.yaml`

```ts
export const EntradaCU240 = z.object({
  nombre: z.string().min(1).max(60),
  granularidad: z.enum(['DIA','MES','ANIO']),
  tarjetas: z.array(z.object({
    codigo: z.string().max(40),
    forma: z.enum(['CIFRA','LINEA','BARRAS','TABLA']),
  }).strict()).min(1).max(24),
}).strict()
```

`GET /indicadores/disponibles` · `GET|POST /indicadores/tableros` ·
`GET|PUT|DELETE /indicadores/tableros/{tableroId}` · `POST /indicadores/tableros/{tableroId}/copias`

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `Tablero.Armado.copia()` | Quita lo que no puede ver quien copia; puro |
| Molécula | `TableroRepositorio` | Lee lo propio y lo compartido; escribe con la versión como condición |
| Organismo | `CU240ArmarTablero` | Comprueba qué puede ver, el tope y de quién es |
| Página | `RutasDeTableros` | Traduce y delega |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| — | — | un permiso de tablero de área |

## Interfaz

- **App:** sin pantalla.
- **Backoffice:** Tablero → Mis tableros.

## Restricciones aplicables

Ninguna regla nombrada propia.

## Evidencia que deja

`tablero` · `tarjeta_de_tablero`

## Criterios de aceptación

```gherkin
Dada una persona que ve el tablero financiero
Cuando guarda un tablero con dos indicadores de su área
Entonces al reabrirlo vuelve con el mismo nombre, orden y gráficos

Dada una persona que ve el tablero comercial
Cuando intenta guardar un indicador financiero
Entonces se rechaza con AP-CU240-02 y no se guarda nada

Dado un tablero de otra persona que no se comparte
Cuando alguien intenta verlo, cambiarlo, copiarlo o borrarlo
Entonces se rechaza con AP-CU240-01 y el tablero sigue igual

Dado un tablero que cambió después de leerlo
Cuando se guarda con la versión vieja
Entonces se rechaza con AP-CU240-03 y queda lo que ya estaba
```

## Ver también

[[CU-241 Compartir un tablero con un área]] · ADR-098
