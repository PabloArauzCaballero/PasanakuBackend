import { HttpClient } from '@angular/common/http'
import { DestroyRef, InjectionToken, Injectable, inject, signal } from '@angular/core'
import { Subject, firstValueFrom } from 'rxjs'
import { DefaultService } from 'clientes/angular/conversaciones/api/default.service'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { GATEWAY } from '../../../nucleo/gateway'

/** Lo mínimo de un WebSocket que se usa; permite un doble en las pruebas. */
export interface SocketMinimo {
  send(datos: string): void
  close(codigo?: number): void
  onopen: (() => void) | null
  onmessage: ((e: { data: unknown }) => void) | null
  onclose: ((e: { code: number }) => void) | null
}
export const FABRICA_DE_SOCKET = new InjectionToken<(url: string, subprotocolo: string) => SocketMinimo>('soporte.socket', {
  factory: () => (url, sub) => new WebSocket(url, sub) as unknown as SocketMinimo,
})
/** El temporizador del reintento y el azar del jitter, inyectables. */
export const PROGRAMADOR = new InjectionToken<{ esperar(ms: number, f: () => void): () => void; azar(): number }>('soporte.programador', {
  factory: () => ({
    esperar: (ms, f) => {
      const id = setTimeout(f, ms)
      return () => clearTimeout(id)
    },
    azar: () => crypto.getRandomValues(new Uint32Array(1))[0]! / 2 ** 32,
  }),
})

export type Novedad = { ticketId: string; secuencia: number; version: number }
export type EstadoDelCanal = 'conectando' | 'en-vivo' | 'reintentando' | 'apagado'

const MINIMO_MS = 500
const MAXIMO_MS = 30_000
/** El servidor late cada 25 s: sin ningún marco en este tiempo, la conexión está medio muerta. */
const SILENCIO_MS = 60_000

/**
 * Los avisos de soporte (ADR-075 §3): un boleto nuevo por intento —nunca el token en la URL—, `autenticar` como primer
 * marco, `pong` a cada `ping` y reintento con espera creciente. **Solo avisa** que un ticket cambió: el contenido se pide
 * por REST. En cada `listo` emite `conectado`, también en el primero: lo que pasó entre la lectura REST y la conexión, o
 * durante un corte, no se repite, y quien mira tiene que volver a leer.
 */
@Injectable()
export class AvisosDeSoporte {
  private readonly api = new DefaultService(inject(HttpClient), inject(GATEWAY))
  private readonly fabrica = inject(FABRICA_DE_SOCKET)
  private readonly programador = inject(PROGRAMADOR)
  readonly estado = signal<EstadoDelCanal>('apagado')
  readonly novedades = new Subject<Novedad>()
  readonly conectado = new Subject<{ primera: boolean }>()
  private socket: SocketMinimo | null = null
  private cancelar: (() => void) | null = null
  private intentos = 0
  private yaConecto = false
  private activo = false

  constructor() {
    inject(DestroyRef).onDestroy(() => this.detener())
  }

  iniciar(): void {
    if (this.activo) return
    this.activo = true
    void this.intentar()
  }

  detener(): void {
    this.activo = false
    this.cancelar?.()
    this.cancelar = null
    const s = this.socket
    this.socket = null
    s?.close(1000)
    this.estado.set('apagado')
  }

  private async intentar(): Promise<void> {
    if (!this.activo) return
    this.estado.set(this.yaConecto || this.intentos > 0 ? 'reintentando' : 'conectando')
    try {
      const boleto = await firstValueFrom(this.api.emitirBoletoDeAtencion())
      if (this.activo) this.abrir(boleto.boleto, boleto.ruta, boleto.subprotocolo)
    } catch (e) {
      const estado = (e as ErrorTraducido).estado
      // Sin sesión o sin permiso, insistir no lo arregla: la próxima lectura REST lo va a decir.
      if (estado === 401 || estado === 403) this.detener()
      else this.reintentar()
    }
  }

  private abrir(boleto: string, ruta: string, subprotocolo: string): void {
    const origen = `${location.protocol === 'https:' ? 'wss' : 'ws'}://${location.host}`
    const s = this.fabrica(`${origen}${ruta}`, subprotocolo)
    this.socket = s
    s.onopen = () => s.send(JSON.stringify({ tipo: 'autenticar', boleto }))
    s.onmessage = (m) => this.recibir(s, m.data)
    s.onclose = () => {
      if (this.socket !== s) return
      this.socket = null
      this.reintentar()
    }
    this.vigilar(s)
  }

  private recibir(s: SocketMinimo, datos: unknown): void {
    this.vigilar(s)
    let marco: Record<string, unknown>
    try {
      marco = JSON.parse(String(datos)) as Record<string, unknown>
    } catch {
      return
    }
    if (marco['tipo'] === 'ping') s.send(JSON.stringify({ tipo: 'pong', n: marco['n'] }))
    else if (marco['tipo'] === 'listo') {
      this.estado.set('en-vivo')
      this.intentos = 0
      const primera = !this.yaConecto
      this.yaConecto = true
      this.conectado.next({ primera })
    } else if (marco['tipo'] === 'novedad_soporte') {
      this.novedades.next({ ticketId: String(marco['ticketId']), secuencia: Number(marco['secuencia']), version: Number(marco['version'] ?? 0) })
    }
  }

  private vigilar(s: SocketMinimo): void {
    this.cancelar?.()
    this.cancelar = this.programador.esperar(SILENCIO_MS, () => {
      if (this.socket !== s) return
      this.socket = null
      s.close(4000)
      this.reintentar()
    })
  }

  private reintentar(): void {
    if (!this.activo) return
    this.cancelar?.()
    this.estado.set('reintentando')
    const base = Math.min(MAXIMO_MS, MINIMO_MS * 2 ** this.intentos++)
    this.cancelar = this.programador.esperar(Math.round(base / 2 + (base / 2) * this.programador.azar()), () => void this.intentar())
  }
}
