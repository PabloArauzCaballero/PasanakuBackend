import { modulosDelQr } from '@aportaya/ui/codigo-qr/modulos-del-qr'
import { textosEnlaces } from '../textos'

const t = textosEnlaces.qr

/** Los colores salen del tema en el momento de dibujar: el archivo no puede leer variables CSS cuando está suelto. */
export type ColoresDelQr = { tinta: string; papel: string; marca: string }

const ANCHO = 1000
const ALTO = 1280
const MARGEN = 60
/** ISO/IEC 18004: cuatro módulos en blanco alrededor. Sin ellos muchos lectores no encuentran el código. */
const ZONA_QUIETA = 4

const escapar = (s: string) => s.replace(/[&<>"']/g, (c) => `&#${c.charCodeAt(0)};`)

/**
 * El cartel con el QR de un enlace, como SVG suelto. Es a propósito distinto del QR de cobro, que va sin marco: banda de
 * color arriba («Abre una página») y leyenda abajo («No sirve para pagar»), así nadie lo confunde ni lo usa para cobrar.
 * Corrección de errores Q: aguanta el desgaste de un papel en la calle.
 */
export function dibujarQr(url: string, texto: string, colores: ColoresDelQr): string {
  const { lado, trazo } = modulosDelQr(url, 'Q', ZONA_QUIETA)
  const caja = ANCHO - MARGEN * 2
  const centrado = (y: number, tamano: number, color: string, contenido: string, extra = '') =>
    `<text x="${ANCHO / 2}" y="${y}" font-family="system-ui, sans-serif" font-size="${tamano}" text-anchor="middle" fill="${color}"${extra}>${escapar(contenido)}</text>`
  return [
    `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 ${ANCHO} ${ALTO}" width="${ANCHO}" height="${ALTO}">`,
    `<rect width="${ANCHO}" height="${ALTO}" rx="48" fill="${colores.marca}"/>`,
    `<rect x="24" y="150" width="${ANCHO - 48}" height="${ALTO - 174}" rx="32" fill="${colores.papel}"/>`,
    centrado(100, 56, colores.papel, texto.trim() || t.abre, ' font-weight="700"'),
    `<svg x="${MARGEN}" y="170" width="${caja}" height="${caja}" viewBox="0 0 ${lado} ${lado}" shape-rendering="crispEdges"><path d="${trazo}" fill="${colores.tinta}"/></svg>`,
    centrado(1120, 44, colores.tinta, t.noPaga, ' font-weight="700"'),
    centrado(1190, 32, colores.tinta, url.replace(/^https?:\/\//, '')),
    `</svg>`,
  ].join('')
}

export const comoDataUri = (svg: string) => `data:image/svg+xml;charset=utf-8,${encodeURIComponent(svg)}`

/** El SVG rasterizado a PNG en el navegador: nada sale de la máquina de quien lo descarga. */
export async function aPng(svg: string): Promise<Blob> {
  const imagen = new Image()
  imagen.src = comoDataUri(svg)
  await imagen.decode()
  const lienzo = document.createElement('canvas')
  lienzo.width = ANCHO
  lienzo.height = ALTO
  lienzo.getContext('2d')!.drawImage(imagen, 0, 0, ANCHO, ALTO)
  return new Promise((listo, falla) => lienzo.toBlob((b) => (b ? listo(b) : falla(new Error('png'))), 'image/png'))
}

export function descargar(contenido: Blob, nombre: string): void {
  const url = URL.createObjectURL(contenido)
  const enlace = document.createElement('a')
  enlace.href = url
  enlace.download = nombre
  enlace.click()
  URL.revokeObjectURL(url)
}
