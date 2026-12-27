import { expect, test, type Page } from '@playwright/test'
import { afirmarRed, vigilarRed, type Vigilancia } from './apoyo/red'
import { iniciarSesionDePrueba } from './apoyo/sesion-e2e'

/**
 * P-25 · un operador con VERIFICACION_RESOLVER decide la cuenta destino · **UI contra DOBLE** (`page.route`, datos
 * SINTÉTICOS): `verificarCuentaPorOperador` de `entregas.yaml` 2.10.0 (EJEC-10, sin integrar) y el acto step-up v2
 * `VERIFICAR_CUENTA_DESTINO` del enum real de identidad 1.2.0 (integrada) (regla 65). Tres niveles. La cuenta se elige de la
 * lista (`listarCuentasPorVerificar`, doble declarado): nadie escribe un identificador.
 */
const CUENTA = 'c0ffee00-1111-4222-8333-444455556666'
const CAPTURAS = '../../.playwright/backoffice/visual/cuentas-destino'
const CODIGO = '123456'
const HUELLA = 'a1'.repeat(32)
const VISTA = { cuentaId: CUENTA, numeroEnmascarado: '****6677', entidadFinanciera: 'Banco de prueba', tipoCuenta: 'AHORRO', moneda: 'BOB', estado: 'PENDIENTE', huella: HUELLA }
const EVIDENCIA = 'v2.'.padEnd(40, 'c')
const MOTIVO = 'Extracto del banco a nombre del titular'
// The field's label says where the code comes from: neutral before it is requested, then the factor's own wording.
const ETIQUETA_CODIGO = /^Código de 6 dígitos/
const FILA = {
  cuentaId: CUENTA, estado: 'PENDIENTE', entidadFinanciera: 'Banco de prueba', tipoCuenta: 'AHORRO', moneda: 'BOB', numeroEnmascarado: '******6677',
  titularNombre: 'Persona de prueba A', enEsperaDesde: null, motivoNoPuedeDecidir: null,
}
const COLA = [
  FILA,
  { ...FILA, cuentaId: 'c0ffee00-1111-4222-8333-000000000002', titularNombre: 'Persona de prueba B', enEsperaDesde: '2026-12-20T12:00:00Z', estado: 'EN_REVISION', motivoNoPuedeDecidir: 'LA_RECHAZO' },
  { ...FILA, cuentaId: 'c0ffee00-1111-4222-8333-000000000003', titularNombre: 'Persona de prueba C', enEsperaDesde: '2026-12-21T12:00:00Z', motivoNoPuedeDecidir: 'TITULAR' },
]
const vence = () => new Date(Date.now() + 5 * 60_000).toISOString()

async function capturar(page: Page, nombre: string): Promise<void> {
  for (const v of [{ n: '390', w: 390, h: 844 }, { n: '768', w: 768, h: 1024 }, { n: '1440', w: 1440, h: 900 }]) {
    for (const tema of ['light', 'dark'] as const) {
      await page.setViewportSize({ width: v.w, height: v.h })
      await page.emulateMedia({ colorScheme: tema })
      await page.evaluate(() => window.scrollTo(0, 0))
      await page.screenshot({ path: `${CAPTURAS}/${nombre}-${v.n}-${tema}.png`, fullPage: true, animations: 'disabled' })
    }
  }
  await page.setViewportSize({ width: 1280, height: 900 })
  await page.emulateMedia({ colorScheme: 'light' })
}

type Respuesta = { status: number; body: unknown }
type Estado = { red: Vigilancia; desafios: unknown[]; verificaciones: unknown[]; cuerpos: unknown[]; claves: (string | undefined)[]; vista: object }

/** Entra a Cuentas destino con la cola que responde el doble. */
async function abrirLista(page: Page, status: number, body: unknown): Promise<void> {
  await page.route(/\/cuentas-bancarias\/por-verificar(\?|$)/, (r) => r.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) }))
  await iniciarSesionDePrueba(page, ['ver:cumplimiento', 'VERIFICACION_RESOLVER'], 'ANALISTA_CUMPLIMIENTO')
  await page.evaluate(() => {
    history.pushState({}, '', '/cumplimiento/cuentas-destino')
    window.dispatchEvent(new PopStateEvent('popstate'))
  })
  await expect(page.getByRole('heading', { name: 'Cuentas destino por verificar' })).toBeVisible()
}

async function abrir(page: Page, respuestas: Respuesta[], tipoDeFactor = 'TOTP'): Promise<Estado> {
  const estado: Estado = { red: vigilarRed(page), desafios: [], verificaciones: [], cuerpos: [], claves: [], vista: VISTA }
  await page.route(/\/sesiones\/desafios$/, (r) => {
    estado.desafios.push(r.request().postDataJSON())
    return r.fulfill({ status: 201, contentType: 'application/json', body: JSON.stringify({ desafioId: 'd1', expiraEn: vence(), tipoDeFactor }) })
  })
  await page.route(/\/sesiones\/desafios\/d1\/verificacion$/, (r) => {
    estado.verificaciones.push(r.request().postDataJSON())
    return r.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify({ evidencia: EVIDENCIA, expiraEn: vence(), jti: 'j1' }) })
  })
  await page.route(/\/cuentas-bancarias\/[^/]+\/verificacion-operador$/, (r) => {
    if (r.request().method() === 'GET') return r.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify(estado.vista) })
    estado.cuerpos.push(r.request().postDataJSON())
    estado.claves.push(r.request().headers()['idempotency-key'])
    const resp = respuestas[Math.min(estado.cuerpos.length, respuestas.length) - 1]!
    return r.fulfill({ status: resp.status, contentType: 'application/json', body: JSON.stringify(resp.body) })
  })
  await abrirLista(page, 200, { items: COLA })
  await page.getByRole('button', { name: 'Decidir la cuenta de Persona de prueba A' }).click()
  await expect(page.getByRole('heading', { name: 'Verificar una cuenta destino' })).toBeVisible()
  return estado
}

const decidida = (estado: 'VERIFICADA' | 'RECHAZADA', esNueva: boolean, disponibleDesde: string | null = null) => ({ cuentaId: CUENTA, verificacionId: '9a000000-0000-4000-8000-000000000001', estado, disponibleDesde, esNueva })

async function llenar(page: Page, decision: 'Es del titular: verificar' | 'No es del titular: rechazar'): Promise<void> {
  await expect(page.getByTestId('datos-de-la-cuenta')).toContainText('Banco de prueba')
  await page.getByRole('radio', { name: decision }).check()
  await page.getByLabel('Qué revisaste para decidir').fill(MOTIVO)
  await page.getByLabel(ETIQUETA_CODIGO).fill(CODIGO)
}

test('correcto: verifica con la firma atada a la cuenta, confirma antes de registrar y dice desde cuándo cobra', async ({ page }) => {
  const estado = await abrir(page, [{ status: 201, body: decidida('VERIFICADA', true, '2026-12-04T10:00:00Z') }])
  await capturar(page, 'c1-formulario')
  await page.getByRole('button', { name: 'Verificar cuenta' }).click()
  await expect(page.getByText('Elegí si la cuenta es o no del titular')).toBeVisible()
  await expect(page.getByRole('dialog')).toHaveCount(0)
  await capturar(page, 'c2-errores-por-campo')
  await llenar(page, 'Es del titular: verificar')
  await page.getByRole('button', { name: 'Verificar cuenta' }).click()
  const dialogo = page.getByRole('dialog')
  await expect(dialogo).toContainText('¿Verificar esta cuenta?')
  await expect(dialogo).toContainText('cuando termine el enfriamiento')
  expect(estado.cuerpos).toEqual([])
  await capturar(page, 'c3-confirmacion')
  await page.keyboard.press('Escape')
  await expect(dialogo).toHaveCount(0)
  expect(estado.desafios).toEqual([])
  await page.getByRole('button', { name: 'Verificar cuenta' }).click()
  await dialogo.getByRole('button', { name: 'Verificar cuenta' }).click()
  await expect(page.getByText(/Cuenta verificada. Desde el .+ puede recibir un desembolso./)).toBeVisible()
  expect(estado.desafios).toEqual([{ proposito: 'ADMIN', audiencia: 'aportaya-entregas', acto: 'VERIFICAR_CUENTA_DESTINO', recurso: CUENTA }])
  expect(estado.cuerpos).toEqual([{ decision: 'VERIFICADA', motivo: MOTIVO, evidenciaMfa: EVIDENCIA, huellaRevisada: HUELLA }])
  expect(estado.claves[0]).toBeTruthy()
  await capturar(page, 'c4-verificada')
  await page.getByRole('button', { name: 'Volver a las cuentas por verificar' }).click()
  await expect(page.getByRole('heading', { name: 'Cuentas destino por verificar' })).toBeVisible()
  await afirmarRed(estado.red, [])
})

test('límite: sin respuesta (503) conserva todo; el reintento reusa evidencia y clave y el servidor devuelve lo ya registrado', async ({ page }) => {
  const estado = await abrir(page, [{ status: 503, body: { codigo: 'AP-SIS-01', mensaje: 'CRUDO', trazaId: 't' } }, { status: 200, body: decidida('RECHAZADA', false) }])
  await llenar(page, 'No es del titular: rechazar')
  await page.getByRole('button', { name: 'Rechazar cuenta' }).click()
  await page.getByRole('dialog').getByRole('button', { name: 'Rechazar cuenta' }).click()
  await expect(page.getByText('No pudimos confirmar si se registró')).toBeVisible()
  await expect(page.getByLabel('Qué revisaste para decidir')).toHaveValue(MOTIVO)
  await capturar(page, 'c5-sin-confirmar')
  await page.getByRole('button', { name: 'Volver a intentar' }).click()
  await page.getByRole('dialog').getByRole('button', { name: 'Rechazar cuenta' }).click()
  await expect(page.getByText('Esta decisión ya estaba registrada')).toBeVisible()
  expect(estado.desafios).toHaveLength(1)
  expect(estado.claves[1]).toBe(estado.claves[0])
  await capturar(page, 'c6-ya-registrada')
  await afirmarRed(estado.red, [{ estado: 503, metodo: 'POST', ruta: /\/cuentas-bancarias\/[^/]+\/verificacion-operador$/, codigo: 'AP-SIS-01', motivo: 'doble: entregas no responde (nivel límite, regla 65)' }])
})

test('inválido: la evidencia no sirve (422 AP-CU18-09): el error va al código, sin texto crudo, y se conserva lo escrito', async ({ page }) => {
  const estado = await abrir(page, [{ status: 422, body: { codigo: 'AP-CU18-09', mensaje: 'CRUDO', trazaId: 't' } }])
  await llenar(page, 'Es del titular: verificar')
  await page.getByRole('button', { name: 'Verificar cuenta' }).click()
  await page.getByRole('dialog').getByRole('button', { name: 'Verificar cuenta' }).click()
  await expect(page.getByText('El código ya no sirve para esta cuenta')).toBeVisible()
  await expect(page.getByText('CRUDO')).toHaveCount(0)
  await expect(page.getByLabel(ETIQUETA_CODIGO)).toHaveValue('')
  await expect(page.getByLabel('Qué revisaste para decidir')).toHaveValue(MOTIVO)
  await capturar(page, 'c7-evidencia-rechazada')
  expect(estado.cuerpos).toHaveLength(1)
  await afirmarRed(estado.red, [{ estado: 422, metodo: 'POST', ruta: /\/cuentas-bancarias\/[^/]+\/verificacion-operador$/, codigo: 'AP-CU18-09', motivo: 'doble: entregas rechaza la evidencia (nivel inválido, regla 65)' }])
})

test('correcto con correo (D39): pide el código para esa cuenta, el campo dice que llega por correo y verifica con CORREO', async ({ page }) => {
  const estado = await abrir(page, [{ status: 201, body: decidida('VERIFICADA', true, '2026-12-04T10:00:00Z') }], 'CORREO')
  await expect(page.getByTestId('datos-de-la-cuenta')).toContainText('Banco de prueba')
  await page.getByRole('radio', { name: 'Es del titular: verificar' }).check()
  await page.getByLabel('Qué revisaste para decidir').fill(MOTIVO)
  await page.getByRole('button', { name: 'Pedir el código' }).click()
  await expect(page.getByTestId('origen-del-codigo')).toContainText('Te enviamos un código a tu correo')
  await expect(page.getByRole('button', { name: 'Mandarme otro código' })).toBeVisible()
  await page.getByLabel('Código de 6 dígitos que te enviamos por correo').fill(CODIGO)
  await capturar(page, 'c8-codigo-por-correo')
  await page.getByRole('button', { name: 'Verificar cuenta' }).click()
  await page.getByRole('dialog').getByRole('button', { name: 'Verificar cuenta' }).click()
  await expect(page.getByText(/Cuenta verificada/)).toBeVisible()
  expect(estado.desafios).toHaveLength(1)
  expect(estado.verificaciones).toEqual([{ factor: { tipo: 'CORREO', valor: CODIGO } }])
  expect(estado.cuerpos).toEqual([{ decision: 'VERIFICADA', motivo: MOTIVO, evidenciaMfa: EVIDENCIA, huellaRevisada: HUELLA }])
  await afirmarRed(estado.red, [])
})

test('límite: la cuenta cambió desde que se miró (409 AP-CU18-20): lo dice y se decide con los datos nuevos', async ({ page }) => {
  const estado = await abrir(page, [{ status: 409, body: { codigo: 'AP-CU18-20', mensaje: 'CRUDO', trazaId: 't' } }, { status: 201, body: decidida('RECHAZADA', true) }])
  await page.setViewportSize({ width: 390, height: 700 })
  await llenar(page, 'Es del titular: verificar')
  await page.getByRole('button', { name: 'Verificar cuenta' }).click()
  await page.getByRole('dialog').getByRole('button', { name: 'Verificar cuenta' }).click()
  const aviso = page.locator('[data-foco=aviso]')
  await expect(aviso).toContainText('La cuenta cambió desde que la miraste')
  await expect(aviso).toBeFocused()
  await expect(aviso).toBeInViewport({ ratio: 1 })
  await page.screenshot({ path: `${CAPTURAS}/c9-aviso-390x700.png`, animations: 'disabled' })
  await expect(page.getByTestId('datos-de-la-cuenta')).toHaveCount(0)
  await capturar(page, 'c10-cambio')
  estado.vista = { ...VISTA, entidadFinanciera: 'Otro banco', tipoCuenta: 'CORRIENTE', moneda: 'USD', estado: 'EN_REVISION', huella: 'b2'.repeat(32), rechazoPrevio: { motivo: 'El extracto es de otro banco', entidadFinanciera: 'Banco de prueba', tipoCuenta: 'AHORRO', moneda: 'BOB' } }
  await page.getByRole('button', { name: 'Ver la cuenta' }).click()
  await expect(page.getByTestId('datos-de-la-cuenta')).toContainText('Otro banco')
  await expect(page.getByTestId('datos-de-la-cuenta')).toBeFocused()
  await expect(page.getByTestId('datos-de-la-cuenta').getByRole('heading', { name: 'La cuenta que vas a decidir' })).toBeInViewport({ ratio: 1 })
  await expect(page.getByTestId('rechazo-previo')).toContainText('El extracto es de otro banco')
  await expect(page.getByTestId('rechazo-previo').getByRole('listitem')).toHaveCount(3)
  await capturar(page, 'c11-rechazo-que-se-revisa')
  await page.getByRole('radio', { name: 'No es del titular: rechazar' }).check()
  await page.getByLabel(ETIQUETA_CODIGO).fill(CODIGO)
  await page.getByRole('button', { name: 'Rechazar cuenta' }).click()
  await page.getByRole('dialog').getByRole('button', { name: 'Rechazar cuenta' }).click()
  await expect(page.getByText('Cuenta rechazada')).toBeVisible()
  expect(estado.cuerpos.map((c) => (c as { huellaRevisada: string }).huellaRevisada)).toEqual([HUELLA, 'b2'.repeat(32)])
  await afirmarRed(estado.red, [{ estado: 409, metodo: 'POST', ruta: /\/cuentas-bancarias\/[^/]+\/verificacion-operador$/, codigo: 'AP-CU18-20', motivo: 'doble: la cuenta cambió (nivel límite, regla 65)' }])
})

test('la cola: primero la que más espera; en la propia y en la que rechazó dice por qué no la decide', async ({ page }) => {
  const red = vigilarRed(page)
  await abrirLista(page, 200, { items: COLA })
  await expect(page.getByText('Sin fecha registrada')).toBeVisible()
  await expect(page.getByRole('button', { name: /^Decidir/ })).toHaveCount(1)
  await expect(page.getByText('La rechazaste vos: la revisa otra persona')).toBeVisible()
  await expect(page.getByText('Es tu cuenta: la decide otra persona')).toBeVisible()
  await expect(page.getByLabel('Identificador de la cuenta')).toHaveCount(0)
  await capturar(page, 'l1-lista')
  await afirmarRed(red, [])
})

test('la cola vacía dice cuándo va a haber cuentas', async ({ page }) => {
  const red = vigilarRed(page)
  await abrirLista(page, 200, { items: [] })
  await expect(page.getByText('No hay cuentas por verificar')).toBeVisible()
  await capturar(page, 'l2-vacia')
  await afirmarRed(red, [])
})

test('la cola que falla no se ve vacía y se puede reintentar', async ({ page }) => {
  const red = vigilarRed(page)
  await abrirLista(page, 500, { codigo: 'AP-SIS-01', mensaje: 'CRUDO', trazaId: 't' })
  await expect(page.getByRole('button', { name: 'Volver a intentar' })).toBeVisible()
  await expect(page.getByText('No hay cuentas por verificar')).toHaveCount(0)
  await expect(page.getByText('CRUDO')).toHaveCount(0)
  await capturar(page, 'l3-error')
  await afirmarRed(red, [{ estado: 500, metodo: 'GET', ruta: /\/cuentas-bancarias\/por-verificar/, codigo: 'AP-SIS-01', motivo: 'doble: entregas falla al listar (regla 65)' }])
})
