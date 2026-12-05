import { expect, test, type Page, type Route } from '@playwright/test'
import { afirmarRed, vigilarRed, type Vigilancia } from './apoyo/red'
import { iniciarSesionDePrueba } from './apoyo/sesion-e2e'

/**
 * EJEC-4 · mesa de entrega (CU-22 + CU-28) · **UI contra DOBLE del contrato** `entregas.yaml` 2.2.0 (`page.route`, datos
 * SINTÉTICOS). No prueba integración: esa corre en `e2e-real/mesa-de-entrega.real.ts`. Cubre los tres niveles del
 * contrato en el navegador real (correcto, límite, inválido) y deja las capturas de los estados que el real no puede
 * repetir sobre el mismo turno (fondeo nuevo, autorizada, orden emitida) con el arreglo del selector a 390 px.
 * B-59: autorizar y emitir se firman con step-up v2 atado a la entrega y a su neto (`consultarEntrega`), **contra doble**
 * de entregas 2.10.0 e identidad 1.2.0 (EJEC-10/EJEC-13, no integrados en esta rama; regla 65).
 */
const U = (n: number) => `00000000-0000-4000-8000-${String(n).padStart(12, '0')}`
const ENTREGA = U(99)
const d = (monto: string) => ({ monto, moneda: 'BOB' })
const FONDEO = { entregaId: ENTREGA, fondeoId: U(98), estado: 'FONDEADO', pozo: d('3000.00'), confirmado: d('2500.00'), cubiertoMutual: d('500.00'), cubiertoEmpresa: d('0.00'), pendiente: d('0.00'), esNuevo: true }
const CAPTURAS = '../../docs/trabajo/2026-12-02-ejec15-portal-stepup-v2/evidencia/capturas-b59-mesa'
const CODIGO = '123456'
const EVIDENCIA = 'v2.'.padEnd(40, 'e')
/** `VistaDeEntrega` de entregas 2.10.0 con sus 16 `required` (B5 de REV-15); bruto − deducción = neto. */
const VISTA = {
  entregaId: ENTREGA, estado: 'LISTA_PARA_ENTREGA', grupoId: U(10), periodoId: U(11), turnoId: U(12), cupoId: U(13), beneficiarioId: U(14),
  fechaProgramada: '2026-12-15', metodoDesembolso: 'TRANSFERENCIA_BANCARIA', bruto: d('2970.00'),
  deducciones: [{ tipo: 'COBERTURA', descripcion: 'Devolución de cobertura (sintético)', monto: d('20.00'), esObligatoria: true }],
  totalDeducciones: d('20.00'), neto: d('2950.00'), moneda: 'BOB', puedoAutorizar: true, puedoEmitir: true,
}
const VISTAS = [
  { nombre: '390', width: 390, height: 844 },
  { nombre: '768', width: 768, height: 1024 },
  { nombre: '1440', width: 1440, height: 900 },
]
const json = (r: Route, status: number, cuerpo: unknown) => r.fulfill({ status, contentType: 'application/json', body: JSON.stringify(cuerpo) })

async function capturar(page: Page, nombre: string): Promise<void> {
  for (const v of VISTAS) {
    for (const tema of ['light', 'dark'] as const) {
      await page.setViewportSize({ width: v.width, height: v.height })
      await page.emulateMedia({ colorScheme: tema })
      await page.evaluate(() => window.scrollTo(0, 0))
      await page.screenshot({ path: `${CAPTURAS}/${nombre}-${v.nombre}-${tema}.png`, fullPage: true, animations: 'disabled' })
    }
  }
  await page.setViewportSize({ width: 1280, height: 900 })
  await page.emulateMedia({ colorScheme: 'light' })
}

/** Dobles de `consultarEntrega` y del desafío atado; devuelve los cuerpos de los desafíos pedidos. */
async function dobleDeFirma(page: Page): Promise<unknown[]> {
  const desafios: unknown[] = []
  await page.route(/\/entregas\/[0-9a-f-]{36}$/, (r) => (r.request().method() === 'GET' ? json(r, 200, VISTA) : r.continue()))
  await page.route(/\/sesiones\/desafios$/, (r) => (desafios.push(r.request().postDataJSON()), json(r, 201, { desafioId: 'd1', expiraEn: 'x' })))
  await page.route(/\/sesiones\/desafios\/d1\/verificacion$/, (r) => json(r, 200, { evidencia: EVIDENCIA, expiraEn: 'x', jti: 'j1' }))
  return desafios
}
const escribirCodigo = (page: Page) => page.getByLabel('Código de 6 dígitos de tu aplicación de autenticación').fill(CODIGO)

async function abrir(page: Page, ruta = '/operacion/entregas'): Promise<Vigilancia> {
  const red = vigilarRed(page)
  await iniciarSesionDePrueba(page, ['ver:operacion', 'ENTREGA_EJECUTAR', 'ENTREGA_AUTORIZAR'], 'TESORERIA')
  await page.evaluate((r) => {
    history.pushState({}, '', r)
    window.dispatchEvent(new PopStateEvent('popstate'))
  }, ruta)
  return red
}

async function llenarFondeo(page: Page): Promise<void> {
  for (const [i, etiqueta] of ['Grupo', 'Periodo', 'Turno', 'Cupo', 'Beneficiario'].entries()) await page.getByLabel(etiqueta, { exact: true }).fill(U(10 + i))
  await page.getByRole('radio', { name: 'Transferencia bancaria' }).check()
  await page.getByLabel('Fecha programada').fill('2026-12-29')
}

test('correcto · fondear → autorizar → emitir, con confirmación, clave de idempotencia y sin paso de ejecutar', async ({ page }) => {
  const claves: string[] = []
  await page.route(/\/entregas\/pozo-completo$/, (r) => {
    claves.push(r.request().headers()['idempotency-key'] ?? '')
    return json(r, 201, FONDEO)
  })
  const cuerpos: unknown[] = []
  await page.route(/\/entregas\/[^/]+\/autorizacion$/, (r) => (cuerpos.push(r.request().postDataJSON()), json(r, 200, { entregaId: ENTREGA, estado: 'AUTORIZADA', autorizadaPor: U(7) })))
  await page.route(/\/desembolsos$/, (r) => (r.request().method() === 'POST' ? (cuerpos.push(r.request().postDataJSON()), json(r, 201, { ordenId: U(30), estado: 'CREADA', claveIdempotencia: 'k', intentos: 0, esNueva: true })) : r.continue()))
  const desafios = await dobleDeFirma(page)
  await page.route(/\/entregas\/[^/]+\/ejecucion$/, (r) => r.abort())
  const red = await abrir(page)

  await expect(page.getByRole('button', { name: /ejecutar/i })).toHaveCount(0)
  await llenarFondeo(page)
  await page.getByRole('button', { name: 'Revisar y fondear' }).click()
  const dialogo = page.getByRole('dialog')
  await expect(dialogo).toBeVisible()
  await expect(dialogo.locator(':focus')).toHaveCount(1)
  await page.keyboard.press('Escape')
  await expect(dialogo).toHaveCount(0)
  await expect(page.getByRole('button', { name: 'Revisar y fondear' })).toBeFocused()
  expect(claves).toEqual([])
  await page.getByRole('button', { name: 'Revisar y fondear' }).click()
  await page.getByRole('dialog').getByRole('button', { name: 'Fondear el pozo' }).click()
  await expect(page.getByText('Fondeo registrado.')).toBeVisible()
  await expect(page.getByText('Bs 3.000,00')).toBeVisible()
  expect(claves).toHaveLength(1)
  expect(claves[0]).toMatch(/^[0-9a-f-]{36}$/)
  await capturar(page, 'd1-fondeo-nuevo')

  await page.getByRole('button', { name: 'Seguir con la autorización' }).click()
  await expect(page).toHaveURL(new RegExp(`paso=autorizar&entrega=${ENTREGA}`))
  await escribirCodigo(page)
  await page.getByRole('button', { name: 'Revisar y autorizar' }).click()
  await expect(page.getByRole('dialog')).toContainText('Bs 2.950,00')
  await capturar(page, 'd2a-autorizar-confirmacion')
  await page.getByRole('dialog').getByRole('button', { name: 'Autorizar la entrega' }).click()
  await expect(page.getByText('Registrado: la entrega quedó autorizada.')).toBeVisible()
  await capturar(page, 'd2-autorizada')

  await page.getByRole('button', { name: 'Seguir con la orden de desembolso' }).click()
  await page.getByLabel('Proveedor de pagos').fill(U(20))
  await page.getByLabel('Cuenta de destino verificada').fill(U(21))
  await page.getByLabel('Glosa').fill('Entrega del turno')
  await expect(page.getByRole('checkbox', { name: /retenido/ })).toHaveCount(0) // B4 de REV-15: ignorado desde 2.3.0
  await escribirCodigo(page)
  await capturar(page, 'd3-orden-formulario')
  await page.getByRole('button', { name: 'Revisar y emitir' }).click()
  await page.getByRole('dialog').getByRole('button', { name: 'Emitir la orden' }).click()
  await expect(page.getByText('Orden emitida.')).toBeVisible()
  await expect(page.getByRole('link', { name: 'Ver la bandeja de desembolsos' })).toBeVisible()
  await capturar(page, 'd4-orden-emitida')
  const atadura = { proposito: 'ADMIN', audiencia: 'aportaya-entregas', recurso: ENTREGA, monto: '2950.00', moneda: 'BOB' }
  expect(desafios).toEqual([{ ...atadura, acto: 'AUTORIZAR_ENTREGA' }, { ...atadura, acto: 'EMITIR_DESEMBOLSO' }])
  expect(cuerpos).toEqual([{ evidenciaMfa: EVIDENCIA }, { entregaId: ENTREGA, proveedorId: U(20), cuentaDestinoId: U(21), glosa: 'Entrega del turno', evidenciaMfa: EVIDENCIA }])
  await afirmarRed(red, [])
})

test('límite · sin respuesta el botón queda bloqueado durante el envío, se conserva lo escrito y el reintento lleva la MISMA clave', async ({ page }) => {
  const claves: string[] = []
  let liberar: () => void = () => undefined
  const espera = new Promise<void>((r) => (liberar = r))
  await page.route(/\/entregas\/pozo-completo$/, async (r) => {
    claves.push(r.request().headers()['idempotency-key'] ?? '')
    if (claves.length === 1) {
      await espera
      return r.abort('connectionreset')
    }
    return json(r, 200, { ...FONDEO, estado: 'CON_PENDIENTE', confirmado: d('2500.00'), cubiertoMutual: d('0.00'), pendiente: d('500.00'), esNuevo: false })
  })
  const red = await abrir(page)
  await llenarFondeo(page)
  await page.getByRole('button', { name: 'Revisar y fondear' }).click()
  await page.getByRole('dialog').getByRole('button', { name: 'Fondear el pozo' }).click()
  await expect(page.getByRole('button', { name: 'Fondeando…' })).toBeDisabled()
  await capturar(page, 'd5-fondeo-enviando')
  liberar()
  await expect(page.getByText('No pudimos confirmar si quedó registrado.')).toBeVisible()
  await expect(page.getByLabel('Grupo', { exact: true })).toHaveValue(U(10))
  await page.getByRole('button', { name: 'Reintentar el envío' }).click()
  await page.getByRole('dialog').getByRole('button', { name: 'Fondear el pozo' }).click()
  await expect(page.getByRole('status').filter({ hasText: 'Falta plata: la entrega queda bloqueada' })).toBeVisible()
  expect(claves).toHaveLength(2)
  expect(claves[1]).toBe(claves[0])
  await capturar(page, 'd6-fondeo-con-pendiente')
  await afirmarRed(red, [{ estado: 0, metodo: 'POST', ruta: /\/entregas\/pozo-completo$/, codigo: null, motivo: 'corte de conexión provocado por la prueba (sin respuesta)' }])
})

test('inválido · 422 del contrato va al campo y 403 se dice en castellano, nunca el error crudo', async ({ page }) => {
  await page.route(/\/entregas\/pozo-completo$/, (r) => json(r, 422, { codigo: 'AP-CU22-07', mensaje: 'CRUDO-DEL-SERVIDOR', trazaId: 't' }))
  await page.route(/\/entregas\/[^/]+\/autorizacion$/, (r) => json(r, 403, { codigo: 'AP-SEG-01', mensaje: 'CRUDO-DEL-SERVIDOR', trazaId: 't' }))
  await dobleDeFirma(page)
  const red = await abrir(page)
  await llenarFondeo(page)
  await page.getByRole('button', { name: 'Revisar y fondear' }).click()
  await page.getByRole('dialog').getByRole('button', { name: 'Fondear el pozo' }).click()
  const periodo = page.getByLabel('Periodo', { exact: true })
  await expect(periodo).toHaveAttribute('aria-invalid', 'true')
  await expect(page.getByText('Ese periodo no es de ese grupo. Revisá los dos identificadores.')).toBeVisible()
  await expect(page.getByText('CRUDO-DEL-SERVIDOR')).toHaveCount(0)
  await capturar(page, 'd7-fondeo-error-en-campo')

  await page.getByRole('radio', { name: /2 · Autorizar/ }).click()
  await page.getByLabel('Identificador de la entrega').fill(ENTREGA)
  await escribirCodigo(page)
  await page.getByRole('button', { name: 'Revisar y autorizar' }).click()
  await page.getByRole('dialog').getByRole('button', { name: 'Autorizar la entrega' }).click()
  await expect(page.getByText('No tenés acceso a esta operación')).toBeVisible()
  await expect(page.getByText('CRUDO-DEL-SERVIDOR')).toHaveCount(0)
  await capturar(page, 'd8-autorizar-sin-acceso')
  await afirmarRed(red, [
    { estado: 422, metodo: 'POST', ruta: /\/entregas\/pozo-completo$/, codigo: 'AP-CU22-07', motivo: 'rechazo AP-CU22-07 que la prueba provoca' },
    { estado: 403, metodo: 'POST', ruta: /\/entregas\/[^/]+\/autorizacion$/, codigo: 'AP-SEG-01', motivo: 'sin permiso, provocado por la prueba' },
  ])
})

test('inválido (B-59) · la evidencia no sirve (422 AP-CU22-14): el error va al código y se pide uno nuevo; la entrega no disponible (503) no se firma', async ({ page }) => {
  await page.route(/\/entregas\/[^/]+\/autorizacion$/, (r) => json(r, 422, { codigo: 'AP-CU22-14', mensaje: 'CRUDO-DEL-SERVIDOR', trazaId: 't' }))
  const desafios = await dobleDeFirma(page)
  const red = await abrir(page, `/operacion/entregas?paso=autorizar&entrega=${ENTREGA}`)
  await escribirCodigo(page)
  await page.getByRole('button', { name: 'Revisar y autorizar' }).click()
  await page.getByRole('dialog').getByRole('button', { name: 'Autorizar la entrega' }).click()
  await expect(page.getByText('El código no sirve para esta autorización')).toBeVisible()
  await expect(page.getByLabel('Código de 6 dígitos de tu aplicación de autenticación')).toHaveValue('')
  await expect(page.getByText('CRUDO-DEL-SERVIDOR')).toHaveCount(0)
  expect(desafios).toHaveLength(1)
  await capturar(page, 'd9-autorizar-evidencia-rechazada')

  await page.unroute(/\/entregas\/[0-9a-f-]{36}$/)
  await page.route(/\/entregas\/[0-9a-f-]{36}$/, (r) => json(r, 503, { codigo: 'AP-CU22-20', mensaje: 'CRUDO-DEL-SERVIDOR', trazaId: 't' }))
  await page.getByLabel('Identificador de la entrega').fill(U(98))
  await escribirCodigo(page)
  await page.getByRole('button', { name: 'Revisar y autorizar' }).click()
  await expect(page.getByText('sin verla, no se firma')).toBeVisible()
  await expect(page.getByRole('dialog')).toHaveCount(0)
  expect(desafios).toHaveLength(1)
  await capturar(page, 'd10-entrega-no-disponible')
  await afirmarRed(red, [
    { estado: 422, metodo: 'POST', ruta: /\/entregas\/[^/]+\/autorizacion$/, codigo: 'AP-CU22-14', motivo: 'doble: entregas rechaza la evidencia (nivel inválido, regla 65)' },
    { estado: 503, metodo: 'GET', ruta: /\/entregas\/[0-9a-f-]{36}$/, codigo: 'AP-CU22-20', motivo: 'doble: la entrega no se puede mostrar todavía (nivel inválido, regla 65)' },
  ])
})

test('M1 de REV-15 · tras un rechazo firmado la mesa relee la entrega, avisa que el neto cambió y la nueva firma va sobre el vigente', async ({ page }) => {
  let autorizaciones = 0
  await page.route(/\/entregas\/[^/]+\/autorizacion$/, (r) =>
    ++autorizaciones === 1 ? json(r, 422, { codigo: 'AP-CU22-14', mensaje: 'CRUDO-DEL-SERVIDOR', trazaId: 't' }) : json(r, 200, { entregaId: ENTREGA, estado: 'AUTORIZADA', autorizadaPor: U(7) }),
  )
  const desafios = await dobleDeFirma(page)
  let lecturas = 0
  await page.unroute(/\/entregas\/[0-9a-f-]{36}$/)
  // El servidor cambió el neto entre la primera lectura y la firma (otra deducción): 2950 → 2930.
  await page.route(/\/entregas\/[0-9a-f-]{36}$/, (r) => json(r, 200, ++lecturas === 1 ? VISTA : { ...VISTA, deducciones: [...VISTA.deducciones, { ...VISTA.deducciones[0], monto: d('20.00') }], totalDeducciones: d('40.00'), neto: d('2930.00') }))
  const red = await abrir(page, `/operacion/entregas?paso=autorizar&entrega=${ENTREGA}`)
  await escribirCodigo(page)
  await page.getByRole('button', { name: 'Revisar y autorizar' }).click()
  await page.getByRole('dialog').getByRole('button', { name: 'Autorizar la entrega' }).click()
  await expect(page.getByText('El neto cambió desde que lo viste')).toBeVisible()
  await expect(page.getByText('Bs 2.930,00', { exact: true })).toBeVisible()
  expect(lecturas).toBe(2)
  await capturar(page, 'd11-neto-vigente-tras-rechazo')
  await escribirCodigo(page)
  await page.getByRole('button', { name: 'Revisar y autorizar' }).click()
  await expect(page.getByRole('dialog')).toContainText('Bs 2.930,00')
  await page.getByRole('dialog').getByRole('button', { name: 'Autorizar la entrega' }).click()
  await expect(page.getByText('Registrado: la entrega quedó autorizada.')).toBeVisible()
  expect(desafios.map((x) => (x as { monto: string }).monto)).toEqual(['2950.00', '2930.00'])
  await afirmarRed(red, [{ estado: 422, metodo: 'POST', ruta: /\/entregas\/[^/]+\/autorizacion$/, codigo: 'AP-CU22-14', motivo: 'doble: el neto cambió en el servidor y la firma vieja no sirve (nivel inválido, regla 65)' }])
})
