import { HttpErrorResponse, HttpResponse, type HttpInterceptorFn, type HttpRequest } from '@angular/common/http'
import { of, throwError, type Observable } from 'rxjs'
import type { Carpeta, Conversacion, Mensaje } from '../dominio/modelo'
import { MAXIMO_DE_CARPETAS } from '../dominio/modelo'
import { carpetasSinteticas, conversacionesSinteticas, mensajesSinteticos, uuid } from './datos-sinteticos'

/**
 * DOBLE DECLARADO de L1 (REST `conversaciones.yaml` 0.1.0) — regla 65. No es el servicio real:
 * sustituye la espera, no la integración. Escenarios en los tres niveles del contrato:
 *  - correcto: bandeja, 3 carpetas, mensajes de los seis tipos, mutaciones que responden 2xx.
 *  - límite:   la bandeja pagina de a 50 con `proximoCursor` (contrato `PaginaDeConversaciones`), `vacia` (bandeja y carpetas vacías), `tope` (30 carpetas: crear → 422 AP-CU155-02).
 *  - inválido: `ventas` (404 en bandeja y carpetas), `caida` (status 0, red caída), nombre repetido →
 *              409 AP-CU155-01, enviar en conversación bloqueada → 409 AP-CU152-01, y `fallas` para tirar
 *              la red (status 0) en una sola operación: leer mensajes, enviar o cambiar preferencias.
 */
export type Escenario = 'correcto' | 'vacia' | 'tope' | 'ventas' | 'caida'
/**
 * `leerBandeja` responde 503 a `listarBandejaDelSocio` (relectura que falla); `enviarPersisteYCae` GUARDA el
 * mensaje y después corta la respuesta (status 0): el caso «el servidor guardó y la respuesta se perdió».
 */
export type Falla = 'adjunto' | 'leerMensajes' | 'enviar' | 'enviarPersisteYCae' | 'preferencias' | 'leerBandeja'

export interface BackendDoble {
  readonly interceptor: HttpInterceptorFn
  readonly llamadas: string[]
  readonly carpetas: Carpeta[]
  readonly conversaciones: Conversacion[]
  readonly mensajes: Map<string, Mensaje[]>
  /** Operaciones que fallan con red caída mientras estén en el conjunto. */
  readonly fallas: Set<Falla>
}

const error = (status: number, codigo?: string): Observable<never> =>
  throwError(() => new HttpErrorResponse({ status, error: codigo ? { codigo, mensaje: codigo, trazaId: 'doble' } : null }))
const ok = <T>(body: T, status = 200): Observable<HttpResponse<T>> => of(new HttpResponse({ status, body }))

export function crearBackendDoble(escenario: Escenario = 'correcto'): BackendDoble {
  const carpetas = escenario === 'vacia' ? [] : carpetasSinteticas(escenario === 'tope' ? MAXIMO_DE_CARPETAS : 3)
  const conversaciones = escenario === 'vacia' ? [] : conversacionesSinteticas()
  const mensajes = new Map(conversaciones.map((c) => [c.conversacionId, mensajesSinteticos(c.conversacionId)]))
  const llamadas: string[] = []
  const fallas = new Set<Falla>()
  let siguiente = 100

  const responder = (req: HttpRequest<unknown>): Observable<HttpResponse<unknown>> => {
    const ruta = req.url.replace(/^.*\/conversaciones/, '')
    llamadas.push(`${req.method} ${ruta}${req.params.keys().length ? '?' + req.params.toString() : ''}`)
    if (escenario === 'caida') return error(0)
    if (escenario === 'ventas' && ruta.startsWith('/socios/')) return error(404)
    const cuerpo = (req.body ?? {}) as Record<string, unknown>

    if (ruta === '/tiempo-real/boletos') return ok({ boleto: 'b'.repeat(43), venceEn: new Date(Date.now() + 60_000).toISOString(), ruta: '/api/v1/conversaciones/tiempo-real', subprotocolo: 'aportaya.chat.v1' }, 201)

    let m = /^\/socios\/[^/]+\/carpetas(?:\/([^/]+))?$/.exec(ruta)
    if (m) {
      const id = m[1]
      const duplicada = (nombre: unknown, salvo?: string) => carpetas.some((c) => c.carpetaId !== salvo && c.nombre.toLowerCase() === String(nombre).trim().toLowerCase())
      if (req.method === 'GET') return ok([...carpetas])
      if (req.method === 'POST') {
        if (duplicada(cuerpo['nombre'])) return error(409, 'AP-CU155-01')
        if (carpetas.length >= MAXIMO_DE_CARPETAS) return error(422, 'AP-CU155-02')
        const nueva: Carpeta = { carpetaId: uuid('ca', ++siguiente), nombre: String(cuerpo['nombre']), orden: Number(cuerpo['orden']), noLeidas: 0 }
        carpetas.push(nueva)
        return ok(nueva, 201)
      }
      const carpeta = carpetas.find((c) => c.carpetaId === id)
      if (!carpeta) return error(404)
      if (req.method === 'PATCH') {
        if (duplicada(cuerpo['nombre'], id)) return error(409, 'AP-CU155-01')
        carpeta.nombre = String(cuerpo['nombre'] ?? carpeta.nombre)
        return ok({ ...carpeta })
      }
      carpetas.splice(carpetas.indexOf(carpeta), 1)
      for (const c of conversaciones) if (c.carpetaId === id) delete c.carpetaId
      return ok(null, 204)
    }

    if (/^\/socios\/[^/]+\/bandeja$/.test(ruta)) {
      if (fallas.has('leerBandeja')) return error(503)
      const filtro = req.params.get('carpeta')
      const solo = req.params.get('soloNoLeidas') === 'true'
      const todas = conversaciones.filter((c) => (filtro === null || (filtro === 'SIN_CARPETA' ? !c.carpetaId : c.carpetaId === filtro)) && (!solo || c.noLeidos > 0))
      // Contrato: `limite` 1..50 (por defecto 20) y `elementos maxItems: 50`; `proximoCursor` opaco mientras haya más.
      const limite = Math.min(50, Math.max(1, Number(req.params.get('limite') ?? 20) || 20))
      const desde = Number(req.params.get('cursor')?.replace(/^d/, '') ?? 0) || 0
      const elementos = todas.slice(desde, desde + limite)
      const siguiente = desde + limite
      return ok(siguiente < todas.length ? { elementos, proximoCursor: `d${siguiente}` } : { elementos })
    }

    m = /^\/([^/]+)(\/.*)?$/.exec(ruta)
    const conv = conversaciones.find((c) => c.conversacionId === m?.[1])
    if (!m || !conv) return error(404)
    const resto = m[2] ?? ''
    const lista = mensajes.get(conv.conversacionId) ?? []
    if (resto === '' && req.method === 'GET') return ok({ ...conv })
    if (resto === '/mensajes' && fallas.has(req.method === 'GET' ? 'leerMensajes' : 'enviar')) return error(0)
    if (resto === '/preferencias' && fallas.has('preferencias')) return error(0)
    if (resto === '/mensajes' && req.method === 'GET') return ok({ elementos: [...lista], hayAnteriores: false, hayPosteriores: false })
    if (resto === '/mensajes' && req.method === 'POST') {
      if (conv.bloqueadaPorMi || conv.bloqueadaPorElOtroLado) return error(409, 'AP-CU152-01')
      const repetido = lista.find((x) => x.idCliente === cuerpo['idCliente'])
      if (repetido) return ok(repetido, 200)
      const secuencia = conv.ultimaSecuencia + 1
      const nuevo: Mensaje = { mensajeId: uuid('ee', ++siguiente), conversacionId: conv.conversacionId, secuencia, version: conv.ultimaVersion + 1, idCliente: String(cuerpo['idCliente']), lado: 'SOCIO', esMio: true, tipo: cuerpo['tipo'] as Mensaje['tipo'], texto: cuerpo['texto'] as string | undefined, ubicacion: cuerpo['ubicacion'] as Mensaje['ubicacion'], estado: 'VISIBLE', reacciones: [], enviadoEn: new Date().toISOString() }
      conv.ultimaSecuencia = secuencia
      conv.ultimaVersion = nuevo.version
      lista.push(nuevo)
      if (fallas.has('enviarPersisteYCae')) return error(0)
      return ok(nuevo, 201)
    }
    if (resto === '/carpeta') {
      const destino = cuerpo['carpetaId'] as string | undefined
      if (destino && !carpetas.some((c) => c.carpetaId === destino)) return error(409, 'AP-CU155-03')
      if (destino) conv.carpetaId = destino
      else delete conv.carpetaId
      return ok(null, 204)
    }
    if (resto === '/bloqueo') {
      conv.bloqueadaPorMi = req.method === 'PUT'
      return ok({ ...conv })
    }
    if (resto === '/preferencias') {
      const actual = conv.silencio ?? { silencio: 'NINGUNO', vistoDesactivado: false }
      conv.silencio = { silencio: (cuerpo['silencio'] as typeof actual.silencio | undefined) ?? actual.silencio, vistoDesactivado: (cuerpo['vistoDesactivado'] as boolean | undefined) ?? actual.vistoDesactivado }
      return ok(conv.silencio)
    }
    if (resto === '/lectura') return ok({ conversacionId: conv.conversacionId, ultimaSecuenciaEntregada: conv.ultimaSecuencia, ultimaSecuenciaLeida: Number(cuerpo['hastaSecuencia']) })
    if (resto.startsWith('/adjuntos/') && fallas.has('adjunto')) return error(503, 'AP-CU152-07')
    if (/^\/adjuntos\/[^/]+\/contenido$/.test(resto)) return ok(new Blob(['<svg xmlns="http://www.w3.org/2000/svg" width="320" height="200"><rect width="320" height="200" fill="silver"/><path d="M40 170l70-80 50 55 40-35 80 60z" fill="gray"/></svg>'], { type: 'image/svg+xml' }))
    if (resto === '/eventos') {
      // Feed del doble: un MENSAJE_NUEVO por cada mensaje con versión posterior a `desdeVersion`.
      const desde = Number(req.params.get('desdeVersion') ?? 0)
      const elementos = lista.filter((x) => x.version > desde).map((x) => ({ conversacionId: conv.conversacionId, version: x.version, tipoEvento: 'MENSAJE_NUEVO' as const, mensajeId: x.mensajeId, mensaje: { ...x }, datos: {}, ocurridoEn: x.enviadoEn }))
      return ok({ elementos, ultimaVersion: conv.ultimaVersion })
    }
    const mr = /^\/mensajes\/([^/]+)\/(reaccion|borrado)$/.exec(resto)
    const mensaje = lista.find((x) => x.mensajeId === mr?.[1])
    if (!mr || !mensaje) return error(404)
    if (mr[2] === 'borrado') {
      if (cuerpo['alcance'] === 'PARA_MI') {
        lista.splice(lista.indexOf(mensaje), 1)
        return ok(null, 204)
      }
      if (!mensaje.esMio) return error(403, 'AP-CU157-02')
      mensaje.estado = 'BORRADO_PARA_TODOS'
      delete mensaje.texto
      return ok(null, 204)
    }
    const propias = mensaje.reacciones.filter((r) => !r.mia)
    if (req.method === 'PUT') propias.push({ reaccion: cuerpo['reaccion'] as Mensaje['reacciones'][number]['reaccion'], cantidad: 1, mia: true })
    mensaje.reacciones = propias
    return req.method === 'PUT' ? ok({ ...mensaje }) : ok(null, 204)
  }

  return { interceptor: (req) => responder(req), llamadas, carpetas, conversaciones, mensajes, fallas }
}
