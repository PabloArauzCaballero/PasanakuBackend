import { EntradaCotizacionReferenciaTipoEnum } from 'clientes/angular/tarifas'

/**
 * Lo que el simulador sabe cotizar. `hecho` es el código del catálogo de hechos del tarifario, el mismo que cobran los
 * servicios; `referencia` es otra cosa: el tipo de operación a la que se ata la cotización. Confundirlos fue el defecto de la
 * condición 145. `operaciones-cotizables.spec.ts` compara cada hecho con el tarifario sembrado.
 */
export const OPERACIONES = [
  { hecho: 'ENTREGA_FONDO_ACREDITADA', referencia: EntradaCotizacionReferenciaTipoEnum.EntregaFondo, etiqueta: 'Cobrar mi turno', monto: 'Monto de la bolsa (Bs)' },
  { hecho: 'RECARGA_ACREDITADA', referencia: EntradaCotizacionReferenciaTipoEnum.OrdenRecarga, etiqueta: 'Cargar saldo', monto: 'Monto a cargar (Bs)' },
  { hecho: 'RETIRO_EJECUTADO', referencia: EntradaCotizacionReferenciaTipoEnum.OrdenRetiro, etiqueta: 'Retirar saldo', monto: 'Monto a retirar (Bs)' },
] as const

export type Operacion = (typeof OPERACIONES)[number]

/** `1500`, `1500,5` o `1500.50` → `1500.50`. Vacío si no es un importe positivo con hasta dos decimales. Sin `number` (regla 91.1.1). */
export function importeDe(escrito: string): string {
  const partes = /^0*(\d{1,12})(?:[.,](\d{1,2}))?$/.exec(escrito.trim())
  if (!partes) return ''
  const importe = `${partes[1]}.${(partes[2] ?? '').padEnd(2, '0')}`
  return /[1-9]/.test(importe) ? importe : ''
}
