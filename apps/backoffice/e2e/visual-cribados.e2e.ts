import { expect, test, type Page } from '@playwright/test'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'

/**
 * CU-06 · prueba visual de las coincidencias con listas en 3 viewports × 2 temas y sus estados.
 * **Backend simulado, declarado**: `page.route` responde datos SINTÉTICOS con la forma de cumplimiento.yaml 2.4.0. Prueba
 * diseño, estados y consola; no el servicio. Capturas en `.playwright/backoffice/visual/cribados/` (gitignored).
 */
const VIEWPORTS = [
  { nombre: 'movil', width: 390, height: 844 },
  { nombre: 'tablet', width: 834, height: 1194 },
  { nombre: 'escritorio', width: 1440, height: 900 },
] as const
const id = (n: number) => `14300000-0000-4000-8000-${String(n).padStart(12, '0')}`
const fila = (n: number, cambios: object) => ({ cribadoId: id(n), tipo: 'PERSONA_NATURAL', persona: `****${4100 + n}`, situacion: 'POR_RESOLVER', resultado: 'COINCIDENCIA_POTENCIAL', fuerza: 'FUERTE', documentoComparado: true, frenada: true, creadoEn: '2026-12-20T16:00:00Z', ...cambios })
const PAGINA = { items: [fila(1, {}), fila(2, { fuerza: 'A_REVISAR', documentoComparado: false, frenada: false }), fila(3, { tipo: 'BENEFICIARIO_FINAL' })] }
const CONTROL = { estado: 'SOLO_CUENTA', encendidoDesde: '2026-12-20T12:00:00Z', propuesto: false, personas: 1240, fuertes: 2, aRevisar: 5, sinDocumento: 37, esperando: 1, esperandoDesde: '2026-12-24T12:00:00Z', recorridoCompleto: true }
const ERROR = { codigo: 'AP-X', mensaje: 'x', trazaId: 'traza-visual' }
const DETALLE = {
  cribado: fila(1, { documentoComparado: false }), usuarioId: id(501), nombre: 'Persona Sintética De Prueba', versionesListas: 'V-2026-12', puedeResolver: true, puedeLiberar: false,
  coincidencias: [{ nombreEnLista: 'persona sintetica de prueba', documento: 'MISMO_NUMERO', fecha: 'IGUAL', fuerza: 'FUERTE' }, { nombreEnLista: 'persona sintetica prueba', documento: 'DISTINTO', fecha: 'SIN_DATO', fuerza: 'A_REVISAR' }],
}
const SIN_FUENTES = { ...DETALLE, coincidencias: undefined }
const POR_LIBERAR = { ...DETALLE, puedeResolver: false, puedeLiberar: true, resueltoEn: '2026-12-21T12:00:00Z', fundamento: 'Otra fecha y otro lugar de nacimiento, según el registro sintético.', cribado: fila(1, { situacion: 'POR_LIBERAR', resultado: 'DESCARTADA' }) }
type Respuesta = readonly [number, unknown] | null
type Estado = { nombre: string; ruta: string; lista?: Respuesta; control?: Respuesta; detalle?: Respuesta; espera: RegExp; pulsar?: string }
const BANDEJA = '/cumplimiento/cribados'
const FICHA = `${BANDEJA}/${id(1)}`
const ESTADOS: Estado[] = [
  { nombre: 'bandeja', ruta: BANDEJA, lista: [200, PAGINA], control: [200, CONTROL], espera: /solo cuenta a quien ya operaba/ },
  { nombre: 'bandeja-apagado', ruta: BANDEJA, lista: [200, { items: [] }], control: [200, { ...CONTROL, estado: 'APAGADO' }], espera: /El control está apagado/ },
  { nombre: 'bandeja-error', ruta: BANDEJA, lista: [422, ERROR], control: [422, ERROR], espera: /No se pudo cargar el control de personas/ },
  { nombre: 'bandeja-cargando', ruta: BANDEJA, lista: null, control: null, espera: /Información reservada/ },
  { nombre: 'detalle', ruta: FICHA, detalle: [200, DETALLE], espera: /Con quién coincide/ },
  { nombre: 'detalle-decidir', ruta: FICHA, detalle: [200, DETALLE], espera: /Con quién coincide/, pulsar: 'Decidir' },
  { nombre: 'detalle-sin-fuentes', ruta: FICHA, detalle: [200, SIN_FUENTES], espera: /La comparación con las listas no está disponible/ },
  { nombre: 'detalle-por-liberar', ruta: FICHA, detalle: [200, POR_LIBERAR], espera: /Otra fecha y otro lugar/ },
  { nombre: 'detalle-no-existe', ruta: FICHA, detalle: [404, {}], espera: /No encontramos esa coincidencia/ },
]

async function responder(page: Page, ruta: RegExp, respuesta: Respuesta | undefined): Promise<void> {
  await page.route(ruta, async (r) => {
    if (respuesta) await r.fulfill({ status: respuesta[0], contentType: 'application/json', body: JSON.stringify(respuesta[1]) })
  })
}

for (const estado of ESTADOS) {
  for (const viewport of VIEWPORTS) {
    for (const tema of ['light', 'dark'] as const) {
      test(`cribados ${estado.nombre} — ${viewport.nombre} × ${tema}`, async ({ page }) => {
        const errores: string[] = []
        page.on('console', (m) => {
          if (m.type() === 'error' && !/422|404/.test(m.text())) errores.push(m.text())
        })
        await page.setViewportSize({ width: viewport.width, height: viewport.height })
        await page.emulateMedia({ colorScheme: tema })
        await responder(page, /\/api\/.*\/cribados\/personas\?/, estado.lista)
        await responder(page, /\/api\/.*\/cribados\/personas\/control$/, estado.control)
        await responder(page, new RegExp(`/api/.*/cribados/personas/${id(1)}$`), estado.detalle)
        await iniciarSesionDePrueba(page, ['CRIBADO_VER', 'CRIBADO_RESOLVER', 'PARTICIPANTES_LEER'])
        await navegarSinRecargar(page, estado.ruta)
        await expect(page.getByRole('heading', { level: 1, name: /Coincidencia/ })).toBeVisible()
        await expect(page.getByText(estado.espera).first()).toBeVisible()
        if (estado.pulsar) {
          await page.getByRole('button', { name: estado.pulsar, exact: true }).click()
          await expect(page.getByRole('dialog')).toBeVisible()
        }
        await page.screenshot({ path: `../../.playwright/backoffice/visual/cribados/${estado.nombre}.${viewport.nombre}.${tema}.png`, fullPage: !estado.pulsar })
        const desborde = await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)
        expect(desborde, 'la página no se desplaza a lo ancho').toBeLessThanOrEqual(0)
        expect(errores, 'consola sin errores inesperados').toEqual([])
      })
    }
  }
}
