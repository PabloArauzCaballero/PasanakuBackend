import { aCadenaDelContrato } from '@aportaya/ui/campo-monto/campo-monto'
import type { EntradaDeAnuncio } from '../dominio/cu183-anuncios'

export const FALTA = 'Completá este dato.'

/** Lo escrito en el formulario, tal cual. */
export type Borrador = {
  cuenta: string; imagen: string; nombre: string; lugar: string | null; publico: string | null; desde: string; hasta: string; moneda: string
  total: string; diario: string; cobro: string | null; precio: string; tope: string
}

/** El día de La Paz (UTC-4, sin horario de verano): empieza a las 0 y el último termina al final. */
const empieza = (dia: string) => new Date(`${dia}T00:00:00-04:00`).toISOString()
const termina = (dia: string) => new Date(new Date(`${dia}T00:00:00-04:00`).getTime() + 86_400_000).toISOString()

/** Centavos como entero: comparar importes no pasa por un decimal de máquina. */
const centavos = (cadena: string) => BigInt(cadena.replace('.', ''))

export type Problemas = Partial<Record<keyof Borrador, string>>

/** Qué falta o no cierra, campo por campo. El servidor vuelve a validar todo. */
export function problemasDe(b: Borrador, hoy: string): Problemas {
  const p: Problemas = {}
  const obligatorios: (keyof Borrador)[] = ['cuenta', 'imagen', 'nombre', 'lugar', 'publico', 'desde', 'hasta', 'cobro', 'tope']
  for (const c of obligatorios) if (!b[c]?.trim()) p[c] = FALTA
  if (b.nombre.trim().length > 120) p.nombre = 'Usá hasta 120 letras.'
  if (b.hasta && b.hasta < hoy) p.hasta = 'Ese día ya pasó.'
  else if (b.desde && b.hasta && b.hasta < b.desde) p.hasta = 'Tiene que ser el mismo día o después del inicio.'
  const montos = { total: aCadenaDelContrato(b.total), diario: aCadenaDelContrato(b.diario), precio: aCadenaDelContrato(b.precio) }
  for (const c of ['total', 'diario', 'precio'] as const) if (!montos[c] || centavos(montos[c]!) <= 0n) p[c] = b[c].trim() ? 'Tiene que ser mayor a cero.' : FALTA
  if (!p.total && !p.diario && centavos(montos.diario!) > centavos(montos.total!)) p.diario = 'No puede ser más que el total.'
  if (!p.precio && b.cobro === 'POR_MIL_VISTAS' && centavos(montos.precio!) % 10n !== 0n) p.precio = 'Va de a 10 centavos: por ejemplo, 20,10.'
  if (!p.precio && !p.diario && b.cobro === 'POR_TOQUE' && centavos(montos.precio!) > centavos(montos.diario!)) p.precio = 'Un toque no puede costar más que lo que se gasta por día.'
  return p
}

export function armarEntrada(b: Borrador, hoy: string): EntradaDeAnuncio | null {
  if (Object.keys(problemasDe(b, hoy)).length) return null
  return {
    cuentaPublicitariaId: b.cuenta, piezaCreativaId: b.imagen, nombre: b.nombre.trim(),
    lugar: b.lugar as EntradaDeAnuncio['lugar'], publico: b.publico as EntradaDeAnuncio['publico'],
    fechaInicio: empieza(b.desde), fechaFin: termina(b.hasta), moneda: b.moneda as EntradaDeAnuncio['moneda'],
    presupuestoTotal: aCadenaDelContrato(b.total)!, presupuestoDiario: aCadenaDelContrato(b.diario)!,
    cobro: b.cobro as EntradaDeAnuncio['cobro'], precio: aCadenaDelContrato(b.precio)!, topePorPersonaDia: Number(b.tope),
  }
}

/** Hoy en La Paz, como lo escribe un campo de fecha. */
export const hoyEnLaPaz = (ahora = new Date()) => new Date(ahora.getTime() - 4 * 3_600_000).toISOString().slice(0, 10)
