import { HttpClient, HttpParams } from '@angular/common/http'
import { computed, inject, signal } from '@angular/core'
import type { EnvioFallido, PaginaDeEnviosFallidos } from 'clientes/angular/auditoria'
import { firstValueFrom } from 'rxjs'
import { formatearFecha } from '@aportaya/ui/fecha/fecha'
import { GATEWAY } from '../../../nucleo/gateway'

/** CU-191 · Los envíos que cada servicio no pudo entregar a la cola. Se le pregunta a cada uno: nunca llega el contenido. */
/** Una llamada escrita por servicio: así los gates de rutas comparan cada una contra su contrato. */
const llamadas = (http: HttpClient, gateway: string, o: { params: HttpParams }) => ({
  aportes: () => http.get<PaginaDeEnviosFallidos>(`${gateway}/envios-fallidos/aportes`, o),
  auditoria: () => http.get<PaginaDeEnviosFallidos>(`${gateway}/envios-fallidos/auditoria`, o),
  conversaciones: () => http.get<PaginaDeEnviosFallidos>(`${gateway}/envios-fallidos/conversaciones`, o),
  cumplimiento: () => http.get<PaginaDeEnviosFallidos>(`${gateway}/envios-fallidos/cumplimiento`, o),
  entregas: () => http.get<PaginaDeEnviosFallidos>(`${gateway}/envios-fallidos/entregas`, o),
  erp: () => http.get<PaginaDeEnviosFallidos>(`${gateway}/envios-fallidos/erp`, o),
  garantia: () => http.get<PaginaDeEnviosFallidos>(`${gateway}/envios-fallidos/garantia`, o),
  grupos: () => http.get<PaginaDeEnviosFallidos>(`${gateway}/envios-fallidos/grupos`, o),
  identidad: () => http.get<PaginaDeEnviosFallidos>(`${gateway}/envios-fallidos/identidad`, o),
  inversiones: () => http.get<PaginaDeEnviosFallidos>(`${gateway}/envios-fallidos/inversiones`, o),
  kyc: () => http.get<PaginaDeEnviosFallidos>(`${gateway}/envios-fallidos/kyc`, o),
  notificaciones: () => http.get<PaginaDeEnviosFallidos>(`${gateway}/envios-fallidos/notificaciones`, o),
  'nucleo-financiero': () => http.get<PaginaDeEnviosFallidos>(`${gateway}/envios-fallidos/nucleo-financiero`, o),
  organizador: () => http.get<PaginaDeEnviosFallidos>(`${gateway}/envios-fallidos/organizador`, o),
  publicidad: () => http.get<PaginaDeEnviosFallidos>(`${gateway}/envios-fallidos/publicidad`, o),
  tarifas: () => http.get<PaginaDeEnviosFallidos>(`${gateway}/envios-fallidos/tarifas`, o),
  transparencia: () => http.get<PaginaDeEnviosFallidos>(`${gateway}/envios-fallidos/transparencia`, o),
})
type Servicio = keyof ReturnType<typeof llamadas>
export const SERVICIOS_CON_ENVIOS: readonly Servicio[] = ['aportes', 'auditoria', 'conversaciones', 'cumplimiento', 'entregas', 'erp', 'garantia', 'grupos', 'identidad', 'inversiones', 'kyc', 'notificaciones', 'nucleo-financiero', 'organizador', 'publicidad', 'tarifas', 'transparencia']

export type FilaDeEnvio = { id: string; servicio: string; tipo: string; motivo: string; ocurrido: string; ocurridoIso: string; intentos: string }

export const filaDeEnvio = (servicio: string, e: EnvioFallido): FilaDeEnvio => ({
  id: e.eventoId,
  servicio,
  tipo: e.tipo,
  motivo: e.motivo,
  ocurrido: formatearFecha(e.ocurridoEn, false),
  ocurridoIso: e.ocurridoEn,
  intentos: e.intentos.toLocaleString('es-BO'),
})

type Pedido = { servicio: Servicio; despuesDe?: string }
type Respuesta = Pedido & { pagina: PaginaDeEnviosFallidos | null }

export function consultaDeEnvios() {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  const filas = signal<readonly FilaDeEnvio[]>([])
  const conMas = signal<readonly Pedido[]>([])
  const sinRespuesta = signal<readonly Pedido[]>([])
  const cargando = signal(true)
  /** Sube con cada recarga: lo que contesta tarde de una consulta anterior se descarta. */
  let consulta = 0

  const pedir = ({ servicio, despuesDe }: Pedido): Promise<Respuesta> =>
    firstValueFrom(llamadas(http, gateway, { params: despuesDe ? new HttpParams().set('despuesDe', despuesDe) : new HttpParams() })[servicio]()).then(
      (pagina) => ({ servicio, despuesDe, pagina }),
      () => ({ servicio, despuesDe, pagina: null }),
    )

  /** Pide las páginas indicadas y las suma a lo que ya hay; la que falla queda anotada para volver a pedirla. */
  async function traer(pedidos: readonly Pedido[]): Promise<void> {
    const vuelta = consulta
    cargando.set(true)
    const respuestas = await Promise.all(pedidos.map(pedir))
    if (vuelta !== consulta) return
    const nuevas = respuestas.flatMap((r) => r.pagina?.envios.map((e) => filaDeEnvio(r.servicio, e)) ?? [])
    filas.update((f) => [...f, ...nuevas].sort((a, b) => Date.parse(a.ocurridoIso) - Date.parse(b.ocurridoIso) || a.id.localeCompare(b.id)))
    const pedidosAhora = new Set(pedidos.map((p) => p.servicio))
    const siguen = respuestas.flatMap((r) => (r.pagina?.hayMas ? [{ servicio: r.servicio, despuesDe: r.pagina.envios.at(-1)?.eventoId }] : []))
    conMas.update((m) => [...m.filter((p) => !pedidosAhora.has(p.servicio)), ...siguen])
    sinRespuesta.update((s) => [...s.filter((p) => !pedidosAhora.has(p.servicio)), ...respuestas.filter((r) => !r.pagina).map((r) => ({ servicio: r.servicio, despuesDe: r.despuesDe }))])
    cargando.set(false)
  }

  function recargar(): void {
    consulta++
    filas.set([])
    conMas.set([])
    sinRespuesta.set([])
    void traer(SERVICIOS_CON_ENVIOS.map((servicio) => ({ servicio })))
  }

  recargar()
  return {
    filas,
    cargando,
    faltan: computed(() => sinRespuesta().map((p) => p.servicio)),
    /** Ningún servicio contestó: no es lo mismo que «no hay envíos fallidos». */
    nadieContesta: computed(() => !cargando() && sinRespuesta().length === SERVICIOS_CON_ENVIOS.length),
    hayMas: computed(() => conMas().length > 0),
    verMas: () => void traer(conMas()),
    reintentar: () => void traer(sinRespuesta()),
    recargar,
  }
}
