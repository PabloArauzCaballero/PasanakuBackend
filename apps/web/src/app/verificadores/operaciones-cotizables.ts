import { HechoSimulable } from 'clientes/angular/tarifas'

/**
 * Lo que un visitante puede simular. `hecho` es el código del catálogo de hechos del tarifario, el mismo que cobran los
 * servicios; `operaciones-cotizables.spec.ts` compara cada uno con el tarifario sembrado. Cobrar el turno se suma cuando tenga
 * su tarifa decidida (condición 147): la consulta pública todavía no lo acepta.
 */
export const OPERACIONES = [
  { hecho: HechoSimulable.RecargaAcreditada, etiqueta: 'Cargar saldo', monto: 'Monto a cargar (Bs)' },
  { hecho: HechoSimulable.RetiroEjecutado, etiqueta: 'Retirar saldo', monto: 'Monto a retirar (Bs)' },
] as const

export type Operacion = (typeof OPERACIONES)[number]

/** `1500`, `1500,5` o `1500.50` → `1500.50`. Vacío si no es un importe entre 0.01 y 999999.99, el tope de la consulta. Sin `number` (regla 91.1.1). */
export function importeDe(escrito: string): string {
  const partes = /^0*(\d{1,6})(?:[.,](\d{1,2}))?$/.exec(escrito.trim())
  if (!partes) return ''
  const importe = `${partes[1]}.${(partes[2] ?? '').padEnd(2, '0')}`
  return /[1-9]/.test(importe) ? importe : ''
}
