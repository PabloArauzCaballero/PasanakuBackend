import type { Page, Route } from '@playwright/test'

/**
 * **BACKEND SIMULADO, DECLARADO** (regla 65 y 80.3.10). Doble CON ESTADO de `listarDenunciasDeMensajes` y
 * `resolverDenunciaDeMensaje` con la forma exacta de `conversaciones.yaml` y datos SINTÉTICOS. Prueba la interfaz y el
 * cliente generado, no el servicio: la integración real (L1 desplegado en TEST) queda en «No cubierto» del REPORTE.
 *
 * Tres niveles: **correcto** (listar, resolver procedente e improcedente), **límite** (la lista vacía, una segunda página por
 * cursor, resolver algo que otra persona ya resolvió → 409 `AP-CU158-03`) e **inválido** (`fallar`: 500 de la lista, 403 de resolver).
 */
export type Fallas = Partial<Record<'lista' | 'resolver', number>>

export const D1 = '00000000-0000-4000-8000-0000000000d1'
export const D2 = '00000000-0000-4000-8000-0000000000d2'
export const D3 = '00000000-0000-4000-8000-0000000000d3'

const msg = (n: number, texto: string, estado: string, lado = n % 2 ? 'CLIENTE' : 'SOCIO') => ({
  mensajeId: `00000000-0000-4000-8000-0000000000${n}1`, conversacionId: '00000000-0000-4000-8000-0000000000c1', secuencia: n, version: 1, lado, esMio: false,
  tipo: 'TEXTO', texto, estado, reacciones: [], enviadoEn: `2026-12-05T12:0${n}:00Z`,
})
const denuncia = (id: string, motivo: string, estado: string, texto: string, detalle?: string) => ({
  denuncia: { denunciaId: id, mensajeId: msg(2, texto, 'EN_REVISION').mensajeId, motivo, estado, creadaEn: '2026-12-05T13:00:00Z' },
  ...(detalle ? { detalle } : {}),
  mensaje: msg(2, texto, estado === 'PROCEDENTE' ? 'RETIRADO' : 'EN_REVISION'),
  contexto: [msg(1, 'Hola, ¿tienen disponible el producto?', 'VISIBLE'), msg(3, 'Respondeme por favor, es urgente', 'VISIBLE')],
})

export function estadoInicial() {
  return {
    denuncias: [
      denuncia(D1, 'SPAM', 'ABIERTA', 'Comprá ya, oferta sintética única', 'Me escribe todo el tiempo con la misma oferta'),
      denuncia(D2, 'ACOSO', 'ABIERTA', 'Contestá de una vez, mensaje sintético insistente'),
      denuncia(D3, 'FRAUDE', 'PROCEDENTE', 'Depositá antes de ver el producto, texto sintético'),
    ],
    resoluciones: [] as { denunciaId: string; cuerpo: { decision: string; motivo: string } }[],
    yaResueltas: new Set<string>(),
    pedidosDeLista: [] as string[],
    paginar: false,
  }
}
export type Estado = ReturnType<typeof estadoInicial>

const json = (route: Route, status: number, cuerpo: unknown) => route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(cuerpo) })
const error = (route: Route, status: number, codigo: string) => json(route, status, { codigo, mensaje: 'mensaje del servidor (no se muestra)', trazaId: 'traza-e2e' })

export async function instalarDoble(page: Page, fallas: Fallas = {}, estado: Estado = estadoInicial()): Promise<Estado> {
  await page.route(/\/api\/v1\/conversaciones\/denuncias/, async (route) => {
    const req = route.request()
    const url = new URL(req.url())
    const ruta = url.pathname.replace(/^.*\/api\/v1/, '')
    if (req.method() === 'GET' && ruta === '/conversaciones/denuncias') {
      estado.pedidosDeLista.push(url.search)
      if (fallas.lista) {
        const status = fallas.lista
        fallas.lista = undefined // el reintento funciona
        return error(route, status, 'AP-SISTEMA-01')
      }
      const pedido = url.searchParams.get('estado') ?? 'ABIERTA'
      const todas = estado.denuncias.filter((d) => d.denuncia.estado === pedido)
      if (estado.paginar && pedido === 'ABIERTA') {
        const segunda = url.searchParams.get('cursor') === 'pagina-2'
        return json(route, 200, segunda ? { elementos: todas.slice(1) } : { elementos: todas.slice(0, 1), proximoCursor: 'pagina-2' })
      }
      return json(route, 200, { elementos: todas })
    }
    const m = /^\/conversaciones\/denuncias\/([^/]+)\/resolucion$/.exec(ruta)
    if (req.method() === 'POST' && m) {
      if (fallas.resolver) return error(route, fallas.resolver, 'AP-SEG-403')
      const d = estado.denuncias.find((x) => x.denuncia.denunciaId === m[1])
      if (!d) return error(route, 404, 'AP-VAL-404')
      if (estado.yaResueltas.has(m[1]!) || d.denuncia.estado !== 'ABIERTA') return error(route, 409, 'AP-CU158-03')
      const cuerpo = req.postDataJSON() as { decision: string; motivo: string }
      estado.resoluciones.push({ denunciaId: m[1]!, cuerpo })
      d.denuncia.estado = cuerpo.decision
      d.denuncia['resueltaEn' as never] = '2026-12-05T14:00:00Z' as never
      return json(route, 200, d.denuncia)
    }
    return error(route, 404, 'AP-VAL-404')
  })
  return estado
}
