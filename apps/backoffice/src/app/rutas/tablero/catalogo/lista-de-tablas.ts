/**
 * Lo que hace falta para pedir una página de tablas, sin el cliente generado: el buscador global lo usa desde la primera
 * carga, y ese cliente pesa decenas de kB. Este archivo no importa nada con valor.
 */
export const BASE = '/indicadores/catalogo-de-datos'

/** Los filtros de la lista, tal como viven en la URL. Vacío es «todos». */
export type FiltrosDeLista = { q: string; esquema: string; tipo: string; estado: string; revision: string; sensibilidad: string }

export const SIN_FILTROS: FiltrosDeLista = { q: '', esquema: '', tipo: '', estado: '', revision: '', sensibilidad: '' }

/** La URL de una página: solo los filtros con valor, en orden fijo (la misma vista pide siempre la misma URL). */
export function urlDeTablas(gateway: string, f: FiltrosDeLista, pagina: number, limite: number): string {
  const params = new URLSearchParams()
  const q = f.q.trim()
  if (q) params.set('q', q.slice(0, 80))
  for (const clave of ['esquema', 'tipo', 'estado', 'revision', 'sensibilidad'] as const) {
    if (f[clave]) params.set(clave, f[clave])
  }
  params.set('pagina', String(Math.max(1, pagina)))
  params.set('limite', String(limite))
  return `${gateway}${BASE}/tablas?${params.toString()}`
}

/** Sin acentos ni mayúsculas: «Obligación» encuentra «obligacion_aporte». */
export function normalizar(valor: string): string {
  return valor
    .normalize('NFD')
    .replace(/[̀-ͯ]/g, '')
    .toLocaleLowerCase('es')
    .trim()
}
