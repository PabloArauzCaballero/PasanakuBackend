import { HttpTestingController } from '@angular/common/http/testing'
import { configurar as base, GW } from '../publicidad/publicidad.apoyo'
import { FABRICA_DE_SOCKET, PROGRAMADOR, type SocketMinimo } from './dominio/avisos-de-soporte'
import type { Evento, Mensaje, Nota, Ticket } from './dominio/cu161-tickets'
import type { Respuesta } from './dominio/respuestas'

/** Datos SINTÉTICOS con la forma exacta de `conversaciones.yaml` 0.3.0. El backend es un doble declarado (regla 65). */
export const ID = '00000000-0000-4000-8000-0000000000a1'
export const A = `${GW}/conversaciones/soporte/atencion`
export const T = `${A}/tickets/${ID}`
export const YO = { operadorId: '00000000-0000-4000-8000-0000000000e1', alias: 'Ana', soyYo: true }
export const BETO = { operadorId: '00000000-0000-4000-8000-0000000000e2', alias: 'Beto', soyYo: false }

export const ticket = (p: Partial<Record<keyof Ticket, unknown>> = {}): Ticket =>
  ({
    ticketId: ID, codigo: 'SOP-ABCD2345', personaId: '00000000-0000-4000-8000-0000000000f1', categoria: 'PAGOS', asunto: 'No veo mi pago', prioridad: 'ALTA', estado: 'ABIERTO',
    asignadoAMi: false, ultimaSecuencia: 1, version: 1, noLeidos: 1, abiertoEn: '2026-12-21T13:00:00Z', ultimoMovimientoEn: '2026-12-21T13:00:00Z',
    vencePrimeraRespuestaEn: '2099-01-01T13:00:00Z', venceResolucionEn: '2099-01-02T13:00:00Z', proximoVencimientoEn: '2099-01-01T13:00:00Z', vencido: false, cuentaSuspendida: false, ...p,
  }) as Ticket
export const mio = (p: Partial<Record<keyof Ticket, unknown>> = {}) => ticket({ estado: 'EN_ATENCION', asignadoAMi: true, operador: YO, version: 2, ...p })
export const mensaje = (secuencia: number, lado: 'PERSONA' | 'SOPORTE', texto: string): Mensaje =>
  ({ mensajeId: `m-${secuencia}`, ticketId: ID, secuencia, lado, esMio: lado === 'SOPORTE', texto, enviadoEn: '2026-12-21T13:00:00Z' }) as Mensaje
export const nota = (texto: string): Nota => ({ notaId: `n-${texto}`, texto, autor: BETO, esMia: false, creadaEn: '2026-12-21T14:00:00Z' }) as Nota
export const respuesta = (p: Partial<Record<keyof Respuesta, unknown>> = {}): Respuesta =>
  ({ respuestaId: '00000000-0000-4000-8000-0000000000c1', titulo: 'Pago demorado', texto: 'Tu pago tarda hasta un día hábil.', categoria: 'PAGOS', version: 3, actualizadaPor: BETO, actualizadaEn: '2026-12-20T13:00:00Z', ...p }) as Respuesta
export const evento = (version: number, p: Record<string, unknown>): Evento => ({ version, tipo: 'ABIERTO', porLaPersona: true, ocurridoEn: '2026-12-21T13:00:00Z', ...p }) as Evento

export class SocketDePrueba implements SocketMinimo {
  static ultimo: SocketDePrueba | null = null
  enviados: string[] = []
  cierre: number | undefined
  onopen: (() => void) | null = null
  onmessage: ((e: { data: unknown }) => void) | null = null
  onclose: ((e: { code: number }) => void) | null = null
  constructor(readonly url: string, readonly subprotocolo: string) {
    SocketDePrueba.ultimo = this
  }
  send(d: string): void {
    this.enviados.push(d)
  }
  close(codigo?: number): void {
    this.cierre = codigo
  }
  marco(m: Record<string, unknown>): void {
    this.onmessage?.({ data: JSON.stringify(m) })
  }
}
export const esperas: { ms: number; f: () => void; cancelada: boolean }[] = []

export function configurar(permisos: string[] = ['TICKET_ATENDER'], extra: unknown[] = []): HttpTestingController {
  esperas.length = 0
  SocketDePrueba.ultimo = null
  return base(permisos, [
    { provide: FABRICA_DE_SOCKET, useValue: (url: string, sub: string) => new SocketDePrueba(url, sub) },
    {
      provide: PROGRAMADOR,
      useValue: {
        azar: () => 1,
        esperar: (ms: number, f: () => void) => {
          const e = { ms, f, cancelada: false }
          esperas.push(e)
          return () => void (e.cancelada = true)
        },
      },
    },
    ...extra,
  ])
}

/** Contesta las cuatro lecturas de la ficha. */
export function contestarFicha(http: HttpTestingController, t: Ticket, m: Mensaje[] = [mensaje(1, 'PERSONA', 'Pagué ayer y no aparece.')], n: Nota[] = [], h: Evento[] = [evento(1, {})]): void {
  http.expectOne((r) => r.method === 'GET' && r.url === T).flush(t)
  http.expectOne((r) => r.method === 'GET' && r.url === `${T}/mensajes`).flush({ elementos: m, hayAnteriores: false, hayPosteriores: false })
  http.expectOne((r) => r.method === 'GET' && r.url === `${T}/notas`).flush({ elementos: n })
  http.expectOne((r) => r.method === 'GET' && r.url === `${T}/historial`).flush({ elementos: h })
}
