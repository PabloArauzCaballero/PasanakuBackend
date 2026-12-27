---
tags:
  - caso-uso
  - modulo/13-contabilidad-erp
codigo: CU-212
criticidad: media
actores: [Contabilidad, Tesorería, Auditoría]
normas: [Código de Comercio]
---

# CU-212 — Guardar el archivo de una factura

> **Objetivo.** Que el papel que respalda una compra esté junto a su factura, sin que nadie lo pueda cambiar.

## Actores y disparador

- **Actor principal:** Contabilidad lo sube; Tesorería y Auditoría lo descargan.
- **Disparador:** llegó la factura del proveedor, en papel o en PDF.

## Precondiciones

1. La [[factura_proveedor]] está cargada y no está anulada.

## Flujo principal

1. Contabilidad sube el archivo: PDF, JPG o PNG de hasta 8 MB. El tipo se decide por su contenido, no por su nombre.
2. El archivo va al servidor de archivos, en la carpeta de esa factura (ADR-034). El nombre que traía no se guarda.
3. Queda una fila en [[archivo_de_factura]] con su huella, quién lo subió y cuándo (`R-CTB-58`).
4. Quien lo necesita lo descarga. Se comprueba que siga dando su huella y queda en la bitácora quién lo descargó.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 1a | No es PDF, JPG ni PNG, o pasa de 8 MB | Se rechaza y no se guarda |
| 1b | La factura ya tiene cinco archivos | Se rechaza |
| 1c | Es el mismo archivo que ya estaba | Queda uno solo |
| 1d | Se subió el que no era | Se sube el correcto: el equivocado no se borra |
| 2a | El servidor de archivos no contesta | Se avisa que se pruebe de nuevo y no queda ninguna fila |
| 4a | Lo guardado ya no da su huella | No se entrega |

## Postcondiciones

- El archivo no se cambia ni se borra, y se sabe quién lo subió y quién lo descargó.

## Contrato · `openapi/erp.yaml`

```ts
export const EntradaCU212 = z.object({
  archivo: z.instanceof(File), // multipart/form-data
}).strict() // + cabecera Idempotency-Key (UUID) obligatoria

export const SalidaCU212 = z.object({
  items: z.array(z.object({
    archivoId: z.string().uuid(),
    tipoContenido: z.enum(['application/pdf', 'image/jpeg', 'image/png']),
    tamanoBytes: z.number().int().positive(),
    subidoEn: z.string().datetime(),
  }).strict()).max(5),
}).strict()

export const ErroresCU212 = {
  SIN_FACTURA_O_ARCHIVO: 'AP-CU212-01',
  ARCHIVO_NO_ADMITIDO: 'AP-CU212-02',
  DEMASIADOS_ARCHIVOS: 'AP-CU212-03',
  ARCHIVO_ALTERADO: 'AP-CU212-04',
  ALMACEN_NO_DISPONIBLE: 'AP-CU212-05',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `SIN_FACTURA_O_ARCHIVO` | La factura no existe o está anulada, o el archivo no es de esa factura |
| `ARCHIVO_NO_ADMITIDO` | No es PDF, JPG ni PNG, está vacío o pasa de 8 MB |
| `DEMASIADOS_ARCHIVOS` | La factura ya tiene cinco |
| `ARCHIVO_ALTERADO` | Lo guardado ya no da la huella que se anotó al subirlo |
| `ALMACEN_NO_DISPONIBLE` | El servidor de archivos no contesta (`503`) |

Se listan y se suben en `/erp/facturas-de-proveedor/{facturaId}/archivos`, y se descargan en `…/archivos/{archivoId}`.

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Molécula | `ArchivosDeFacturaRepositorio` | Alta y lista de archivos |
| Molécula | `RegistroDeArchivosDeFactura` | Las transacciones cortas, sin el archivo en el medio |
| Organismo | `CU212ArchivoDeFactura` | Subir, comprobar la huella y entregar |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| — | — | Subir: `CONTABILIDAD_ERP_CUENTAS_POR_PAGAR`. Ver y descargar: ese, `CONTABILIDAD_ERP_PAGAR` o `CONTABILIDAD_ERP_REPORTES` |

`erp` entra al servidor de archivos con su propia cuenta, que sólo alcanza la carpeta `factura/` (ADR-034, regla 8).

## Interfaz

- **App:** No tiene pantalla: es gestión interna.
- **Backoffice:** «Archivos» en cada factura de Compras: la lista, la descarga y, con permiso, la subida.

## Restricciones aplicables

`R-CTB-58`

## Evidencia que deja

[[archivo_de_factura]] · [[bitacora_evento]]

## Criterios de aceptación

```gherkin
Dada una factura cargada
Cuando se sube su PDF y otra persona lo descarga
Entonces recibe los mismos bytes, con su huella, y queda dicho quién lo descargó

Dado un archivo que no es PDF, JPG ni PNG, o que pasa de 8 MB
Cuando se sube
Entonces el sistema devuelve ARCHIVO_NO_ADMITIDO y no guarda nada

Dada una factura con cinco archivos, o anulada
Cuando se sube otro
Entonces se rechaza antes de guardarlo

Dada una factura con cinco archivos
Cuando se repite el quinto
Entonces recibe la misma lista y no se guarda otra copia

Dada una factura que se anula mientras su archivo sube
Cuando se lo anota
Entonces se rechaza y no queda

Dado un archivo que ya no es el que se subió, o que es de otra factura
Cuando se pide
Entonces no se entrega ni deja rastro

Dado el almacén caído
Cuando se sube o se descarga
Entonces el sistema devuelve ALMACEN_NO_DISPONIBLE y no queda una fila que apunte a nada
```

## Ver también

[[CU-103 Registrar y pagar una factura de proveedor]] · [[CU-210 Anular un documento de compra o de cobro]]
