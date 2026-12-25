import { EstimacionDeAfectadosEstadoEnum, SituacionDelAviso, TipoDeDato, type AvisoALosAfectados, type EstimacionDeAfectados } from 'clientes/angular/cumplimiento'

/** Datos SINTÉTICOS (regla 97.6). */
export const INCIDENTE = 'ea000000-0000-4000-8000-000000000500'
export const LISTA = 'ea000000-0000-4000-8000-000000000510'
export const PERSONA = 'ea000000-0000-4000-8000-000000000501'
export const OTRA = 'ea000000-0000-4000-8000-000000000502'

export const aviso = (sobre: Partial<AvisoALosAfectados> = {}): AvisoALosAfectados => ({
  incidenteId: INCIDENTE, codigo: 'INC-20261225-A1B2C3', situacion: SituacionDelAviso.SinLista, declarados: 2, afectados: 0, avisados: 0, avisadosPorOtroMedio: 0, enCamino: 0, sinEntregar: 0, sePuedeCerrar: false, estimaciones: [], ...sobre,
})
export const lista = (laPuedeConfirmar = true) => ({ listaId: LISTA, cantidad: 2, datos: [TipoDeDato.Contacto, TipoDeDato.Contrasena], desde: '2026-12-20', cargadaPor: OTRA, cargadaEn: '2026-12-25T14:00:00Z', laPuedeConfirmar })
export const conFallidos = (): AvisoALosAfectados => aviso({ situacion: SituacionDelAviso.ConFallidos, declarados: 12, afectados: 10, avisados: 8, sinEntregar: 2, sePuedeCerrar: true })
export const cierre = (loPuedeConfirmar = true) => ({ cierreId: LISTA, declarados: 12, afectados: 10, avisados: 8, sinAvisar: 2, motivo: 'Dos no tienen canal ni responden', pedidoPor: OTRA, pedidoEn: '2026-12-26T14:00:00Z', loPuedeConfirmar })
export const estimacion = (estado: 'PEDIDA' | 'APLICADA' | 'DESCARTADA', sobre: Partial<EstimacionDeAfectados> = {}): EstimacionDeAfectados => ({ estimacionId: LISTA, anterior: 12, cantidad: 10, motivo: 'Dos eran cuentas de prueba', estado: estado as EstimacionDeAfectadosEstadoEnum, pedidaPor: OTRA, pedidaEn: '2026-12-26T14:00:00Z', laPuedeConfirmar: true, ...sobre })
