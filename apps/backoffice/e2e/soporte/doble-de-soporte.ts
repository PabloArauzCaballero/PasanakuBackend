import type { Page, Route, WebSocketRoute } from '@playwright/test'

/**
 * **BACKEND SIMULADO, DECLARADO** (regla 65 y 80.3.10). Doble CON ESTADO de `/conversaciones/soporte/atencion` y del canal
 * `aportaya.chat.v1`, con la forma de `conversaciones.yaml` 0.3.0 y datos SINTÉTICOS. Prueba la interfaz y el cliente generado;
 * el servicio real se prueba en `servicios/conversaciones` (CU161AtenderTest, AtencionPermisoWebTest).
 */
const YO = { operadorId: '00000000-0000-4000-8000-0000000000e1', alias: 'Ana', soyYo: true }
const BETO = { operadorId: '00000000-0000-4000-8000-0000000000e2', alias: 'Beto', soyYo: false }
export const T1 = '00000000-0000-4000-8000-0000000000a1'
export const T2 = '00000000-0000-4000-8000-0000000000a2'
export const T3 = '00000000-0000-4000-8000-0000000000a3'
const dentroDe = (horas: number) => new Date(Date.now() + horas * 3_600_000).toISOString()

type Operador = typeof YO
type Ticket = Record<string, unknown> & { ticketId: string; estado: string; prioridad: string; version: number; ultimaSecuencia: number; operador?: Operador; asignadoAMi: boolean; vencido: boolean; proximoVencimientoEn?: string }
const ticket = (ticketId: string, asunto: string, p: Partial<Ticket>): Ticket => ({
  ticketId, codigo: `SOP-ABCD234${ticketId.slice(-1)}`, personaId: '00000000-0000-4000-8000-0000000000f1', categoria: 'PAGOS', asunto, prioridad: 'MEDIA', estado: 'ABIERTO', asignadoAMi: false,
  ultimaSecuencia: 1, version: 1, noLeidos: 1, abiertoEn: dentroDe(-3), ultimoMovimientoEn: dentroDe(-1), vencePrimeraRespuestaEn: dentroDe(2), venceResolucionEn: dentroDe(40), proximoVencimientoEn: dentroDe(2), vencido: false, cuentaSuspendida: false, ...p,
})
const mensaje = (secuencia: number, lado: 'PERSONA' | 'SOPORTE', texto: string, ticketId = T1) => ({ mensajeId: `00000000-0000-4000-8000-00000000b${ticketId.slice(-1)}${String(secuencia).padStart(2, '0')}`, ticketId, secuencia, lado, esMio: lado === 'SOPORTE', texto, enviadoEn: dentroDe(-1) })

const guardada = (id: string, titulo: string, categoria: string | undefined, texto: string, actualizadaPor: Operador) => ({ respuestaId: `00000000-0000-4000-8000-0000000000${id}`, titulo, categoria, texto, version: 1, actualizadaPor, actualizadaEn: dentroDe(-50) })

export function estadoInicial() {
  return {
    tickets: [
      ticket(T2, 'No reconozco un ingreso a mi cuenta desde otro teléfono', { categoria: 'SEGURIDAD', prioridad: 'URGENTE', vencido: true, proximoVencimientoEn: dentroDe(-0.6) }),
      ticket(T1, 'Pagué mi aporte y no aparece', { prioridad: 'ALTA', proximoVencimientoEn: dentroDe(0.7), referencia: { tipo: 'MOVIMIENTO', id: '00000000-0000-4000-8000-0000000000c1' }, referenciaVerificada: false }),
      ticket(T3, 'Consulta por la tienda', { categoria: 'TIENDA', estado: 'EN_ATENCION', operador: BETO, noLeidos: 0, prioridad: 'BAJA' }),
    ],
    mensajes: new Map<string, ReturnType<typeof mensaje>[]>([[T1, [mensaje(1, 'PERSONA', 'Hice el pago por QR ayer a la tarde. El banco me lo descontó pero acá sigue pendiente.')]]]),
    notas: [] as { notaId: string; texto: string; autor: Operador; esMia: boolean; creadaEn: string }[],
    historial: [{ version: 1, tipo: 'ABIERTO', porLaPersona: true, ocurridoEn: dentroDe(-3) }] as Record<string, unknown>[],
    escritos: [] as { ruta: string; cuerpo: unknown }[],
    listas: [] as string[],
    respuestas: [
      guardada('c1', 'Pago por QR que no aparece', 'PAGOS', 'Un pago por QR puede tardar hasta un día hábil en verse. Si ya pasó, mandanos una foto del comprobante por acá y lo revisamos.', BETO),
      guardada('c2', 'Cambio de número de teléfono', 'CUENTA', 'El número se cambia en Perfil › Mis datos. Te va a llegar un código al número nuevo.', YO),
    ],
    fallar: {} as Record<string, [number, string]>,
    socket: null as WebSocketRoute | null,
    primerMarco: '',
    urlDelSocket: '',
  }
}
/** El ticket que abre un reclamo de entrega (CU-162): el cliente ya contestó y el dinero sigue retenido. */
export const T4 = '00000000-0000-4000-8000-0000000000a4'
export function conReclamo(e: Estado): void {
  e.tickets.push(
    ticket(T4, 'Un negocio dice que ya te entregó tu compra', {
      proximoVencimientoEn: dentroDe(60), categoria: 'TIENDA', referencia: { tipo: 'COMPRA', id: '00000000-0000-4000-8000-0000000000c4' }, referenciaVerificada: true,
      reclamoDeEntrega: {
        reclamoId: '00000000-0000-4000-8000-0000000000d1', socioId: '00000000-0000-4000-8000-0000000000d2', monto: '150.00', moneda: 'BOB', estado: 'ESPERANDO_CLIENTE', venceRespuestaEn: dentroDe(60),
        motivo: 'Le entregué el pedido en la puerta de su casa el martes. Lo recibió, pero me dijo que no encontraba el código y después no contestó más.',
      },
    }),
  )
  e.mensajes.set(T4, [])
  // El historial y las notas del doble son de un ticket por vez.
  e.historial = [{ version: 1, tipo: 'ABIERTO', porLaPersona: false, ocurridoEn: dentroDe(-3) }]
  e.notas = []
}
export type Estado = ReturnType<typeof estadoInicial>

/** La persona escribe desde la app: el servidor guarda y avisa por el canal, sin contenido. */
export function escribeLaPersona(e: Estado, texto: string): void {
  const t = e.tickets.find((x) => x.ticketId === T1)!
  e.mensajes.get(T1)!.push(mensaje(++t.ultimaSecuencia, 'PERSONA', texto))
  t.version++
  avisar(e, t)
}
export const avisar = (e: Estado, t: Ticket) => e.socket?.send(JSON.stringify({ tipo: 'novedad_soporte', ticketId: t.ticketId, secuencia: t.ultimaSecuencia, version: t.version }))

const json = (r: Route, status: number, c: unknown) => r.fulfill({ status, contentType: 'application/json', body: JSON.stringify(c) })
const error = (r: Route, status: number, codigo: string) => json(r, status, { codigo, mensaje: 'mensaje del servidor (no se muestra)', trazaId: 'traza-e2e' })

export async function instalarDoble(page: Page, e: Estado = estadoInicial()): Promise<Estado> {
  await page.routeWebSocket(/\/api\/v1\/conversaciones\/tiempo-real/, (ws) => {
    e.socket = ws
    e.urlDelSocket = ws.url()
    ws.onMessage((m) => {
      if (e.primerMarco) return
      e.primerMarco = String(m)
      ws.send(JSON.stringify({ tipo: 'listo' }))
    })
  })
  await page.route(/\/api\/v1\/conversaciones\/soporte\/atencion\//, async (route) => {
    const req = route.request()
    const url = new URL(req.url())
    const ruta = url.pathname.replace(/^.*\/soporte\/atencion/, '')
    const metodo = req.method()
    const clave = `${metodo} ${ruta.replace(/[0-9a-f-]{36}/, ':id')}`
    const falla = e.fallar[clave]
    if (falla) {
      delete e.fallar[clave]
      return error(route, ...falla)
    }
    if (metodo !== 'GET') e.escritos.push({ ruta: clave, cuerpo: req.postDataJSON() })
    if (clave === 'POST /tiempo-real/boletos') return json(route, 201, { boleto: 'boleto-sintetico', venceEn: dentroDe(0.01), ruta: '/api/v1/conversaciones/tiempo-real', subprotocolo: 'aportaya.chat.v1' })
    if (clave === 'GET /operadores') return json(route, 200, { elementos: [YO, BETO] })
    if (clave === 'GET /tickets') {
      e.listas.push(url.search)
      const q = url.searchParams
      const elementos = e.tickets.filter(
        (t) =>
          (q.get('asignacion') === 'SIN_ASIGNAR' ? !t.operador : q.get('asignacion') === 'MIOS' ? t.asignadoAMi : true) &&
          (!q.get('prioridad') || t.prioridad === q.get('prioridad')) && (!q.get('categoria') || t['categoria'] === q.get('categoria')) && (q.get('soloVencidos') !== 'true' || t.vencido),
      )
      return json(route, 200, { elementos })
    }
    if (clave === 'GET /respuestas') return json(route, 200, { elementos: e.respuestas })
    if (clave === 'GET /respuestas/:id/versiones') {
      const r = e.respuestas.find((x) => ruta.includes(x.respuestaId))!
      const v = (version: number, texto: string, autor: Operador, horas: number) => ({ version, titulo: r.titulo, categoria: r.categoria, texto, activa: true, autor, ocurridoEn: dentroDe(horas) })
      return json(route, 200, { elementos: [v(2, r.texto, BETO, -50), v(1, 'Un pago por QR puede tardar en verse.', YO, -90)], hayMas: false })
    }
    if (clave === 'PUT /respuestas/:id') {
      const b = req.postDataJSON() as { titulo: string; texto: string; categoria?: string; version: number }
      const r = { ...guardada('c9', b.titulo, b.categoria, b.texto, YO), respuestaId: ruta.split('/').at(-1)!, version: b.version + 1 }
      e.respuestas = [...e.respuestas.filter((x) => x.respuestaId !== r.respuestaId), r]
      return json(route, 200, r)
    }
    if (clave === 'DELETE /respuestas/:id') {
      e.respuestas = e.respuestas.filter((x) => !ruta.endsWith(x.respuestaId))
      return route.fulfill({ status: 204 })
    }
    const id = /\/tickets\/([^/]+)/.exec(ruta)?.[1]
    const t = e.tickets.find((x) => x.ticketId === id)
    if (!t) return error(route, 404, 'AP-VAL-05')
    const cuerpo = metodo === 'GET' ? {} : ((req.postDataJSON() ?? {}) as Record<string, string>)
    const cambio = (tipo: string, p: Record<string, unknown> = {}) => {
      t.version++
      e.historial.unshift({ version: t.version, tipo, porLaPersona: false, actor: YO, ocurridoEn: new Date().toISOString(), ...p })
    }
    switch (clave) {
      case 'GET /tickets/:id':
        return json(route, 200, t)
      case 'GET /tickets/:id/mensajes': {
        const desde = Number(url.searchParams.get('despuesDeSecuencia') ?? 0)
        return json(route, 200, { elementos: (e.mensajes.get(t.ticketId) ?? []).filter((m) => m.secuencia > desde), hayAnteriores: false, hayPosteriores: false })
      }
      case 'GET /tickets/:id/notas':
        return json(route, 200, { elementos: e.notas })
      case 'GET /tickets/:id/historial':
        return json(route, 200, { elementos: e.historial })
      case 'POST /tickets/:id/toma':
        if (t.operador) return error(route, 409, 'AP-CU161-01')
        Object.assign(t, { operador: YO, asignadoAMi: true })
        cambio('TOMADO', { a: 'Ana' })
        t.estado = 'EN_ATENCION'
        return json(route, 200, t)
      case 'POST /tickets/:id/reclamo-de-entrega/resolucion':
        // Proponer no decide ni mueve nada: queda esperando a otra persona.
        t['propuestaDeResolucion'] = { resolucion: cuerpo['resolucion'], motivo: cuerpo['motivo'], esMia: true, propuestaEn: new Date().toISOString() }
        t.version++
        return json(route, 200, t)
      case 'POST /tickets/:id/reclamo-de-entrega/confirmacion':
        t['reclamoDeEntrega'] = { ...(t['reclamoDeEntrega'] as object), estado: 'RESUELTO', resolucion: cuerpo['resolucion'], terminadoEn: new Date().toISOString() }
        delete t['propuestaDeResolucion']
        cambio('ESTADO', { de: t.estado, a: 'RESUELTO' })
        t.estado = 'RESUELTO'
        delete t.proximoVencimientoEn
        return json(route, 200, t)
      case 'POST /tickets/:id/mensajes': {
        const m = mensaje(++t.ultimaSecuencia, 'SOPORTE', cuerpo['texto']!, t.ticketId)
        e.mensajes.get(t.ticketId)!.push(m)
        t.version++
        t['primeraRespuestaEn'] = new Date().toISOString()
        t.proximoVencimientoEn = t['venceResolucionEn'] as string
        return json(route, 201, m)
      }
      case 'POST /tickets/:id/notas': {
        const n = { notaId: `n${e.notas.length}`, texto: cuerpo['texto']!, autor: YO, esMia: true, creadaEn: new Date().toISOString() }
        e.notas.unshift(n)
        cambio('NOTA')
        return json(route, 201, n)
      }
      case 'POST /tickets/:id/prioridad':
      case 'PUT /tickets/:id/prioridad':
        cambio('PRIORIDAD', { de: t.prioridad, a: cuerpo['prioridad'], motivo: cuerpo['motivo'] })
        t.prioridad = cuerpo['prioridad']!
        return json(route, 200, t)
      case 'POST /tickets/:id/estado':
        // Igual que el servidor: resolver exige mensaje, y esperar también si lo último lo dijo la persona.
        if (!cuerpo['mensaje'] && (cuerpo['estado'] === 'RESUELTO' || (cuerpo['estado'] === 'ESPERANDO_PERSONA' && e.mensajes.get(t.ticketId)!.at(-1)?.lado !== 'SOPORTE'))) return error(route, 422, 'AP-CU160-02')
        cambio('ESTADO', { de: t.estado, a: cuerpo['estado'] })
        t.estado = cuerpo['estado']!
        if (cuerpo['mensaje']) e.mensajes.get(t.ticketId)!.push(mensaje(++t.ultimaSecuencia, 'SOPORTE', cuerpo['mensaje'], t.ticketId))
        delete t.proximoVencimientoEn
        return json(route, 200, t)
      case 'POST /tickets/:id/reasignacion':
        Object.assign(t, { operador: BETO, asignadoAMi: false })
        cambio('REASIGNADO', { de: 'Ana', a: 'Beto', motivo: cuerpo['motivo'] })
        return json(route, 200, t)
      default:
        return ruta.endsWith('/lectura') ? route.fulfill({ status: 204 }) : error(route, 404, 'AP-VAL-05')
    }
  })
  return e
}
