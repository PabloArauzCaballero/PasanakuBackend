/** Terminal node every flow ends in (validar_flujos.py: FIN). */
export const FIN = 'FIN'

/** A step of the flow: an HTTP operation of the contract or an asynchronous trigger (event, schedule). */
export type NodoDeFlujo = {
  id: string
  actor: string
  servicio: string
  operacion: string | null
  /** Id in the operations catalog (`/sistemas/operaciones/:id`); null for asynchronous steps. */
  operacionId: string | null
  disparador: 'evento' | 'programado' | 'sin-cablear' | null
  componente: string | null
  precondicion: string
  hallazgo: string | null
}

export type TipoDeArista = 'exito' | 'condicion' | 'error'

export type AristaDeFlujo = {
  de: string
  /** A step id or FIN. */
  a: string
  tipo: TipoDeArista
  etiqueta: string
  http: number | null
}

export type CasosPorNivel = { validos: number; limite: number; invalidos: number }

export type FlujoInfo = {
  id: string
  nombre: string
  objetivo: string
  dinero: boolean
  cus: string[]
  /** Stretches of the story that no code backs today (declared, never drawn as steps). */
  huecos: string[]
  hallazgos: string[]
  casos: CasosPorNivel
  nodos: NodoDeFlujo[]
  aristas: AristaDeFlujo[]
}
