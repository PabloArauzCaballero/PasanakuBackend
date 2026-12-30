import { textoDeImporte, type Importe } from '../dominio/contrato-erp'

export type Extracto = { extractoId: string; moneda: string; desde: string; hasta: string; lineas: number; cargadoEn: string }
export type Sentido = 'INGRESO' | 'EGRESO'
export type Cruce = {
  saldoInicialSegunMayor: Importe
  saldoFinalSegunMayor: Importe
  lineas: { orden: number; fecha: string; descripcion: string; sentido: Sentido; importe: Importe; situacion: 'UNA' | 'AMBIGUA' | 'NINGUNA'; propuestas: { origen: keyof typeof ORIGENES; id: string; fecha: string; coincideReferencia: boolean }[] }[]
  movimientosSinLinea: { asientoId: string; fecha: string; sentido: Sentido; importe: Importe }[]
}
export type FilaDeCruce = { id: string; fecha: string; descripcion: string; sentido: string; importe: string; situacion: string; detalle: string }
export type FilaSinLinea = { id: string; fecha: string; sentido: string; importe: string }

const ORIGENES = { ASIENTO: 'Asiento', PAGO_A_PROVEEDOR: 'Pago a proveedor', COBRO: 'Cobro' }
const SITUACIONES = { UNA: 'Una coincidencia', AMBIGUA: 'Varias: revisar', NINGUNA: 'Sin coincidencia' }
const SENTIDOS = { INGRESO: 'Ingreso', EGRESO: 'Egreso' }

export const aFilaDeCruce = (l: Cruce['lineas'][number]): FilaDeCruce => ({
  id: String(l.orden),
  fecha: l.fecha,
  descripcion: l.descripcion,
  sentido: SENTIDOS[l.sentido],
  importe: textoDeImporte(l.importe),
  situacion: SITUACIONES[l.situacion],
  detalle: l.propuestas.map((p) => `${ORIGENES[p.origen]} del ${p.fecha}${p.coincideReferencia ? ' (misma referencia)' : ''}`).join(' · ') || '—',
})

export const aFilaSinLinea = (m: Cruce['movimientosSinLinea'][number]): FilaSinLinea => ({
  id: m.asientoId,
  fecha: m.fecha,
  sentido: SENTIDOS[m.sentido],
  importe: textoDeImporte(m.importe),
})
