import { httpResource } from '@angular/common/http'
import { inject, signal } from '@angular/core'
import type { EnvioFallido, ListaDeEnviosFallidos } from 'clientes/angular/auditoria'
import { formatearFecha } from '@aportaya/ui/fecha/fecha'
import { GATEWAY } from '../../../nucleo/gateway'

/** CU-191 · Los envíos que un servicio no pudo entregar a la cola, uno por uno. Nunca llega el contenido. */
export type FilaDeEnvio = { id: string; servicio: string; tipo: string; situacion: string; motivo: string; ocurrido: string; intentos: string }

export const filaDeEnvio = (e: EnvioFallido): FilaDeEnvio => ({
  id: e.eventoId,
  servicio: e.servicio,
  tipo: e.tipo,
  situacion: e.agotado ? 'Sin más intentos por ahora' : 'Reintentando',
  motivo: e.motivo,
  ocurrido: formatearFecha(e.ocurridoEn, false),
  intentos: e.intentos.toLocaleString('es-BO'),
})

/** `marcas` es la pila de páginas visitadas: la última dice desde dónde pedir. */
export function recursoEnviosFallidos() {
  const gateway = inject(GATEWAY)
  const marcas = signal<{ despuesDe: string; despuesDeId: string }[]>([])
  const recurso = httpResource<ListaDeEnviosFallidos>(() => ({ url: `${gateway}/plataforma/envios-fallidos`, params: marcas().at(-1) ?? {} }))
  return { recurso, marcas }
}
