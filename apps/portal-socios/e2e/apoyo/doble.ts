import { expect, type Page, type Route } from '@playwright/test'
import { NO_IMPLEMENTADO } from '../../pruebas/doble/comunes'
import { billetera, movimientos, retiros } from '../../pruebas/doble/nucleo'
import { analitica, categorias, conRol, misSocios, perfil, productos, resenas, sugerencias, usuarios, ventas } from '../../pruebas/doble/publicidad'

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
  { nombre: 'resenas', ruta: new RegExp(`/socios/${SOCIO}/resenas$`), datos: resenas.ok, vacio: resenas.vacio },
  { nombre: 'sugerencias', ruta: new RegExp(`/socios/${SOCIO}/sugerencias$`), datos: sugerencias.ok, vacio: sugerencias.vacio },
  { nombre: 'perfil', ruta: new RegExp(`/socios/${SOCIO}/perfil$`), datos: perfil.ok, vacio: perfil.ok },
  { nombre: 'usuarios', ruta: new RegExp(`/socios/${SOCIO}/usuarios$`), datos: usuarios.ok, vacio: usuarios.vacio },
  { nombre: 'movimientos', ruta: new RegExp(`/billeteras-de-socio/${SOCIO}/movimientos$`), datos: movimientos.ok, vacio: movimientos.vacio, extremo: movimientos.llena },
  { nombre: 'retiros', ruta: new RegExp(`/billeteras-de-socio/${SOCIO}/retiros$`), datos: retiros.ok, vacio: retiros.vacio, extremo: retiros.llena },
  { nombre: 'billetera', ruta: new RegExp(`/billeteras-de-socio/${SOCIO}$`), datos: billetera.ok, vacio: billetera.cero },
  { nombre: 'categorias', ruta: /\/publicidad\/categorias$/, datos: categorias.ok, vacio: categorias.ok },
]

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
  await page.route('**/api/v1/**', async (route) => {
    const req = route.request()
    const ruta = new URL(req.url()).pathname
    if (req.method() === 'POST' && ruta.endsWith('/sesion/refrescar')) return json(route, { acceso: 'token-e2e-sintetico', rol: 'SOCIO', permisos: ['PORTAL_SOCIO'] })
    if (req.method() === 'GET' && ruta.endsWith('/socios/mios')) return json(route, opciones.dosSocios ? misSocios.dos : conRol(rol))
    const lectura = req.method() === 'GET' ? LECTURAS.find((l) => l.ruta.test(ruta)) : undefined
    if (!lectura) return route.fallback()
    // Las cuentas, el perfil y las categorías no tienen «vacío» propio: en ese nivel se sirven con datos.
    if (nivel === 'error' && lectura.nombre !== 'categorias') return json(route, NO_IMPLEMENTADO, 501)
    return json(route, nivel === 'vacio' ? lectura.vacio : nivel === 'extremo' ? (lectura.extremo ?? lectura.datos) : lectura.datos)
  })
  return vigia
}

/** Espera a que las animaciones finitas (la entrada de la vista, 220 ms) terminen: axe y las capturas miden el reposo. */
export async function esperarAnimaciones(page: Page): Promise<void> {
  await page.evaluate(() => Promise.all(document.getAnimations().filter((a) => a.effect?.getTiming().iterations !== Infinity).map((a) => a.finished.catch(() => undefined))))
}

/** Espera a que la vista termine de cargar (sin esqueletos a la vista) y quede quieta. */
export async function esperarVista(page: Page, titulo: string): Promise<void> {
  await expect(page.getByRole('heading', { level: 1, name: titulo })).toBeVisible()
  await expect(page.locator('ap-esqueleto')).toHaveCount(0)
  await esperarAnimaciones(page)
}
