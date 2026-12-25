---
tags:
  - caso-uso
  - modulo/14-publicidad-campanas
codigo: CU-144
criticidad: media
actores: [Operaciones, Socio comercial]
normas: [Política comercial interna, Regla 90.1.6 (uploads), Regla 95.3 (errores por campo), D12]
---

# CU-144 — Cargar el catálogo de un socio

> **Objetivo.** Que el catálogo inicial de un socio (decenas o cientos de productos) se cargue
> desde una planilla CSV o Excel con un ZIP de imágenes, con **validación por celda y vista previa
> antes de crear nada** (D12). Lo usa Operaciones durante el alta y el socio desde su portal.

## Actores y disparador

- **Actor principal:** un operador con `PUBLICIDAD_ANUNCIANTES`, o un usuario `ADMIN` o `VENTAS`
  del socio en `apps/portal-socios`.
- **Disparador:** «Importar catálogo» en la ficha del socio (backoffice) o en Productos (portal).

## Precondiciones

1. El [[socio_comercial]] está `POSTULADO` o `ACTIVO`.
2. La planilla sigue la plantilla (`descargarPlantillaDeCatalogo`) y tiene hasta 500 filas.

## Flujo principal

1. La persona descarga la plantilla en CSV o XLSX.
2. Sube la planilla y, si quiere, un ZIP con las imágenes (`cargarImportacionDeCatalogo`); los
   archivos van al almacén privado (ADR-034).
3. El servidor lee cada fila y valida cada celda: título obligatorio, precio cadena decimal mayor
   que cero con dos cifras, stock entero o vacío, entrega 1 a 30 días, categoría existente y activa
   ([[categoria_comercial]]), imagen presente en el ZIP con tipo real JPEG, PNG o WebP. Guarda una
   [[importacion_catalogo]] con una [[fila_importacion_catalogo]] por fila y sus errores por
   columna; las filas cuadran (R-PUB-14).
4. La persona ve la vista previa (`verImportacionDeCatalogo`) con los errores marcados en su celda,
   corrige la planilla y vuelve a subirla, o descarta (`descartarImportacionDeCatalogo`).
5. Con la importación `LISTA` (sin errores) la confirma (`confirmarImportacionDeCatalogo`): en una
   transacción, cada fila crea su [[pieza_creativa]] `EN_REVISION` y su [[publicacion_comercial]]
   `BORRADOR`, la fila pasa a `CREADA` y la importación a `CONFIRMADA`.
6. Operaciones modera las piezas (CU-112); el socio publica cada producto aprobado
   ([[CU-147 Gestionar los productos del socio]]).

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 2a | El archivo no es CSV ni XLSX, los encabezados no son los de la plantilla, o hay más de 500 filas | 422 `AP-CU144-01` |
| 2b | La planilla pasa de 2 MB o el ZIP de 50 MB | 413 |
| 2c | El socio está `SUSPENDIDO` o `DADO_DE_BAJA` | 422 `AP-CU144-04` |
| 3a | Una celda no valida (p. ej. precio `12,5`) | La fila queda `CON_ERROR` con `{columna: precio, codigo: FORMATO}`; la importación `CON_ERRORES` |
| 5a | Se confirma una importación con errores | 409 `AP-CU144-02` (R-PUB-14) |
| 5b | Se confirma o descarta una importación ya `CONFIRMADA` o `DESCARTADA` | 409 `AP-CU144-03` |
| 5c | Dos confirmaciones a la vez | Una crea; la otra recibe la misma respuesta (clave) o 409 `AP-CU144-03` |
| — | Un usuario `ATENCION` del socio | 403 |

## Postcondiciones

- Nada se publica sin confirmar y sin moderación. Las publicaciones creadas conservan el vínculo
  con su fila de origen.

## Contrato · `openapi/publicidad.yaml`

Publicidad 1.4.0: `descargarPlantillaDeCatalogo`, `cargarImportacionDeCatalogo` (multipart),
`verImportacionDeCatalogo`, `confirmarImportacionDeCatalogo`, `descartarImportacionDeCatalogo`
(`PORTAL_SOCIO` o `PUBLICIDAD_ANUNCIANTES`, y rol `ADMIN`/`VENTAS` en el socio).

```ts
export const FilaCU144 = z.object({
  titulo: z.string().min(3).max(120),
  texto: z.string().max(1000).optional(),
  precio: z.string().regex(/^\d+\.\d{2}$/),
  stock: z.string().regex(/^\d*$/),
  entregaEstimadaDias: z.string().regex(/^([1-9]|[12]\d|30)$/),
  categoria: z.string().regex(/^[A-Z][A-Z0-9_]{1,39}$/),
  imagen: z.string().max(200).optional(),
  vigenteHasta: z.string().regex(/^(\d{4}-\d{2}-\d{2})?$/),
}).strict()

export const ErroresCU144 = {
  PLANILLA_ILEGIBLE: 'AP-CU144-01',
  IMPORTACION_CON_ERRORES: 'AP-CU144-02',
  IMPORTACION_CERRADA: 'AP-CU144-03',
  SOCIO_NO_OPERABLE: 'AP-CU144-04',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `PLANILLA_ILEGIBLE` | No es CSV/XLSX, los encabezados no son los de la plantilla o pasa de 500 filas |
| `IMPORTACION_CON_ERRORES` | Se confirma con al menos una fila con error |
| `IMPORTACION_CERRADA` | La importación ya está confirmada o descartada |
| `SOCIO_NO_OPERABLE` | El socio no está postulado ni activo |

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `LectorDePlanilla` (CSV y XLSX) | Filas como texto, sin interpretar |
| Átomo | `ValidadorDeFila` | Errores por celda con códigos estables |
| Molécula | `ImportacionCatalogoRepositorio` | Guarda filas y transiciones con precondición |
| Organismo | `CU144CargarCatalogo` | Carga, vista previa, confirmación idempotente |
| Página | Backoffice y portal «Importar catálogo» | Vista previa con la celda marcada |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `publicidad.catalogo_importado` (outbox, con la cantidad creada) | Moderación de las piezas (CU-112) | `PUBLICIDAD_ANUNCIANTES` o `PORTAL_SOCIO` + rol `ADMIN`/`VENTAS` |

## Interfaz

- Tabla de vista previa con la celda con error resaltada (con ícono y texto, no solo color),
  filtro «solo con errores», contadores y botón «Confirmar» bloqueado mientras haya errores o
  mientras se envía.

## Restricciones aplicables

`R-PUB-14` (filas que cuadran, confirmar sin errores, estados terminales) · `R-PUB-04` (moderación
previa de la pieza).

## Evidencia que deja

[[importacion_catalogo]] · [[fila_importacion_catalogo]] · [[publicacion_comercial]] ·
[[pieza_creativa]].

## Criterios de aceptación

```gherkin
Dada una planilla de 3 filas válidas con sus imágenes en el ZIP
Cuando el socio la carga y la confirma
Entonces se crean 3 publicaciones BORRADOR con su pieza EN_REVISION y la importación queda CONFIRMADA

Dada una planilla con el precio "12,5" en la fila 2
Cuando el operador la carga
Entonces la fila 2 queda CON_ERROR con el error en la columna precio y la importación CON_ERRORES

Dada una importación CON_ERRORES
Cuando alguien intenta confirmarla
Entonces recibe 409 AP-CU144-02 y no se crea ninguna publicación
```

## Ver también

[[CU-143 Dar de alta un socio comercial con su expediente KYB]] ·
[[CU-147 Gestionar los productos del socio]]
