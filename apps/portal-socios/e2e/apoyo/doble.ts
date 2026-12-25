import { expect, type Page, type Route } from '@playwright/test'
import { carpetasSinteticas, conversacionesSinteticas, mensajesSinteticos } from '../../../../packages/chat-socios/src/doble/datos-sinteticos'
import { NO_IMPLEMENTADO } from '../../pruebas/doble/comunes'
import { billetera, movimientos, retiros } from '../../pruebas/doble/nucleo'
import { analitica, categorias, conRol, fotos, misSocios, perfil, productos, resenas, sucursales, sugerencias, usuarios, ventas } from '../../pruebas/doble/publicidad'

/**
 * El doble declarado del E2E «backend simulado» (regla 65). Fija, sobre el simulado de los contratos, las lecturas de
 * cada vista en uno de tres niveles: `datos` (respuesta válida), `vacio` (el borde: colección vacía o saldo cero) o
 * `error` (501 del contrato, como responde hoy el backend de la Ola 2). Lo que no está acá sigue al simulado
 * (`route.fallback()`). Los datos son los del doble de las pruebas de componente: sintéticos, sin personas reales.
 */
/** `extremo`: datos válidos en el borde del contrato (R0-637 H1–H3); la vista que no tiene uno propio usa `datos`. */
export type Nivel = 'datos' | 'vacio' | 'error' | 'extremo'
export type Rol = 'ADMIN' | 'VENTAS' | 'ATENCION'

const SOCIO = '[^/?]+'
const LECTURAS: { nombre: string; ruta: RegExp; datos: unknown; vacio: unknown; extremo?: unknown }[] = [
  { nombre: 'analitica', ruta: new RegExp(`/socios/${SOCIO}/analitica$`), datos: analitica.ok, vacio: analitica.vacio, extremo: analitica.conHuecos },
  { nombre: 'productos', ruta: new RegExp(`/socios/${SOCIO}/productos$`), datos: productos.ok, vacio: productos.vacio, extremo: productos.tituloLargo },
  { nombre: 'ventas', ruta: new RegExp(`/socios/${SOCIO}/ventas$`), datos: ventas.ok, vacio: ventas.vacio, extremo: ventas.tituloLargo },
  { nombre: 'sucursales', ruta: new RegExp(`/socios/${SOCIO}/sucursales$`), datos: sucursales.ok, vacio: sucursales.vacio },
  { nombre: 'fotos', ruta: new RegExp(`/socios/${SOCIO}/productos/[^/]+/fotos$`), datos: fotos.ok, vacio: fotos.ok, extremo: fotos.llena },
  { nombre: 'chats', ruta: new RegExp(`/conversaciones/socios/${SOCIO}/bandeja$`), datos: { elementos: conversacionesSinteticas() }, vacio: { elementos: [] } },
  { nombre: 'carpetas', ruta: new RegExp(`/conversaciones/socios/${SOCIO}/carpetas$`), datos: carpetasSinteticas(), vacio: [] },
  { nombre: 'mensajes', ruta: /\/conversaciones\/[^/]+\/mensajes$/, datos: { elementos: mensajesSinteticos(conversacionesSinteticas(1)[0]!.conversacionId) }, vacio: { elementos: [] } },
  { nombre: 'conversacion', ruta: /\/conversaciones\/[0-9a-f-]{36}$/, datos: conversacionesSinteticas(1)[0], vacio: conversacionesSinteticas(1)[0] },
  { nombre: 'resenas', ruta: new RegExp(`/socios/${SOCIO}/resenas$`), datos: resenas.ok, vacio: resenas.vacio },
  { nombre: 'sugerencias', ruta: new RegExp(`/socios/${SOCIO}/sugerencias$`), datos: sugerencias.ok, vacio: sugerencias.vacio },
  { nombre: 'perfil', ruta: new RegExp(`/socios/${SOCIO}/perfil$`), datos: perfil.ok, vacio: perfil.ok },
  { nombre: 'usuarios', ruta: new RegExp(`/socios/${SOCIO}/usuarios$`), datos: usuarios.ok, vacio: usuarios.vacio },
  { nombre: 'movimientos', ruta: new RegExp(`/billeteras-de-socio/${SOCIO}/movimientos$`), datos: movimientos.ok, vacio: movimientos.vacio, extremo: movimientos.llena },
  { nombre: 'retiros', ruta: new RegExp(`/billeteras-de-socio/${SOCIO}/retiros$`), datos: retiros.ok, vacio: retiros.vacio, extremo: retiros.llena },
  { nombre: 'billetera', ruta: new RegExp(`/billeteras-de-socio/${SOCIO}$`), datos: billetera.ok, vacio: billetera.cero },
  { nombre: 'categorias', ruta: /\/publicidad\/categorias$/, datos: categorias.ok, vacio: categorias.ok },
]

/** Un píxel PNG sintético: alcanza para que la miniatura cargue sin error de red. */
const PIXEL = Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==', 'base64')

export const json = (route: Route, cuerpo: unknown, status = 200) => route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(cuerpo) })

/** Vigila consola y red (regla 80.3.9): un error de consola o un 4xx/5xx que la prueba no esperaba la hace fallar. */
export class Vigia {
  readonly problemas: string[] = []
  private readonly esperados = new Set<number>()

  constructor(page: Page) {
    page.on('console', (m) => {
      if (m.type() !== 'error') return
      const t = m.text()
      const fallo = /Failed to load resource: the server responded with a status of (\d+)/.exec(t)
      if (fallo && this.esperados.has(Number(fallo[1]))) return
      this.problemas.push(`consola: ${t}`)
    })
    page.on('pageerror', (e) => this.problemas.push(`excepción: ${e.message}`))
    page.on('response', (r) => {
      if (r.url().includes('/api/v1/') && r.status() >= 400 && !this.esperados.has(r.status())) this.problemas.push(`red: ${r.status()} ${r.request().method()} ${new URL(r.url()).pathname}`)
    })
  }

  esperar(...estados: number[]): void {
    estados.forEach((e) => this.esperados.add(e))
  }

  verificar(): void {
    expect(this.problemas, this.problemas.join('\n')).toEqual([])
  }
}

/**
 * Sesión abierta (refresco por cookie respondido por el doble), un socio con el rol pedido, y las lecturas en el
 * nivel pedido. Devuelve el vigía de consola y red. Las escrituras las fija cada prueba con su propio `page.route`
 * (registradas después, tienen prioridad).
 */
export async function prepararPortal(page: Page, opciones: { rol?: Rol; nivel?: Nivel; dosSocios?: boolean } = {}): Promise<Vigia> {
  const { rol = 'ADMIN', nivel = 'datos' } = opciones
  const vigia = new Vigia(page)
  if (nivel === 'error') vigia.esperar(501)
  // El canal en vivo del chat (ADR-071): boleto de un uso, socket y «listo». No reenvía nada: es el doble.
  await page.routeWebSocket(/\/conversaciones\/tiempo-real$/, (ws) => ws.onMessage((m) => String(m).includes('autenticar') && ws.send(JSON.stringify({ tipo: 'listo', usuarioId: 'sintetico', servidor: 'aportaya.chat.v1' }))))
  await page.route('**/api/v1/**', async (route) => {
    const req = route.request()
    const ruta = new URL(req.url()).pathname
    if (req.method() === 'POST' && ruta.endsWith('/sesion/refrescar')) return json(route, { acceso: 'token-e2e-sintetico', rol: 'SOCIO', permisos: ['PORTAL_SOCIO'] })
    if (req.method() === 'GET' && ruta.endsWith('/socios/mios')) return json(route, opciones.dosSocios ? misSocios.dos : conRol(rol))
    if (req.method() === 'POST' && ruta.endsWith('/conversaciones/tiempo-real/boletos')) return json(route, { boleto: 'b'.repeat(43), venceEn: '2030-01-01T00:00:00Z', ruta: '/api/v1/conversaciones/tiempo-real', subprotocolo: 'aportaya.chat.v1' }, 201)
    if (req.method() === 'POST' && ruta.endsWith('/lectura')) return json(route, { hastaSecuencia: 7 })
    if (req.method() === 'GET' && /\/fotos\/[^/]+\/contenido$/.test(ruta)) return route.fulfill({ status: 200, contentType: 'image/png', body: PIXEL })
    if (req.method() === 'GET' && /\/adjuntos\/[^/]+$/.test(ruta)) return json(route, { url: `data:image/png;base64,${PIXEL.toString('base64')}` })
    const lectura = req.method() === 'GET' ? LECTURAS.find((l) => l.ruta.test(ruta)) : undefined
    if (!lectura) return route.fallback()
    // Las cuentas, el perfil y las categorías no tienen «vacío» propio: en ese nivel se sirven con datos.
    if (nivel === 'error' && lectura.nombre !== 'categorias') return json(route, NO_IMPLEMENTADO, 501)
    return json(route, nivel === 'vacio' ? lectura.vacio : nivel === 'extremo' ? (lectura.extremo ?? lectura.datos) : lectura.datos)
  })
  return vigia
}

/**
 * Espera el reposo: que no quede NINGUNA animación finita, tampoco las que empiezan cuando termina otra o al llegar los
 * datos. Esperar solo las que ya habían empezado dejaba a axe midiendo colores a medio aparecer (P2 de R4). Sin pausas
 * fijas: dos cuadros seguidos sin animaciones.
 */
export async function esperarAnimaciones(page: Page): Promise<void> {
  await page.evaluate(async () => {
    const finitas = () => document.getAnimations().filter((a) => a.playState !== 'finished' && a.effect?.getTiming().iterations !== Infinity)
    const cuadro = () => new Promise((listo) => requestAnimationFrame(listo))
    for (let quietos = 0; quietos < 2; ) {
      const vivas = finitas()
      await Promise.all(vivas.map((a) => a.finished.catch(() => undefined)))
      await cuadro()
      quietos = vivas.length || finitas().length ? 0 : quietos + 1
    }
  })
}

/** Espera a que la vista termine de cargar (sin esqueletos a la vista) y quede quieta. */
export async function esperarVista(page: Page, titulo: string): Promise<void> {
  await expect(page.getByRole('heading', { level: 1, name: titulo })).toBeVisible()
  await expect(page.locator('ap-esqueleto')).toHaveCount(0)
  await esperarAnimaciones(page)
}
