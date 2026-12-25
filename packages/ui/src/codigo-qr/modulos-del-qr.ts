import { create } from 'qrcode'

/** El trazo SVG de los módulos oscuros de un QR y cuántos mide de lado. `margen`: módulos en blanco alrededor (ISO/IEC 18004 pide 4). */
export function modulosDelQr(contenido: string, nivel: 'M' | 'Q' = 'M', margen = 0): { lado: number; trazo: string } {
  const { size, data } = create(contenido, { errorCorrectionLevel: nivel }).modules
  let trazo = ''
  for (let y = 0; y < size; y += 1) for (let x = 0; x < size; x += 1) if (data[y * size + x]) trazo += `M${x + margen} ${y + margen}h1v1h-1z`
  return { lado: size + margen * 2, trazo }
}
