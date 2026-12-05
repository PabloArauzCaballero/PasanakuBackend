import { DestroyRef, Injectable, inject } from '@angular/core'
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

  /** Lo que la vista ya cargó: punto de partida de la regla de versión para cada conversación. */
  conocer(conversaciones: readonly { conversacionId: string; ultimaVersion: number }[]): void {
    for (const c of conversaciones) this.registro.conocer(c.conversacionId, c.ultimaVersion)
  }

  async recibir(evento: EventoDeConversacion): Promise<void> {
    const decision = this.registro.decidir(evento.conversacionId, evento.version)
    if (decision === 'DESCARTAR') return
    if (decision === 'APLICAR') {
      this.aplicar(evento)
      return
    }
    const desde = this.registro.local(evento.conversacionId)
    const r = await this.conversacion.eventosDesde(evento.conversacionId, desde)
    if (!r.ok) {
      this.resincronizar(evento.conversacionId)
      return
    }
    for (const e of [...r.valor.elementos, evento].sort((a, b) => a.version - b.version)) {
      if (this.registro.decidir(e.conversacionId, e.version) === 'APLICAR') this.aplicar(e)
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
