import { HttpClient } from '@angular/common/http'
import { Injectable, OnDestroy, inject, signal } from '@angular/core'
import { firstValueFrom, Subject } from 'rxjs'
import { respuestaDe } from './errores'
import type { BoletoDeTiempoReal, EventoDeConversacion } from './modelo'
import { FABRICA_DE_SOCKET, GATEWAY_DE_CHAT, ORIGEN_DEL_SOCKET, PROGRAMADOR, type SocketDelNavegador } from './puertos'

export const SUBPROTOCOLO = 'aportaya.chat.v1'

/**
 * Estados del autómata. `SIN_SESION`, `SIN_ACCESO` e `INCOMPATIBLE` son finales: reconectar no los arregla
 * (el primero pide volver a iniciar sesión; el segundo, volver a la bandeja por REST — cierre 4403;
 * el tercero, actualizar el portal — cierre 1002).
 */
export type EstadoDelSocket = 'DESCONECTADO' | 'PIDIENDO_BOLETO' | 'AUTENTICANDO' | 'EN_VIVO' | 'ESPERANDO_REINTENTO' | 'SIN_SESION' | 'SIN_ACCESO' | 'INCOMPATIBLE'

const FINALES: readonly EstadoDelSocket[] = ['SIN_SESION', 'SIN_ACCESO', 'INCOMPATIBLE']

/** Lo que el socket entrega hacia arriba. Los marcos `ack`/`error` de `enviar` no se usan: el envío va por REST (idempotente por idCliente). */
export type Aviso =
  | { readonly tipo: 'evento'; readonly evento: EventoDeConversacion }
  | { readonly tipo: 'resincronizar'; readonly conversacionId: string }
  | { readonly tipo: 'escribiendo'; readonly conversacionId: string }
  | { readonly tipo: 'sinAcceso' }

const MINIMO_MS = 500
const MAXIMO_MS = 30_000

/**
 * Autómata del socket del navegador (ADR-071, protocolo/tiempo-real-v1.md):
 * boleto por POST en cada intento (nunca el token en la URL), `autenticar` como primer marco
 * con `reanudar`, latido `ping`/`pong`, backoff exponencial con jitter de 0,5 s a 30 s.
 * No aplica eventos: los entrega; la deduplicación por (conversación, versión) es de quien los aplica.
 */
@Injectable()
export class SocketDeChat implements OnDestroy {
  private readonly http = inject(HttpClient)
  private readonly gateway = inject(GATEWAY_DE_CHAT)
  private readonly origen = inject(ORIGEN_DEL_SOCKET)
  private readonly fabrica = inject(FABRICA_DE_SOCKET)
  private readonly programador = inject(PROGRAMADOR)

  readonly estado = signal<EstadoDelSocket>('DESCONECTADO')
  /** Intentos fallidos seguidos; vuelve a 0 con `listo`. */
  readonly intentos = signal(0)
  readonly avisos = new Subject<Aviso>()

  private socket: SocketDelNavegador | null = null
  private cancelarEspera: (() => void) | null = null
  private quiereEstar = false
  private reanudar: () => { conversacionId: string; version: number }[] = () => []

  /** Abre el canal. `reanudar` se evalúa en CADA intento: así la reconexión pide lo que faltó durante el corte. */
  conectar(reanudar: () => { conversacionId: string; version: number }[]): void {
    this.reanudar = reanudar
    this.quiereEstar = true
    if (this.estado() === 'DESCONECTADO' || this.estado() === 'ESPERANDO_REINTENTO') void this.intentar()
  }

  desconectar(): void {
    this.quiereEstar = false
    this.cancelarEspera?.()
    this.cancelarEspera = null
    const s = this.socket
    this.socket = null
    if (s) {
      s.onclose = null
      s.close(1000)
    }
    if (!FINALES.includes(this.estado())) this.estado.set('DESCONECTADO')
  }

  ngOnDestroy(): void {
    this.desconectar()
    this.avisos.complete()
  }

  /** Espera que tocaría para el intento `n` (0, 1, 2…): base 0,5 s × 2ⁿ con tope 30 s, jitter entre la mitad y el total. */
  esperaPara(n: number): number {
    const base = Math.min(MAXIMO_MS, MINIMO_MS * 2 ** n)
    return Math.max(MINIMO_MS, Math.round(base / 2 + (base / 2) * this.programador.azar()))
  }

  private async intentar(): Promise<void> {
    this.cancelarEspera = null
    if (!this.quiereEstar) return
    this.estado.set('PIDIENDO_BOLETO')
    let boleto: BoletoDeTiempoReal
    try {
      boleto = await firstValueFrom(this.http.post<BoletoDeTiempoReal>(`${this.gateway}/conversaciones/tiempo-real/boletos`, {}))
    } catch (e) {
      const { estado } = respuestaDe(e)
      if (estado === 401 || estado === 403) {
        this.estado.set('SIN_SESION')
        this.quiereEstar = false
        return
      }
      this.programarReintento()
      return
    }
    if (!this.quiereEstar) return
    this.abrir(boleto)
  }

  private abrir(boleto: BoletoDeTiempoReal): void {
    const s = this.fabrica(`${this.origen}${boleto.ruta}`, SUBPROTOCOLO)
    this.socket = s
    this.estado.set('AUTENTICANDO')
    s.onopen = () => s.send(JSON.stringify({ tipo: 'autenticar', boleto: boleto.boleto, reanudar: this.reanudar().slice(0, 200) }))
    s.onmessage = (m) => this.recibir(s, m.data)
    s.onclose = (c) => this.cerrado(s, c.code)
  }

  private recibir(s: SocketDelNavegador, datos: unknown): void {
    if (typeof datos !== 'string') return
    let marco: { tipo?: unknown; [clave: string]: unknown }
    try {
      marco = JSON.parse(datos) as typeof marco
    } catch {
      return
    }
    switch (marco.tipo) {
      case 'listo':
        this.estado.set('EN_VIVO')
        this.intentos.set(0)
        return
      case 'ping':
        s.send(JSON.stringify({ tipo: 'pong', n: marco['n'] }))
        return
      case 'evento': {
        const { tipo: _tipo, ...evento } = marco
        void _tipo
        this.avisos.next({ tipo: 'evento', evento: evento as unknown as EventoDeConversacion })
        return
      }
      case 'resincronizar':
        this.avisos.next({ tipo: 'resincronizar', conversacionId: String(marco['conversacionId']) })
        return
      case 'escribiendo':
        this.avisos.next({ tipo: 'escribiendo', conversacionId: String(marco['conversacionId']) })
        return
      default:
        return
    }
  }

  private cerrado(s: SocketDelNavegador, codigo: number): void {
    if (this.socket !== s) return
    this.socket = null
    if (codigo === 1002) {
      this.estado.set('INCOMPATIBLE')
      this.quiereEstar = false
      return
    }
    // 4403: ya no tiene acceso a ninguna conversación del socket (p. ej. pasó a VENTAS). No reconecta sola:
    // quien la usa vuelve a pedir la bandeja por REST, que dirá «sin permiso» si corresponde.
    if (codigo === 4403) {
      this.estado.set('SIN_ACCESO')
      this.quiereEstar = false
      this.avisos.next({ tipo: 'sinAcceso' })
      return
    }
    if (!this.quiereEstar || codigo === 1000) {
      this.estado.set('DESCONECTADO')
      return
    }
    // 1001 (el servidor se va) y 4401 (boleto vencido o usado): de inmediato, con boleto nuevo.
    // Si ya venía fallando, pasa por el backoff como cualquier otro cierre.
    if ((codigo === 1001 || codigo === 4401) && this.intentos() === 0) {
      this.intentos.set(1)
      void this.intentar()
      return
    }
    this.programarReintento()
  }

  private programarReintento(): void {
    const n = this.intentos()
    this.intentos.set(n + 1)
    this.estado.set('ESPERANDO_REINTENTO')
    this.cancelarEspera = this.programador.esperar(this.esperaPara(n), () => void this.intentar())
  }
}
