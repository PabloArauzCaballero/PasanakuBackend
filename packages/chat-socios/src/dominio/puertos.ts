import { InjectionToken } from '@angular/core'

/**
 * Lo que el paquete necesita de quien lo monta (apps/portal-socios, Ola 2). Ninguno trae
 * credenciales: el JWT lo agrega el interceptor de la app que monta, nunca este paquete.
 */

/** Base del gateway, p. ej. `/api/v1`. */
export const GATEWAY_DE_CHAT = new InjectionToken<string>('GATEWAY_DE_CHAT', { factory: () => '/api/v1' })

/** El socio cuya bandeja se muestra. El ROL no se decide acá: lo resuelve el servidor (404 → sin permiso). */
export const SOCIO_DEL_PORTAL = new InjectionToken<string>('SOCIO_DEL_PORTAL')

/** Lo mínimo de un WebSocket del navegador que usa el autómata; permite un socket de prueba en las specs. */
export interface SocketDelNavegador {
  send(datos: string): void
  close(codigo?: number): void
  onopen: (() => void) | null
  onmessage: ((evento: { data: unknown }) => void) | null
  onclose: ((evento: { code: number }) => void) | null
}

export type FabricaDeSocket = (url: string, subprotocolo: string) => SocketDelNavegador

export const FABRICA_DE_SOCKET = new InjectionToken<FabricaDeSocket>('FABRICA_DE_SOCKET', {
  factory: () => (url, subprotocolo) => new WebSocket(url, subprotocolo) as unknown as SocketDelNavegador,
})

/** Relojes y azar inyectables: el backoff con jitter se prueba sin esperar. */
export interface Programador {
  esperar(ms: number, accion: () => void): () => void
  azar(): number
}

export const PROGRAMADOR = new InjectionToken<Programador>('PROGRAMADOR', {
  factory: () => ({
    esperar: (ms, accion) => {
      const id = setTimeout(accion, ms)
      return () => clearTimeout(id)
    },
    // Jitter del backoff: no es secreto, pero la casa no usa azar no criptográfico (verificar_seguridad.py, prohibición 6).
    azar: () => crypto.getRandomValues(new Uint32Array(1))[0]! / 2 ** 32,
  }),
})

/** Origen del socket (`wss://host`). Por omisión, el de la página. */
export const ORIGEN_DEL_SOCKET = new InjectionToken<string>('ORIGEN_DEL_SOCKET', {
  factory: () => (typeof location === 'undefined' ? 'ws://localhost' : `${location.protocol === 'https:' ? 'wss' : 'ws'}://${location.host}`),
})
