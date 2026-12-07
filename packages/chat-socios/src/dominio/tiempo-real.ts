import { DestroyRef, Injectable, inject, untracked } from '@angular/core'
import { BandejaDatos } from './bandeja-datos'
import { ConversacionDatos } from './conversacion-datos'
import type { EventoDeConversacion } from './modelo'
import { SocketDeChat } from './socket-de-chat'
import { RegistroDeVersiones } from './versiones'

/**
 * Une el socket con los datos: cada evento pasa por la regla de versión (ADR-071) antes de tocar
 * la vista. Hueco → `listarEventosDeConversacion` desde la versión local; si el feed ya no lo tiene
 * (409 AP-CU153-02) o el servidor manda `resincronizar`, se relee todo por REST.
 */
@Injectable()
export class TiempoRealDeBandeja {
  private readonly socket = inject(SocketDeChat)
  private readonly bandeja = inject(BandejaDatos)
  private readonly conversacion = inject(ConversacionDatos)
  readonly registro = new RegistroDeVersiones()
  readonly estado = this.socket.estado

  constructor() {
    const sub = this.socket.avisos.subscribe((a) => {
      if (a.tipo === 'evento') void this.recibir(a.evento)
      else if (a.tipo === 'resincronizar') this.resincronizar(a.conversacionId)
      else if (a.tipo === 'sinAcceso') this.bandeja.recargar()
    })
    inject(DestroyRef).onDestroy(() => sub.unsubscribe())
  }

  iniciar(): void {
    this.socket.conectar(() => this.registro.paraReanudar())
  }

  detener(): void {
    this.socket.desconectar()
  }

  /**
   * Lo que la vista ya cargó: punto de partida de la regla de versión para cada conversación.
   * Una conversación que el registro no conoce se siembra con su `ultimaVersion`. Una ya conocida que la
   * relectura trae MÁS adelante que lo aplicado es un HUECO: si es la abierta, se piden los eventos desde la
   * versión local y se aplican en orden (si el feed falla o no alcanza, se relee el hilo); si no es la abierta,
   * no hay hilo que completar y la lista ya trae lo nuevo, así que solo se avanza la versión.
   * Nunca se sube la versión de la conversación abierta sin aplicar lo intermedio (hallazgo 1 de R0).
   */
  conocer(conversaciones: readonly { conversacionId: string; ultimaVersion: number }[]): void {
    const abierta = untracked(() => this.conversacion.conversacionId())
    for (const c of conversaciones) {
      const conocida = this.registro.conoce(c.conversacionId)
      if (conocida && c.conversacionId === abierta && c.ultimaVersion > this.registro.local(c.conversacionId)) void this.rellenar(c.conversacionId)
      else this.registro.conocer(c.conversacionId, c.ultimaVersion)
    }
  }

  async recibir(evento: EventoDeConversacion): Promise<void> {
    const decision = this.registro.decidir(evento.conversacionId, evento.version)
    if (decision === 'DESCARTAR') return
    if (decision === 'APLICAR') {
      this.aplicar(evento)
      return
    }
    await this.rellenar(evento.conversacionId, evento)
  }

  private readonly rellenando = new Set<string>()

  /**
   * Pide el hueco desde la versión local y aplica en orden con la misma regla (un evento ya aplicado se
   * descarta). Si el feed responde error (409 AP-CU153-02) se resincroniza; si el feed termina antes de la
   * `ultimaVersion` que declara, se relee el hilo del dueño de los datos y se avanza a esa versión.
   */
  private async rellenar(conversacionId: string, recibido?: EventoDeConversacion): Promise<void> {
    if (this.rellenando.has(conversacionId)) {
      if (recibido && this.registro.decidir(conversacionId, recibido.version) === 'APLICAR') this.aplicar(recibido)
      return
    }
    this.rellenando.add(conversacionId)
    try {
      const r = await this.conversacion.eventosDesde(conversacionId, this.registro.local(conversacionId))
      if (!r.ok) {
        this.resincronizar(conversacionId)
        return
      }
      for (const e of [...r.valor.elementos, ...(recibido ? [recibido] : [])].sort((a, b) => a.version - b.version)) {
        if (this.registro.decidir(e.conversacionId, e.version) === 'APLICAR') this.aplicar(e)
      }
      if (this.registro.local(conversacionId) < r.valor.ultimaVersion) {
        if (this.conversacion.conversacionId() === conversacionId) this.conversacion.recargar()
        this.registro.conocer(conversacionId, r.valor.ultimaVersion)
      }
    } finally {
      this.rellenando.delete(conversacionId)
    }
  }

  private aplicar(evento: EventoDeConversacion): void {
    this.registro.aplicado(evento.conversacionId, evento.version)
    this.conversacion.aplicar(evento)
    this.bandeja.alCambiar(evento)
  }

  private resincronizar(conversacionId: string): void {
    this.bandeja.recargar()
    if (this.conversacion.conversacionId() === conversacionId) this.conversacion.recargar()
  }
}
