import { HttpClient } from '@angular/common/http'
import { inject } from '@angular/core'
import { firstValueFrom } from 'rxjs'
import type { ControlDeOperaciones, FormularioDeOperacion } from 'clientes/angular/cumplimiento'
import { GATEWAY } from '../../../nucleo/gateway'
import { cargadorPorCursor } from '../../../nucleo/tabla/cursor'
import type { CargadorDePagina } from '../../../nucleo/tabla/tipos'
import { FORMA_H9, pedirPagina } from './paginas'

/** CU-41 y CU-42 · lo que Cumplimiento lee (`listarFormulariosDeOperacion`, `consultarControlDeOperaciones`). Solo lectura. */
export function cargadorDeFormularios(): CargadorDePagina<FormularioDeOperacion> {
  const url = `${inject(GATEWAY)}/uif/operaciones/formularios`
  return cargadorPorCursor(pedirPagina<FormularioDeOperacion>(inject(HttpClient), url, FORMA_H9, ['formularios', 'periodo', 'soloSinDeclaracion']))
}

export function cargadorDelControl(): () => Promise<ControlDeOperaciones> {
  const http = inject(HttpClient)
  const url = `${inject(GATEWAY)}/uif/operaciones/control`
  return () => firstValueFrom(http.get<ControlDeOperaciones>(url))
}

/** Los últimos `cuantos` meses de remisión, del más nuevo al más viejo, contados en La Paz. */
export function ultimosPeriodos(ahora: Date, cuantos = 12): string[] {
  const [anio = 0, mes = 1] = new Intl.DateTimeFormat('en-CA', { timeZone: 'America/La_Paz', year: 'numeric', month: '2-digit' }).format(ahora).split('-').map(Number)
  return Array.from({ length: cuantos }, (_, i) => {
    const indice = anio * 12 + (mes - 1) - i
    return `${Math.floor(indice / 12)}-${String((indice % 12) + 1).padStart(2, '0')}`
  })
}
