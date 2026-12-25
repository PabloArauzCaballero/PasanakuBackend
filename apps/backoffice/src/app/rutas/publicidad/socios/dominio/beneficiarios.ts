import type { CriterioDeBeneficiario, EntradaBeneficiario } from './tipos'

/** Una fila en edición: todo texto, como se escribe. */
export type FilaDeBeneficiario = { nombre: string; documento: string; criterio: CriterioDeBeneficiario; porcentaje: string; pep: boolean }
export type ErroresDeFila = Partial<Record<'nombre' | 'documento' | 'porcentaje', 'obligatorio' | 'documento' | 'repetido' | 'porcentaje'>>

const DOCUMENTO = /^[A-Za-z0-9-]{4,20}$/
const PORCENTAJE = /^\d{1,3}([.,]\d{1,2})?$/

export const filaVacia = (criterio: CriterioDeBeneficiario = 'PARTICIPACION'): FilaDeBeneficiario => ({ nombre: '', documento: '', criterio, porcentaje: '', pep: false })

/** Centésimas enteras: 33.33 × 3 no se compara en coma flotante (regla 91.1). `null` si no es un porcentaje. */
export function centesimas(texto: string): number | null {
  if (!PORCENTAJE.test(texto.trim())) return null
  const [entero, decimal = ''] = texto.trim().replace(',', '.').split('.')
  return Number(entero) * 100 + Number(decimal.padEnd(2, '0'))
}

/** La cascada del D.S. 4904, art. 17, antes de enviar; el servidor la vuelve a exigir (AP-CU143-14). */
export function revisar(filas: readonly FilaDeBeneficiario[], umbral: string): { filas: ErroresDeFila[]; suma: boolean; gerencia: boolean } {
  const minimo = centesimas(umbral) ?? 2000
  const documentos = filas.map((f) => f.documento.trim().toUpperCase())
  const errores = filas.map((f, i): ErroresDeFila => {
    const e: ErroresDeFila = {}
    if (f.nombre.trim().length < 2) e.nombre = 'obligatorio'
    if (!DOCUMENTO.test(f.documento.trim())) e.documento = 'documento'
    else if (documentos.indexOf(documentos[i]!) !== i) e.documento = 'repetido'
    const c = centesimas(f.porcentaje)
    if (f.criterio === 'PARTICIPACION' && (c === null || c < minimo || c > 10000)) e.porcentaje = 'porcentaje'
    return e
  })
  const suma = filas.reduce((n, f) => n + (f.criterio === 'PARTICIPACION' ? (centesimas(f.porcentaje) ?? 0) : 0), 0) > 10000
  const gerencia = filas.some((f) => f.criterio === 'ALTA_GERENCIA') && filas.some((f) => f.criterio !== 'ALTA_GERENCIA')
  return { filas: errores, suma, gerencia }
}

export const sinErrores = (r: ReturnType<typeof revisar>) => !r.suma && !r.gerencia && r.filas.every((e) => Object.keys(e).length === 0)

export function aEntrada(f: FilaDeBeneficiario): EntradaBeneficiario {
  const c = centesimas(f.porcentaje)
  return {
    nombre: f.nombre.trim(),
    documento: f.documento.trim(),
    criterio: f.criterio,
    expuestoPoliticamente: f.pep,
    ...(f.criterio === 'PARTICIPACION' && c !== null ? { porcentaje: `${Math.floor(c / 100)}.${String(c % 100).padStart(2, '0')}` } : {}),
  }
}
