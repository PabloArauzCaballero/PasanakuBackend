import { expect, test, type Page } from '@playwright/test'
import { iniciarSesionDePrueba } from './apoyo/sesion-e2e'

/**
 * CU-55 · el aviso a los afectados por un incidente (condición 137) · **UI contra DOBLE** (`page.route`, datos SINTÉTICOS) del
 * contrato real de `cumplimiento.yaml` 2.5.0. No prueba el servicio corriendo. Capturas solo con `CAPTURAS_DIR`.
 */
const ID = 'ea000000-0000-4000-8000-000000000500'
const LISTA = 'ea000000-0000-4000-8000-000000000510'
const persona = (n: number) => `ea000000-0000-4000-8000-0000000006${String(n).padStart(2, '0')}`
const BASE = `**/cumplimiento/seguridad/incidentes`
const aviso = (sobre: object = {}) => ({ incidenteId: ID, codigo: 'INC-20261225-A1B2C3', situacion: 'SIN_LISTA', declarados: 2, afectados: 0, avisados: 0, avisadosPorOtroMedio: 0, enCamino: 0, sinEntregar: 0, sePuedeCerrar: false, estimaciones: [], ...sobre })
const lista = (laPuedeConfirmar: boolean) => ({ listaId: LISTA, cantidad: 2, datos: ['CONTACTO', 'CONTRASENA'], desde: '2026-12-20', cargadaPor: persona(9), cargadaEn: '2026-12-25T14:00:00Z', laPuedeConfirmar })

async function capturar(page: Page, nombre: string): Promise<void> {
  for (const [ancho, alto] of [[390, 844], [768, 1024], [1440, 900]] as const) {
    for (const tema of ['light', 'dark'] as const) {
      await page.setViewportSize({ width: ancho, height: alto })
      await page.emulateMedia({ colorScheme: tema })
      // El menú lateral se pliega con una transición: se espera la condición, no un tiempo.
      const desborde = () => page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)
      await expect.poll(desborde, `${nombre} ${ancho} ${tema}: sin desplazamiento horizontal`).toBeLessThanOrEqual(0)
      const carpeta = process.env['CAPTURAS_DIR']
      if (carpeta) await page.screenshot({ path: `${carpeta}/${nombre}-${ancho}-${tema}.png`, fullPage: true, animations: 'disabled' })
    }
  }
  await page.setViewportSize({ width: 1280, height: 900 })
}

/** El detalle, respondiendo cada estado en orden: la pantalla vuelve a leer después de cada acción. */
async function abrir(page: Page, ...estados: object[]): Promise<void> {
  let i = 0
  await page.route(`${BASE}/${ID}/afectados`, (r) =>
    r.request().method() === 'POST' ? r.fulfill({ status: 201, json: lista(false) }) : r.fulfill({ json: estados[Math.min(i++, estados.length - 1)] }))
  await iniciarSesionDePrueba(page, ['ver:cumplimiento'], 'RESPONSABLE_SEGURIDAD')
  await ir(page, `/cumplimiento/seguridad/incidentes/${ID}`)
}

async function ir(page: Page, ruta: string): Promise<void> {
  await page.evaluate((destino) => {
    history.pushState({}, '', destino)
    window.dispatchEvent(new PopStateEvent('popstate'))
  }, ruta)
}

test('de la cola al incidente: la cola dice cómo va el aviso y «Ver» abre el detalle', async ({ page }) => {
  await page.route(`${BASE}?*`, (r) => r.fulfill({ json: { items: ['SIN_CONSTANCIA', 'CON_FALLIDOS', 'AVISADO'].map((a, n) => ({
    incidenteId: n === 0 ? ID : persona(n), codigo: `INC-2026122${n}-A1B2C3`, tipo: 'FUGA_DE_DATOS', severidad: 'ALTA', datosPersonalesAfectados: true, usuariosAfectados: 3,
    detectadoEn: '2026-12-20T12:00:00Z', plazoReporte: '2026-12-22T12:00:00Z', aviso: a, estado: 'CONTENIDO' })) } }))
  await abrir(page, aviso({ situacion: 'SIN_CONSTANCIA', notificadoEn: '2026-11-01T15:00:00Z' }))
  await ir(page, '/cumplimiento/seguridad/incidentes')
  await expect(page.getByText('Sin constancia de aviso').first()).toBeVisible()
  await capturar(page, 'cola')
  await page.getByRole('button', { name: /Ver .*INC-20261220/ }).click()
  await expect(page.getByText('no hay prueba de que alguien se haya enterado')).toBeVisible()
  await capturar(page, 'sin-constancia')
})

test('cargar: el error va al campo sin repetir lo escrito; bien cargada, la tiene que confirmar otra persona', async ({ page }) => {
  await abrir(page, aviso(), aviso({ situacion: 'POR_CONFIRMAR', listaPorConfirmar: lista(false) }))
  const campo = page.getByLabel('Identificadores de persona')
  await campo.fill(`${persona(1)}\nAna Pérez`)
  await page.getByRole('button', { name: 'Cargar la lista' }).click()
  await expect(campo).toHaveAccessibleDescription(/No es un identificador de persona: renglón 2/)
  await capturar(page, 'error-de-carga')
  await campo.fill(`${persona(1)}\n${persona(2)}`)
  await expect(page.getByText('Marcá al menos un tipo de dato.')).toBeVisible()
  await page.getByText('Contraseña', { exact: true }).click()
  await page.getByLabel('Desde cuándo (si se sabe)').fill('2026-12-20')
  await page.getByRole('button', { name: 'Cargar la lista' }).click()
  await expect(page.getByText('Lista cargada. Falta que otra persona la confirme.')).toBeVisible()
  await expect(page.getByRole('button', { name: 'Confirmar y avisar' })).toHaveCount(0)
  await expect(page.getByText('El aviso va a decir que se alcanzaron: contacto')).toBeVisible()
  await capturar(page, 'por-confirmar-propia')
})

test('corte al cargar: «Actualizar» queda a mano y no borra ni los identificadores ni las casillas', async ({ page }) => {
  let cortar = false
  await page.route(`${BASE}/${ID}/afectados`, (r) => (cortar ? r.abort('connectionfailed') : r.fulfill({ json: aviso() })))
  await iniciarSesionDePrueba(page, ['ver:cumplimiento'], 'RESPONSABLE_SEGURIDAD')
  await ir(page, `/cumplimiento/seguridad/incidentes/${ID}`)
  const campo = page.getByLabel('Identificadores de persona')
  const escrito = Array.from({ length: 40 }, (_, n) => persona(n + 1)).join('\n')
  await campo.fill(escrito)
  await page.getByText('Contraseña', { exact: true }).click()
  cortar = true
  await page.getByRole('button', { name: 'Cargar la lista' }).click()
  await expect(page.getByText('No sabemos si quedó guardado')).toBeVisible()
  await capturar(page, 'corte-al-cargar')
  await page.getByRole('button', { name: 'Actualizar' }).click()
  await expect(page.getByText('No pudimos actualizar')).toBeVisible()
  await expect(campo).toHaveValue(escrito)
  cortar = false
  await page.getByRole('button', { name: 'Actualizar' }).click()
  await expect(page.getByText('No pudimos actualizar')).toHaveCount(0)
  await expect(page.getByText('No sabemos si quedó guardado')).toHaveCount(0)
  await expect(campo).toHaveValue(escrito)
  await expect(page.getByRole('checkbox', { name: 'Contraseña' })).toBeChecked()
})

test('confirmar: pregunta antes de avisar, con teclado se puede cancelar, y después muestra el conteo', async ({ page }) => {
  await page.route(`${BASE}/${ID}/afectados/${LISTA}/resolucion`, (r) => r.fulfill({ status: 204 }))
  await abrir(page, aviso({ situacion: 'POR_CONFIRMAR', listaPorConfirmar: lista(true) }), aviso({ situacion: 'AVISANDO', afectados: 2, avisados: 1, enCamino: 1 }))
  const confirmar = page.getByRole('button', { name: 'Confirmar y avisar' })
  await confirmar.click()
  await expect(page.getByRole('dialog')).toContainText('¿Avisar a estas 2 personas?')
  await capturar(page, 'confirmacion')
  await page.keyboard.press('Escape')
  await expect(page.getByRole('dialog')).toHaveCount(0)
  await expect(confirmar).toBeFocused()
  await confirmar.click()
  await page.getByRole('dialog').getByRole('button', { name: 'Confirmar y avisar' }).click()
  await expect(page.getByText('Lista confirmada. Los avisos están saliendo.')).toBeVisible()
  await capturar(page, 'avisando')
})

test('fallidos: se ven a pedido; el cierre lo pide una persona con motivo y lo confirma otra', async ({ page }) => {
  const con = aviso({ situacion: 'CON_FALLIDOS', declarados: 12, afectados: 10, avisados: 8, sinEntregar: 2, sePuedeCerrar: true })
  await page.route(`${BASE}/${ID}/afectados/personas?*`, (r) => r.fulfill({ json: { items: [{ usuarioId: persona(1) }, { usuarioId: persona(2) }] } }))
  const cierre = { cierreId: LISTA, declarados: 12, afectados: 10, avisados: 8, sinAvisar: 2, motivo: 'Dos no tienen canal ni responden', pedidoPor: persona(9), pedidoEn: '2026-12-26T14:00:00Z', loPuedeConfirmar: true }
  await page.route(`${BASE}/${ID}/afectados/cierre**`, (r) => r.fulfill({ status: 204 }))
  await page.route(`${BASE}/${ID}/afectados/cierre/${LISTA}/resolucion`, (r) => r.fulfill({ status: 204 }))
  await abrir(page, con, { ...con, cierre }, { ...con, sePuedeCerrar: false, cierre: { ...cierre, loPuedeConfirmar: false }, notificadoEn: '2026-12-26T15:00:00Z' })
  await page.getByRole('button', { name: 'Ver identificadores' }).click()
  await expect(page.getByText(persona(2), { exact: true })).toBeVisible()
  await capturar(page, 'con-fallidos')
  await page.getByRole('button', { name: `Registrar aviso, Persona ${persona(2)}` }).click()
  await page.getByRole('button', { name: 'Guardar el aviso' }).click()
  await expect(page.getByText('Elegí cómo se le avisó.')).toBeVisible()
  await capturar(page, 'por-otro-medio')
  await page.getByRole('form', { name: 'Registrar que se le avisó' }).getByRole('button', { name: 'Cancelar' }).click()
  const motivo = page.getByLabel('Por qué se cierra así')
  await page.getByRole('button', { name: 'Pedir el cierre' }).click()
  await expect(motivo).toHaveAccessibleDescription(/al menos 10 letras/)
  await motivo.fill('Dos no tienen canal ni responden')
  await page.getByRole('button', { name: 'Pedir el cierre' }).click()
  await expect(page.getByText('Cierre pedido.')).toBeVisible()
  await capturar(page, 'cierre-pedido')
  await page.getByRole('button', { name: 'Confirmar el cierre' }).click()
  await page.getByRole('dialog').getByRole('button', { name: 'Confirmar el cierre' }).click()
  await expect(page.getByText('Aviso cerrado.')).toBeVisible()
  await expect(page.getByRole('status').filter({ hasText: 'Aviso cerrado.' })).toBeFocused()
  await expect(page.getByText('El aviso se cerró aunque los números no coincidían.')).toBeVisible()
  await expect(page.getByText('Cerrado por dos personas')).toBeVisible()
  await capturar(page, 'cerrado')
  await expect(page.getByText('A alguien no le llegó')).toBeVisible()
})

test('la cantidad cambia: subirla vale ya, bajarla la confirma otra persona y queda el historial', async ({ page }) => {
  const e = (estado: string, anterior: number, cantidad: number, n: number) => ({ estimacionId: persona(n), anterior, cantidad, motivo: 'Dos eran cuentas de prueba del equipo', estado, pedidaPor: persona(9), pedidaEn: '2026-12-26T14:00:00Z', laPuedeConfirmar: estado === 'PEDIDA' })
  const con = aviso({ situacion: 'NUMEROS_DISTINTOS', declarados: 12, afectados: 10, avisados: 10, sePuedeCerrar: true })
  await page.route(`${BASE}/${ID}/afectados/estimacion**`, (r) => r.fulfill({ status: 204 }))
  await page.route(`${BASE}/${ID}/afectados/estimacion/*/resolucion`, (r) => r.fulfill({ status: 204 }))
  await abrir(page, con, { ...con, estimaciones: [e('PEDIDA', 12, 10, 1), e('APLICADA', 3, 12, 2)] }, { ...con, situacion: 'AVISADO', declarados: 10, sePuedeCerrar: false, notificadoEn: '2026-12-26T15:00:00Z', estimaciones: [e('APLICADA', 12, 10, 1), e('APLICADA', 3, 12, 2)] })
  await page.getByRole('button', { name: 'Cambiar la cantidad' }).click()
  await page.getByRole('button', { name: 'Guardar la cantidad' }).click()
  await expect(page.getByLabel('Cantidad nueva')).toHaveAccessibleDescription(/número entero/)
  await capturar(page, 'cantidad-con-error')
  await page.getByLabel('Cantidad nueva').fill('10')
  await page.getByLabel('Por qué cambia').fill('Dos eran cuentas de prueba del equipo')
  await page.getByRole('button', { name: 'Guardar la cantidad' }).click()
  await expect(page.getByText('La cantidad baja cuando otra persona lo confirme.')).toBeVisible()
  await page.getByText('Cómo cambió').click()
  await expect(page.getByText('de 3 a 12, vigente desde entonces.')).toBeVisible()
  await capturar(page, 'cantidad-por-confirmar')
  await page.getByRole('button', { name: 'Confirmar la baja' }).click()
  await page.getByRole('dialog').getByRole('button', { name: 'Confirmar la baja' }).click()
  await expect(page.getByText('Hoy se declaran 10 personas afectadas.')).toBeVisible()
  await expect(page.getByText('Avisados todos')).toBeVisible()
})

test('error y sin acceso: dicen qué pasó', async ({ page }) => {
  let estado = 503
  await page.route(`${BASE}/${ID}/afectados`, (r) => r.fulfill({ status: estado, json: {} }))
  await iniciarSesionDePrueba(page, ['ver:cumplimiento'], 'OFICIAL_CUMPLIMIENTO')
  await ir(page, `/cumplimiento/seguridad/incidentes/${ID}`)
  await expect(page.getByText('No pudimos cargar el aviso')).toBeVisible()
  await capturar(page, 'error')
  estado = 403
  await page.getByRole('button', { name: /Volver a intentar/ }).click()
  await expect(page.getByText('No tenés acceso al aviso de este incidente.')).toBeVisible()
})
