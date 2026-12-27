import type { NombreDeIcono } from '@aportaya/ui/icono/icono'
import { aCadenaDelContrato } from '@aportaya/ui/campo-monto/campo-monto'
import type { EntradaEdicionDeProducto, EntradaProductoDelSocio, ProductoDelSocio } from 'clientes/angular/publicidad'
import type { AccionDeProducto } from '../../../nucleo/api-del-socio'
import type { Plano } from '../../../nucleo/plano'

export type Producto = Plano<ProductoDelSocio>
export type CampoDeProducto = 'titulo' | 'texto' | 'precio' | 'stock' | 'entregaEstimadaDias' | 'categoria' | 'imagen'
export const CAMPOS_DE_PRODUCTO: readonly CampoDeProducto[] = ['titulo', 'texto', 'precio', 'stock', 'entregaEstimadaDias', 'categoria', 'imagen']

/** Lo que la persona escribe, tal cual (cadenas): nada se convierte hasta enviar, y nada se pierde ante un error. */
export type Borrador = { titulo: string; texto: string; precio: string; stock: string; entregaEstimadaDias: string; categoria: string }

export type AccionPosible = { accion: AccionDeProducto; texto: string; icono: NombreDeIcono; destructiva: boolean; bloqueo?: string }

/** Los tipos de imagen que admite el contrato (AP-CU147-05) y su tope (413, 5 MB). */
export const TIPOS_DE_IMAGEN = ['image/jpeg', 'image/png', 'image/webp'] as const
export const TOPE_DE_IMAGEN = 5 * 1024 * 1024

/**
 * Las transiciones que el contrato admite desde cada estado (CU-147). Publicar exige la pieza APROBADA: el botón se
 * muestra con el motivo en vez de esconderse, para que la persona sepa qué espera. El servidor igual valida (409).
 */
export function accionesDe(p: Producto): AccionPosible[] {
  const retirar: AccionPosible = { accion: 'RETIRAR', texto: 'Retirar', icono: 'eliminar', destructiva: true }
  // Corregir un producto publicado lo pausa y lo manda otra vez a revisión: tampoco se reanuda hasta que lo aprueben.
  const bloqueo = p.estadoModeracion === 'APROBADA' ? undefined : p.estadoModeracion === 'RECHAZADA' ? 'Moderación lo rechazó: corregilo y volverá a revisión.' : 'Moderación todavía lo está revisando.'
  switch (p.estado) {
    case 'BORRADOR': {
      return [{ accion: 'PUBLICAR', texto: 'Publicar', icono: 'megafono', destructiva: false, bloqueo }, retirar]
    }
    case 'PUBLICADA': return [{ accion: 'PAUSAR', texto: 'Pausar', icono: 'pausa', destructiva: false }, retirar]
    case 'PAUSADA': return [{ accion: 'REANUDAR', texto: 'Reanudar', icono: 'reproducir', destructiva: false, bloqueo }, retirar]
    default: return []
  }
}

export const TEXTO_DE_EXITO: Readonly<Record<AccionDeProducto, string>> = {
  PUBLICAR: 'ya está a la venta en la tienda.',
  PAUSAR: 'quedó pausado: no se ve en la tienda hasta que lo reanudes.',
  REANUDAR: 'volvió a estar a la venta.',
  RETIRAR: 'quedó retirado de la tienda.',
}

export function borradorDe(p: Producto | null): Borrador {
  return {
    titulo: p?.titulo ?? '',
    texto: p?.texto ?? '',
    precio: p?.precio.monto ?? '',
    stock: p?.stock === null || p?.stock === undefined ? '' : String(p.stock),
    entregaEstimadaDias: p ? String(p.entregaEstimadaDias) : '3',
    categoria: p?.categoria ?? '',
  }
}

const ENTERO = /^\d{1,6}$/

/** Validación en el cliente (el servidor valida igual): cada falta, en su campo y dicha en positivo. */
export function faltasDe(b: Borrador): Partial<Record<CampoDeProducto, string>> {
  const faltas: Partial<Record<CampoDeProducto, string>> = {}
  if (b.titulo.trim().length < 3) faltas.titulo = 'Escribí un título de al menos 3 letras, por ejemplo «Juego de ollas de acero».'
  const precio = aCadenaDelContrato(b.precio)
  if (!b.precio.trim()) faltas.precio = 'Escribí el precio de venta.'
  else if (!precio || !/[1-9]/.test(precio)) faltas.precio = 'Escribí un precio mayor a cero, como 120,50.'
  if (b.stock.trim() && !ENTERO.test(b.stock.trim())) faltas.stock = 'Escribí un número entero, o dejalo vacío si no tiene límite.'
  const dias = b.entregaEstimadaDias.trim()
  if (!ENTERO.test(dias) || !/[1-9]/.test(dias)) faltas.entregaEstimadaDias = 'Escribí en cuántos días entregás, desde 1.'
  if (!b.categoria) faltas.categoria = 'Elegí la categoría en la que se muestra.'
  return faltas
}

/**
 * El ÚNICO campo que el borrador tiene fuera de los topes del contrato (`EntradaProductoDelSocio`: título ≤ 120,
 * descripción ≤ 1000, entrega 1..30) y que el cliente no frena. Sirve para devolver a su campo un 400 `AP-VAL-*`
 * del esquema, que llega sin `detalle.campo` (regla 95.3.2). Con cero o más de uno no se adivina: undefined.
 */
export function fueraDelContrato(b: Borrador): CampoDeProducto | undefined {
  const fuera: CampoDeProducto[] = []
  if (b.titulo.trim().length > 120) fuera.push('titulo')
  if (b.texto.trim().length > 1000) fuera.push('texto')
  const dias = b.entregaEstimadaDias.trim()
  if (ENTERO.test(dias) && Number(dias) > 30) fuera.push('entregaEstimadaDias')
  return fuera.length === 1 ? fuera[0] : undefined
}

export function errorDeImagen(archivo: File): string | undefined {
  if (!(TIPOS_DE_IMAGEN as readonly string[]).includes(archivo.type)) return 'La imagen tiene que ser JPEG, PNG o WebP.'
  if (archivo.size > TOPE_DE_IMAGEN) return 'La imagen pesa más de 5 MB. Elegí una más liviana.'
  return undefined
}

const stockDe = (s: string): number | null => (s.trim() ? Number(s.trim()) : null)

export function entradaDeAlta(b: Borrador): Plano<EntradaProductoDelSocio> {
  return {
    titulo: b.titulo.trim(),
    texto: b.texto.trim() || null,
    precio: aCadenaDelContrato(b.precio) ?? '',
    stock: stockDe(b.stock),
    entregaEstimadaDias: Number(b.entregaEstimadaDias.trim()),
    categoria: b.categoria,
  }
}

/** Solo lo que cambió respecto del producto leído: cambiar título o texto lo vuelve a mandar a moderación. */
export function cambiosDe(p: Producto, b: Borrador): Plano<EntradaEdicionDeProducto> {
  const alta = entradaDeAlta(b)
  const salida: Plano<EntradaEdicionDeProducto> = {}
  if (alta.titulo !== p.titulo) salida.titulo = alta.titulo
  if ((alta.texto ?? null) !== (p.texto ?? null)) salida.texto = alta.texto
  if (alta.precio !== p.precio.monto) salida.precio = alta.precio
  if ((alta.stock ?? null) !== (p.stock ?? null)) salida.stock = alta.stock
  if (alta.entregaEstimadaDias !== p.entregaEstimadaDias) salida.entregaEstimadaDias = alta.entregaEstimadaDias
  if (alta.categoria !== (p.categoria ?? '')) salida.categoria = alta.categoria
  return salida
}

/** ¿El cambio vuelve a pasar por moderación? (título, texto o imagen; el precio y el stock no). */
export const vuelveAModeracion = (c: Plano<EntradaEdicionDeProducto>, conImagen: boolean): boolean => conImagen || 'titulo' in c || 'texto' in c

export const SIN_CATEGORIA = 'Tu paquete no incluye esa categoría. Elegí otra o pedinos cambiar de paquete.'

/** AP-CU175-05 al cargar un producto: el tope, cuántos hay y qué hacer. Los números vienen del servidor, no se inventan. */
export function sinLugar(detalle: Record<string, unknown> | undefined): string {
  const { maximo, usados } = detalle ?? {}
  const tope = typeof maximo === 'number' && typeof usados === 'number' ? `Tu paquete admite hasta ${maximo} productos y ya tenés ${usados}.` : 'Tu paquete no admite más productos.'
  return `${tope} Retirá uno que ya no vendas o pedinos cambiar de paquete.`
}
