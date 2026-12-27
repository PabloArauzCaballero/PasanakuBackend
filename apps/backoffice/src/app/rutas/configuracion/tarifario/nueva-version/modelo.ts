import type { TarifarioEnLista } from 'clientes/angular/tarifas/model/tarifarioEnLista'
import { textosNuevaVersion } from './textos'

const t = textosNuevaVersion.validacion

/** Fields of `EntradaPublicacion` (`tarifas.yaml`) the person types; `tarifarioBaseId` and `moneda` come from the base row. */
export type CampoNuevaVersion =
  | 'nombre'
  | 'tipoCambio'
  | 'diasPreaviso'
  | 'actaComite'
  | 'urlPublicacion'
  | 'hashDocumento'
  | 'canalAviso'
  | 'deltaIngresoEstimado'
  | 'usuariosImpactados'

export type BorradorNuevaVersion = Record<CampoNuevaVersion, string> & { permiteRescisionSinCosto: boolean }
export type ErroresNuevaVersion = Partial<Record<CampoNuevaVersion, string>>

export const TIPOS_DE_CAMBIO = ['INCREMENTO', 'REDUCCION', 'NUEVO_CONCEPTO', 'ELIMINACION'] as const
export type TipoDeCambio = (typeof TIPOS_DE_CAMBIO)[number]

/** Request body of `publicarTarifario`, exactly the contract's whitelist (additionalProperties: false). */
export type EntradaNuevaVersion = {
  tarifarioBaseId: string
  nombre: string
  tipoCambio: TipoDeCambio
  diasPreaviso: number
  actaComite: string
  urlPublicacion: string
  hashDocumento: string
  canalAviso: string
  permiteRescisionSinCosto: boolean
  deltaIngresoEstimado?: string
  moneda?: 'BOB' | 'USD'
  usuariosImpactados?: number
}

/** Response of `publicarTarifario` (`SalidaPublicacion`). */
export type SalidaNuevaVersion = {
  tarifarioNuevoId: string
  cambioId: string
  version: number
  estado: 'BORRADOR' | 'EN_PREAVISO' | 'VIGENTE'
  entraEnVigencia: string
  requierePreaviso: boolean
}

export const borradorVacio = (): BorradorNuevaVersion => ({
  nombre: '',
  tipoCambio: '',
  diasPreaviso: '30',
  actaComite: '',
  urlPublicacion: '',
  hashDocumento: '',
  canalAviso: '',
  deltaIngresoEstimado: '',
  usuariosImpactados: '',
  permiteRescisionSinCosto: false,
})

/** Mirrors `EntradaEnVigencia.exigePreaviso` on the server: only these types wait for the notice period. */
export const exigePreaviso = (tipo: string): boolean => tipo === 'INCREMENTO' || tipo === 'NUEVO_CONCEPTO'

const ENTERO = /^\d+$/
const DECIMAL = /^-?\d+\.\d{2}$/

function urlValida(texto: string): boolean {
  try {
    const url = new URL(texto)
    return url.protocol === 'https:' || url.protocol === 'http:'
  } catch {
    return false
  }
}

/** Client-side check of the contract limits; the server validates again and wins. */
export function validar(b: BorradorNuevaVersion): ErroresNuevaVersion {
  const e: ErroresNuevaVersion = {}
  const nombre = b.nombre.trim()
  if (!nombre) e.nombre = t.obligatorio
  else if (nombre.length > 120) e.nombre = t.largo(120)
  if (!(TIPOS_DE_CAMBIO as readonly string[]).includes(b.tipoCambio)) e.tipoCambio = t.elegirTipo
  if (exigePreaviso(b.tipoCambio)) {
    const dias = b.diasPreaviso.trim()
    if (!ENTERO.test(dias) || Number(dias) > 90) e.diasPreaviso = t.dias
  }
  const acta = b.actaComite.trim()
  if (!acta) e.actaComite = t.acta
  else if (acta.length > 60) e.actaComite = t.largo(60)
  if (!urlValida(b.urlPublicacion.trim())) e.urlPublicacion = t.url
  if (b.hashDocumento.trim().length !== 64) e.hashDocumento = t.hash
  const canal = b.canalAviso.trim()
  if (!canal) e.canalAviso = t.obligatorio
  else if (canal.length > 30) e.canalAviso = t.largo(30)
  const delta = b.deltaIngresoEstimado.trim()
  if (delta && !DECIMAL.test(delta)) e.deltaIngresoEstimado = t.delta
  const usuarios = b.usuariosImpactados.trim()
  if (usuarios && !ENTERO.test(usuarios)) e.usuariosImpactados = t.usuarios
  return e
}

/** Builds the body from a valid draft. The delta travels with the base currency (rule 91.1.2): never without currency. */
export function armarEntrada(base: TarifarioEnLista, b: BorradorNuevaVersion): EntradaNuevaVersion {
  const delta = b.deltaIngresoEstimado.trim()
  const usuarios = b.usuariosImpactados.trim()
  return {
    tarifarioBaseId: base.tarifarioId,
    nombre: b.nombre.trim(),
    tipoCambio: b.tipoCambio as TipoDeCambio,
    diasPreaviso: exigePreaviso(b.tipoCambio) ? Number(b.diasPreaviso.trim()) : 0,
    actaComite: b.actaComite.trim(),
    urlPublicacion: b.urlPublicacion.trim(),
    hashDocumento: b.hashDocumento.trim(),
    canalAviso: b.canalAviso.trim(),
    permiteRescisionSinCosto: b.permiteRescisionSinCosto,
    ...(delta ? { deltaIngresoEstimado: delta, moneda: base.monedaBase } : {}),
    ...(usuarios ? { usuariosImpactados: Number(usuarios) } : {}),
  }
}

/** Server codes that belong to one field (rule 95.3.2): `AP-VAL-01` is the `moneda` of the delta, `AP-CU34-03` the act, `AP-CU34-01` the notice period. */
export const CAMPO_DEL_CODIGO: Readonly<Record<string, CampoNuevaVersion>> = {
  'AP-VAL-01': 'deltaIngresoEstimado',
  'AP-CU34-03': 'actaComite',
  'AP-CU34-01': 'diasPreaviso',
}
