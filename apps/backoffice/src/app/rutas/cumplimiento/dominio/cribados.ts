import { HttpClient } from '@angular/common/http'
import { inject } from '@angular/core'
import { firstValueFrom } from 'rxjs'
import type { ControlDePersonasVista, CribadoDePersonaEnBandeja, DetalleDeCribadoDePersona, EntradaResolucionDeCribadoDecisionEnum } from 'clientes/angular/cumplimiento'
import { GATEWAY } from '../../../nucleo/gateway'
import { contextoIdempotente } from '../../../nucleo/idempotencia.interceptor'
import { cargadorPorCursor } from '../../../nucleo/tabla/cursor'
import type { CargadorDePagina } from '../../../nucleo/tabla/tipos'
import { pedirPagina, type FormaDePagina } from './paginas'

const FORMA: FormaDePagina = { parametroFecha: 'despuesDeFecha', parametroId: 'despuesDeId', campoFecha: 'proximoDespuesDeFecha', campoId: 'proximoDespuesDeId', multiplesConComa: true }

/** Límites de `fundamento` en cumplimiento.yaml. */
export const MIN_FUNDAMENTO = 10
export const MAX_FUNDAMENTO = 1000

export type Decision = EntradaResolucionDeCribadoDecisionEnum

/** CU-06 · la bandeja (`listarCribadosDePersonas`). La situación es obligatoria: sin filtro, lo que está por resolver. */
export function cargadorDeCribados(): CargadorDePagina<CribadoDePersonaEnBandeja> {
  const url = `${inject(GATEWAY)}/cribados/personas`
  const pedir = cargadorPorCursor(pedirPagina<CribadoDePersonaEnBandeja>(inject(HttpClient), url, FORMA, ['situacion']))
  return (consulta) => pedir({ ...consulta, filtros: { situacion: 'POR_RESOLVER', ...consulta.filtros } })
}

/** Lo demás de la pantalla. Quién decide es la sesión: no viaja. La clave de idempotencia la gobierna el contenido. */
export function accionesDeCribados() {
  const http = inject(HttpClient)
  const base = `${inject(GATEWAY)}/cribados`
  const conClave = () => ({ context: contextoIdempotente() })
  const uno = (id: string) => encodeURIComponent(id)
  return {
    ver: (id: string) => firstValueFrom(http.get<DetalleDeCribadoDePersona>(`${base}/personas/${uno(id)}`)),
    control: () => firstValueFrom(http.get<ControlDePersonasVista>(`${base}/personas/control`)),
    resolver: (id: string, decision: Decision, fundamento: string) => firstValueFrom(http.post<unknown>(`${base}/${uno(id)}/resolucion`, { decision, fundamento }, conClave())),
    liberar: (id: string, fundamento: string) => firstValueFrom(http.post<unknown>(`${base}/${uno(id)}/liberacion-de-salidas`, { fundamento }, conClave())),
    proponer: (fundamento: string) => firstValueFrom(http.post<unknown>(`${base}/personas/control/propuesta`, { fundamento }, conClave())),
    aprobar: (fundamento: string) => firstValueFrom(http.post<unknown>(`${base}/personas/control/aprobacion`, { fundamento }, conClave())),
  }
}
