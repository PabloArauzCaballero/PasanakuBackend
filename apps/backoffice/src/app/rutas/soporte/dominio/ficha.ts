import { Sesion } from '../../../nucleo/sesion'
import { HttpClient } from '@angular/common/http'
import { computed, inject, signal } from '@angular/core'
import { firstValueFrom, type Observable } from 'rxjs'
import { DefaultService } from 'clientes/angular/conversaciones/api/default.service'
import { EntradaConfirmacionDeEntregaDecisionEnum } from 'clientes/angular/conversaciones/model/entradaConfirmacionDeEntrega'
import { EntradaEstadoEstadoEnum } from 'clientes/angular/conversaciones/model/entradaEstado'
import { PrioridadDeTicket } from 'clientes/angular/conversaciones/model/prioridadDeTicket'
import { ResolucionDeEntrega } from 'clientes/angular/conversaciones/model/resolucionDeEntrega'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { GATEWAY } from '../../../nucleo/gateway'
import { FICHA_VIEJA, traducir, type Evento, type Mensaje, type Nota, type Prioridad, type Resolucion, type Ticket } from './cu161-tickets'

const LOTE = 50
const HISTORIAL = 20
export type DestinoDeEstado = 'EN_ATENCION' | 'ESPERANDO_PERSONA' | 'RESUELTO' | 'CERRADO'

/**
 * CU-161 · Un ticket abierto: ficha, hilo, notas e historial. El hilo se une por `secuencia` (un aviso repetido no duplica
 * un mensaje) y nunca se mezcla con las notas, que vienen de otra operación. Debe llamarse en contexto de inyección.
 */
export function fichaDeTicket(id: () => string) {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  const sesion = inject(Sesion)
  const api = new DefaultService(http, gateway)
  const ticket = signal<Ticket | null>(null)
  const mensajes = signal<readonly Mensaje[]>([])
  const hayAnteriores = signal(false)
  const notas = signal<readonly Nota[]>([])
  const historial = signal<readonly Evento[]>([])
  const masHistorial = signal<string | undefined>(undefined)
  const error = signal<ErrorTraducido | null>(null)
  const cargando = signal(true)
  let vuelta = 0
  /** Las lecturas de la ficha van en fila: dos a la vez podrían dejar en pantalla la más vieja. */
  let ultimaLectura: Promise<void> = Promise.resolve()
  let enFila: Promise<void> | null = null

  const unir = (nuevos: readonly Mensaje[]) =>
    mensajes.update((a) => [...new Map([...a, ...nuevos].map((m) => [m.secuencia, m])).values()].sort((x, y) => x.secuencia - y.secuencia))
  const ultima = () => mensajes().at(-1)?.secuencia ?? 0

  async function leido(): Promise<void> {
    const hasta = ultima()
    // Marcar leído es accesorio: si falla, el contador se corrige en la próxima lectura.
    if (hasta > 0 && sesion.puede('TICKET_ATENDER')) await firstValueFrom(api.marcarLeidoEnAtencion(id(), { hastaSecuencia: hasta })).catch(() => undefined)
  }

  function cargar(): Promise<void> {
    enFila = null
    return (ultimaLectura = cargarTodo())
  }

  async function cargarTodo(): Promise<void> {
    const yo = ++vuelta
    cargando.set(true)
    error.set(null)
    try {
      const [t, m, n, h] = await Promise.all([
        firstValueFrom(api.verTicketEnAtencion(id())),
        firstValueFrom(api.listarMensajesEnAtencion(id(), undefined, undefined, LOTE)),
        firstValueFrom(api.listarNotasDeTicket(id(), LOTE)),
        firstValueFrom(api.listarHistorialDeTicket(id(), HISTORIAL)),
      ])
      if (yo !== vuelta) return
      ticket.set(t)
      mensajes.set(m.elementos)
      hayAnteriores.set(m.hayAnteriores)
      notas.set(n.elementos)
      historial.set(h.elementos)
      masHistorial.set(h.proximoCursor)
      void leido()
    } catch (e) {
      if (yo === vuelta) error.set(traducir(e))
    } finally {
      if (yo === vuelta) cargando.set(false)
    }
  }

  /** Los pedidos que llegan mientras otra lectura está en curso se juntan en una sola, que empieza cuando esa termina. */
  function refrescar(): Promise<void> {
    if (enFila) return enFila
    const yo = vuelta
    const mia: Promise<void> = ultimaLectura.then(() => {
      if (enFila === mia) enFila = null
      return yo === vuelta && ticket() ? traerLoNuevo(yo) : undefined
    })
    enFila = mia
    return (ultimaLectura = mia)
  }

  /** Lo que cambió, sin volver a «cargando» ni perder lo escrito. Pide todas las páginas que falten del hilo. */
  async function traerLoNuevo(yo: number): Promise<void> {
    try {
      let quedan = true
      while (quedan) {
        const p = await firstValueFrom(api.listarMensajesEnAtencion(id(), undefined, ultima(), LOTE))
        if (yo !== vuelta) return
        unir(p.elementos)
        quedan = p.hayPosteriores && p.elementos.length > 0
      }
      const [t, n, h] = await Promise.all([
        firstValueFrom(api.verTicketEnAtencion(id())),
        firstValueFrom(api.listarNotasDeTicket(id(), LOTE)),
        firstValueFrom(api.listarHistorialDeTicket(id(), HISTORIAL)),
      ])
      if (yo !== vuelta) return
      ticket.set(t)
      notas.set(n.elementos)
      historial.set(h.elementos)
      masHistorial.set(h.proximoCursor)
      void leido()
    } catch (e) {
      // El ticket dejó de ser visible: no se sigue mostrando. Un corte de red, en cambio, no borra lo que se ve.
      const t = traducir(e)
      if (yo === vuelta && (t.estado === 403 || t.estado === 404)) error.set(t)
    }
  }

  /** Un acto sobre el ticket: con éxito trae lo nuevo; si la ficha estaba vieja, también. El error lo muestra quien llamó. */
  async function acto<T>(pedido: Observable<T>): Promise<T> {
    try {
      const r = await firstValueFrom(pedido)
      await refrescar()
      return r
    } catch (e) {
      const t = traducir(e)
      if (t.codigo && FICHA_VIEJA.has(t.codigo)) await refrescar()
      throw t
    }
  }

  return {
    ticket: ticket.asReadonly(),
    mensajes: mensajes.asReadonly(),
    hayAnteriores: hayAnteriores.asReadonly(),
    notas: notas.asReadonly(),
    historial: historial.asReadonly(),
    hayMasHistorial: computed(() => masHistorial() !== undefined),
    error: error.asReadonly(),
    cargando: cargando.asReadonly(),
    version: () => ticket()?.version ?? 0,
    cargar,
    refrescar,
    async anteriores(): Promise<void> {
      const p = await firstValueFrom(api.listarMensajesEnAtencion(id(), mensajes()[0]?.secuencia, undefined, LOTE))
      unir(p.elementos)
      hayAnteriores.set(p.hayAnteriores)
    },
    async masHistorial(): Promise<void> {
      const p = await firstValueFrom(api.listarHistorialDeTicket(id(), HISTORIAL, masHistorial()))
      historial.update((a) => [...a, ...p.elementos])
      masHistorial.set(p.proximoCursor)
    },
    /** Los bytes, con la sesión del operador: el almacén no es público (ADR-034). A mano porque el cliente generado solo acepta el binario y un rechazo, que es JSON, perdería su estado. */
    foto: (adjuntoId: string): Promise<Blob> => firstValueFrom(http.get(`${gateway}/conversaciones/soporte/atencion/tickets/${id()}/adjuntos/${adjuntoId}`, { responseType: 'blob' })),
    responder: (texto: string, idCliente: string) => acto(api.responderTicket(id(), { idCliente, texto })),
    anotar: (texto: string, idCliente: string) => acto(api.anotarTicket(id(), { idCliente, texto })),
    tomar: () => acto(api.tomarTicket(id())),
    reasignar: (operadorId: string, motivo: string) => acto(api.reasignarTicket(id(), { operadorId, motivo })),
    priorizar: (p: Prioridad, motivo: string) => acto(api.cambiarPrioridadDeTicket(id(), { prioridad: Object.values(PrioridadDeTicket).find((x) => x === p)!, motivo })),
    resolverReclamo: (r: Resolucion, motivo: string) => acto(api.resolverReclamoDeEntrega(id(), { resolucion: Object.values(ResolucionDeEntrega).find((x) => x === r)!, motivo })),
    confirmarReclamo: (decision: 'CONFIRMAR' | 'RECHAZAR', r: Resolucion, motivo: string, evidenciaMfa?: string) =>
      acto(api.confirmarResolucionDeEntrega(id(), { decision: Object.values(EntradaConfirmacionDeEntregaDecisionEnum).find((x) => x === decision)!, resolucion: Object.values(ResolucionDeEntrega).find((x) => x === r)!, ...(motivo ? { motivo } : {}), ...(evidenciaMfa ? { evidenciaMfa } : {}) })),
    cambiarEstado: (e: DestinoDeEstado, mensaje?: string) =>
      acto(api.cambiarEstadoDeTicket(id(), { estado: Object.values(EntradaEstadoEstadoEnum).find((x) => x === e)!, ...(mensaje ? { mensaje } : {}) })),
  }
}
export type Ficha = ReturnType<typeof fichaDeTicket>
