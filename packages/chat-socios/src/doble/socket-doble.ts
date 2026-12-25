import type { FabricaDeSocket, SocketDelNavegador } from '../dominio/puertos'

/**
 * DOBLE DECLARADO de L2 (socket `aportaya.chat.v1`, protocolo/tiempo-real-v1.md) — regla 65.
 * Un socket en memoria: la prueba (o la página de prueba) decide cuándo abre, qué marcos llegan y
 * con qué código se cierra. Con `responderListo`, contesta `listo` al marco `autenticar` como el servidor.
 */
export class SocketDoble implements SocketDelNavegador {
  readonly enviados: Record<string, unknown>[] = []
  onopen: (() => void) | null = null
  onmessage: ((evento: { data: unknown }) => void) | null = null
  onclose: ((evento: { code: number }) => void) | null = null
  cerradoPorCliente: number | null = null

  constructor(
    readonly url: string,
    readonly subprotocolo: string,
    private readonly responderListo: boolean,
  ) {}

  send(datos: string): void {
    const marco = JSON.parse(datos) as Record<string, unknown>
    this.enviados.push(marco)
    if (this.responderListo && marco['tipo'] === 'autenticar') this.recibir({ tipo: 'listo', usuarioId: 'usuario-sintetico', servidor: 'aportaya.chat.v1' })
  }

  close(codigo = 1000): void {
    this.cerradoPorCliente = codigo
  }

  abrir(): void {
    this.onopen?.()
  }

  recibir(marco: Record<string, unknown>): void {
    this.onmessage?.({ data: JSON.stringify(marco) })
  }

  cerrar(codigo: number): void {
    this.onclose?.({ code: codigo })
  }
}

export interface FabricaDoble {
  readonly fabrica: FabricaDeSocket
  readonly sockets: SocketDoble[]
  ultimo(): SocketDoble
}

export function crearFabricaDoble(opciones: { abrirSolo?: boolean; responderListo?: boolean } = {}): FabricaDoble {
  const sockets: SocketDoble[] = []
  return {
    sockets,
    fabrica: (url, subprotocolo) => {
      const s = new SocketDoble(url, subprotocolo, opciones.responderListo ?? false)
      sockets.push(s)
      if (opciones.abrirSolo) queueMicrotask(() => s.abrir())
      return s
    },
    ultimo: () => {
      const s = sockets[sockets.length - 1]
      if (!s) throw new Error('El doble todavía no abrió ningún socket')
      return s
    },
  }
}
