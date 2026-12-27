import type { ImportacionDeCatalogo } from 'clientes/angular/publicidad'
import type { Plano } from '../../../nucleo/plano'

export type Importacion = Plano<ImportacionDeCatalogo>
export type Fila = Importacion['filas'][number]
export type Columna = Fila['errores'][number]['columna']

/** Las columnas de la plantilla, en el ORDEN que exige el servidor (`PlanillaDeCatalogo.COLUMNAS`), con lo que se pide en cada una (CU-144). */
export const COLUMNAS: readonly { clave: Columna; titulo: string; pide: string; obligatoria: boolean }[] = [
  { clave: 'titulo', titulo: 'Título', pide: 'De 3 a 120 letras.', obligatoria: true },
  { clave: 'texto', titulo: 'Descripción', pide: 'Opcional.', obligatoria: false },
  { clave: 'precio', titulo: 'Precio', pide: 'En bolivianos, con dos decimales: 120.50.', obligatoria: true },
  { clave: 'stock', titulo: 'Stock', pide: 'Entero; vacío si no tiene límite.', obligatoria: false },
  { clave: 'entregaEstimadaDias', titulo: 'Entrega (días)', pide: 'Un número entero desde 1.', obligatoria: true },
  { clave: 'categoria', titulo: 'Categoría', pide: 'El código de una categoría activa, como HOGAR.', obligatoria: true },
  { clave: 'imagen', titulo: 'Imagen', pide: 'El nombre del archivo dentro del ZIP, como taza.jpg.', obligatoria: true },
  { clave: 'vigenteHasta', titulo: 'Vigente hasta', pide: 'Fecha AAAA-MM-DD, opcional.', obligatoria: false },
]

/**
 * El `mensaje` de cada error de celda es texto del servidor: no se muestra (95.2.3). La celda se explica por su
 * código y su columna, en lenguaje de la persona y con lo que tiene que hacer.
 */
const POR_CODIGO: Readonly<Record<string, string>> = {
  OBLIGATORIO: 'Falta este dato.',
  FUERA_DE_RANGO: 'El valor está fuera de lo permitido.',
  CATEGORIA_DESCONOCIDA: 'Esa categoría no existe o no está activa.',
  IMAGEN_FALTANTE: 'La imagen no está en el ZIP.',
  IMAGEN_NO_ADMITIDA: 'La imagen tiene que ser JPEG, PNG o WebP.',
  DUPLICADO: 'Repite otra fila de la planilla.',
}
const FORMATO_POR_COLUMNA: Partial<Record<Columna, string>> = {
  precio: 'Escribilo con dos decimales y sin separador de miles, como 1240.50.',
  stock: 'Tiene que ser un número entero.',
  entregaEstimadaDias: 'Tiene que ser un número entero de días.',
  vigenteHasta: 'Usá el formato AAAA-MM-DD.',
}

export function explicarCelda(e: Fila['errores'][number]): string {
  if (e.codigo === 'FUERA_DE_RANGO' && e.columna === 'titulo') return 'Escribí entre 3 y 120 letras.'
  if (e.codigo === 'FORMATO') return FORMATO_POR_COLUMNA[e.columna] ?? 'El formato no es válido.'
  return POR_CODIGO[e.codigo] ?? 'Revisá este dato.'
}

export const errorDe = (f: Fila, c: Columna) => f.errores.find((e) => e.columna === c)

/** Topes del contrato: planilla CSV/XLSX de hasta 2 MB, ZIP de imágenes de hasta 50 MB. */
export const TOPE_PLANILLA = 2 * 1024 * 1024
export const TOPE_ZIP = 50 * 1024 * 1024

export function errorDePlanilla(archivo: File | null): string | undefined {
  if (!archivo) return 'Elegí la planilla con tus productos.'
  if (!/\.(csv|xlsx)$/i.test(archivo.name)) return 'La planilla tiene que ser CSV o XLSX.'
  if (archivo.size > TOPE_PLANILLA) return 'La planilla pesa más de 2 MB. Partila en dos.'
  return undefined
}

export function errorDeZip(archivo: File | null): string | undefined {
  if (!archivo) return 'Elegí el ZIP con las imágenes: cada producto necesita la suya.'
  if (!/\.zip$/i.test(archivo.name)) return 'Las imágenes van en un archivo ZIP.'
  if (archivo.size > TOPE_ZIP) return 'El ZIP pesa más de 50 MB. Reducí las imágenes o partilo.'
  return undefined
}

/** Lo que pasó, dicho para una planilla: la codificación (AP-CU144-01) y lo que el paquete no admite (AP-CU175-05 y 06). Los números vienen del servidor. */
export function paraUnaPlanilla(e: { codigo?: string; mensaje: string; detalle?: Record<string, unknown> }): string {
  const { maximo, usados, pedidos, noIncluido, motivo } = e.detalle ?? {}
  if (e.codigo === 'AP-CU144-01' && motivo === 'CODIFICACION') return 'El CSV no está en UTF-8 y se perderían los acentos. Guardalo como «CSV UTF-8» o como libro de Excel (.xlsx) y volvé a subirlo.'
  if (e.codigo === 'AP-CU175-06') return noIncluido === 'IMPORTACION' ? 'Tu paquete no incluye cargar productos con una planilla. Cargalos de a uno o pedinos cambiar de paquete.' : 'La planilla usa una categoría que tu paquete no incluye. Cambiala o pedinos cambiar de paquete.'
  if (e.codigo !== 'AP-CU175-05') return e.mensaje
  const cuenta = [maximo, usados, pedidos].every((n) => typeof n === 'number') ? `La planilla trae ${pedidos} productos, tu paquete admite hasta ${maximo} y ya tenés ${usados}.` : 'La planilla trae más productos de los que admite tu paquete.'
  return `${cuenta} Sacá filas, retirá productos que ya no vendas o pedinos cambiar de paquete.`
}
