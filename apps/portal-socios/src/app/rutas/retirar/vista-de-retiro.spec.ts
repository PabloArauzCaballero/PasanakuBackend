import { TestBed } from '@angular/core/testing'
import { describe, expect, it } from 'vitest'
import { configurar, estabilizar, fallar, pedido, socioFijo } from '../../../../pruebas/entorno'
import { error, NO_IMPLEMENTADO, SOCIO_A } from '../../../../pruebas/doble/comunes'
import { billetera, desafio, evidencia, retiro } from '../../../../pruebas/doble/nucleo'
import type { Rol } from '../../nucleo/roles'
import { VistaDeRetiro } from './vista-de-retiro'

const BILLETERA = `/billeteras-de-socio/${SOCIO_A}`
const RETIROS = `${BILLETERA}/retiros`
const DESAFIOS = '/sesiones/desafios'
const VERIFICACION = `${DESAFIOS}/${desafio.desafioId}/verificacion`

async function montar(b: object | null = billetera.ok, rol: Rol = 'ADMIN', habilitados = true) {
  const ctrl = configurar({ providers: [socioFijo(rol, habilitados)] })
  const f = TestBed.createComponent(VistaDeRetiro)
  await estabilizar()
  if (b) pedido(ctrl, 'GET', BILLETERA).flush(b)
  await estabilizar()
  return { ctrl, el: f.nativeElement as HTMLElement }
}
const boton = (el: Element, texto: string) => [...el.querySelectorAll('button')].find((b) => b.textContent?.trim().startsWith(texto)) as HTMLButtonElement | undefined
async function escribirMonto(el: HTMLElement, valor: string) {
  const input = el.querySelector<HTMLInputElement>('ap-campo-monto input')!
  input.value = valor
  input.dispatchEvent(new Event('input'))
  await estabilizar()
}
async function escribirCodigo(el: HTMLElement, codigo: string) {
  const inputs = [...el.querySelectorAll<HTMLInputElement>('ap-campo-otp input')]
  if (inputs.length === 1) {
    inputs[0]!.value = codigo
    inputs[0]!.dispatchEvent(new Event('input'))
  } else codigo.split('').forEach((d, i) => { inputs[i]!.value = d; inputs[i]!.dispatchEvent(new Event('input')) })
  await estabilizar()
}
/** Paso 1 con 500,00 → desafío abierto → paso 2. */
async function hastaElCodigo(el: HTMLElement, ctrl: ReturnType<typeof configurar>) {
  await escribirMonto(el, '500,00')
  boton(el, 'Continuar')!.click()
  await estabilizar()
  const req = pedido(ctrl, 'POST', DESAFIOS)
  expect(req.request.body).toEqual({ proposito: 'RETIRO' })
  req.flush(desafio)
  await estabilizar()
}

describe('Retirar con segundo factor (CU-149)', () => {
  it('oculto si los retiros no están habilitados o el rol no es ADMIN: lo explica y no pide nada', async () => {
    const { ctrl, el } = await montar(null, 'ADMIN', false)
    ctrl.expectNone((r) => r.url.includes('/billeteras-de-socio/'))
    expect(el.textContent).toContain('Los retiros todavía no están habilitados')
    TestBed.resetTestingModule()
    const ventas = await montar(null, 'VENTAS')
    ventas.ctrl.expectNone((r) => r.url.includes('/billeteras-de-socio/'))
    expect(boton(ventas.el, 'Continuar')).toBeUndefined()
  })

  it('cargando → esqueleto; datos: disponible con el componente de dinero y la cuenta enmascarada', async () => {
    const { el: cargando } = await montar(null)
    expect(cargando.querySelector('ap-esqueleto')).not.toBeNull()
    TestBed.resetTestingModule()
    const { el } = await montar()
    expect(el.querySelector('ap-tarjeta-kpi ap-monto')).not.toBeNull()
    expect(el.querySelector('ap-cuenta-enmascarada')!.getAttribute('aria-label')).toBe('Banco Sintético terminada en 4321')
  })

  it('explica antes de intentar: cuenta en período de seguridad, sin verificar o sin saldo', async () => {
    for (const [b, texto] of [[billetera.enEnfriamiento, 'cambió hace poco'], [billetera.sinCuentaVerificada, 'está verificando la cuenta'], [billetera.cero, 'Pedile a Operaciones que la registre']] as const) {
      TestBed.resetTestingModule()
      const { el } = await montar(b)
      expect(el.textContent).toContain(texto)
      expect(boton(el, 'Continuar')).toBeUndefined()
    }
  })

  it('un monto mayor al disponible se marca en su campo sin abrir el desafío; «Retirar todo» completa el disponible', async () => {
    const { ctrl, el } = await montar()
    await escribirMonto(el, '2.000,00')
    boton(el, 'Continuar')!.click()
    await estabilizar()
    ctrl.expectNone((r) => r.method === 'POST')
    expect(el.querySelector('ap-campo-monto')!.textContent).toContain('Es más de lo que tenés disponible')
    boton(el, 'Retirar todo el disponible')!.click()
    await estabilizar()
    expect(el.querySelector<HTMLInputElement>('ap-campo-monto input')!.value).toBe('1840.50')
  })

  it('camino completo: desafío de RETIRO (contrato v1, sin atadura) → código → retiro con la evidencia y Idempotency-Key, sin doble envío', async () => {
    const { ctrl, el } = await montar()
    await hastaElCodigo(el, ctrl)
    await escribirCodigo(el, '123456')
    boton(el, 'Confirmar retiro')?.click()
    await estabilizar()
    const ver = pedido(ctrl, 'POST', VERIFICACION)
    expect(ver.request.body).toEqual({ factor: { tipo: 'TOTP', valor: '123456' } })
    expect(boton(el, 'Retirando')!.disabled).toBe(true)
    ver.flush(evidencia)
    await estabilizar()
    const req = pedido(ctrl, 'POST', RETIROS)
    expect(req.request.body).toEqual({ monto: { monto: '500.00', moneda: 'BOB' }, evidenciaMfa: evidencia.evidencia })
    expect(req.request.headers.get('Idempotency-Key')).toBeTruthy()
    boton(el, 'Retirando')!.click()
    await estabilizar()
    ctrl.expectNone((r) => r.url.endsWith('/retiros') && r !== req.request)
    req.flush(retiro)
    await estabilizar()
    expect(el.textContent).toContain('Pedimos tu retiro')
    expect(el.textContent).toContain('Procesando')
    expect(el.textContent).toContain('Llega a tu cuenta')
  })

  it('tras confirmar, el disponible se vuelve a leer solo; si esa lectura falla, el comprobante sigue a la vista y el saldo viejo no', async () => {
    for (const falla of [false, true]) {
      TestBed.resetTestingModule()
      const { ctrl, el } = await montar()
      await hastaElCodigo(el, ctrl)
      await escribirCodigo(el, '123456')
      boton(el, 'Confirmar retiro')?.click()
      await estabilizar()
      pedido(ctrl, 'POST', VERIFICACION).flush(evidencia)
      await estabilizar()
      pedido(ctrl, 'POST', RETIROS).flush(retiro)
      await estabilizar()
      const relectura = pedido(ctrl, 'GET', BILLETERA)
      if (falla) fallar(relectura, 503, error('AP-CU148-02'))
      else relectura.flush({ ...billetera.ok, disponible: { monto: '1340.50', moneda: 'BOB' } })
      await estabilizar()
      expect(el.textContent).toContain('Pedimos tu retiro')
      expect(el.textContent).not.toMatch(/1\.?840,50/)
      if (!falla) expect(el.querySelector('ap-tarjeta-kpi')!.textContent).toMatch(/1\.?340,50/)
      ctrl.expectNone((r) => r.method === 'GET' && r.url.endsWith(BILLETERA))
    }
  })

  it('D5: el segundo factor se pide en TODO retiro, sin umbral: hasta un monto mínimo abre el desafío de RETIRO y manda la evidencia', async () => {
    const { ctrl, el } = await montar()
    await escribirMonto(el, '0,01')
    boton(el, 'Continuar')!.click()
    await estabilizar()
    pedido(ctrl, 'POST', DESAFIOS).flush(desafio)
    await estabilizar()
    await escribirCodigo(el, '123456')
    boton(el, 'Confirmar retiro')?.click()
    await estabilizar()
    pedido(ctrl, 'POST', VERIFICACION).flush(evidencia)
    await estabilizar()
    const req = pedido(ctrl, 'POST', RETIROS)
    expect(req.request.body).toEqual({ monto: { monto: '0.01', moneda: 'BOB' }, evidenciaMfa: evidencia.evidencia })
    req.flush(retiro)
    await estabilizar()
  })

  it('código equivocado (AP-CU04-04): error en el campo del código y no se pide el retiro', async () => {
    const { ctrl, el } = await montar()
    await hastaElCodigo(el, ctrl)
    await escribirCodigo(el, '000000')
    boton(el, 'Confirmar retiro')?.click()
    await estabilizar()
    fallar(pedido(ctrl, 'POST', VERIFICACION), 422, error('AP-CU04-04'))
    await estabilizar()
    ctrl.expectNone((r) => r.url.endsWith('/retiros'))
    expect(el.querySelector('ap-campo-otp')!.textContent).toContain('Ese código no coincide o ya venció')
  })

  it('sin respuesta (503): el reintento reusa la MISMA Idempotency-Key y la MISMA evidencia, sin pedir otro código', async () => {
    const { ctrl, el } = await montar()
    await hastaElCodigo(el, ctrl)
    await escribirCodigo(el, '123456')
    boton(el, 'Confirmar retiro')?.click()
    await estabilizar()
    pedido(ctrl, 'POST', VERIFICACION).flush(evidencia)
    await estabilizar()
    const primero = pedido(ctrl, 'POST', RETIROS)
    const clave = primero.request.headers.get('Idempotency-Key')
    fallar(primero, 503, error('AP-CU148-02'))
    await estabilizar()
    expect(el.textContent).toContain('no se retira dos veces')
    boton(el, 'Confirmar retiro')!.click()
    await estabilizar()
    ctrl.expectNone((r) => r.url.endsWith('/verificacion'))
    const segundo = pedido(ctrl, 'POST', RETIROS)
    expect(segundo.request.headers.get('Idempotency-Key')).toBe(clave)
    expect(segundo.request.body.evidenciaMfa).toBe(evidencia.evidencia)
    segundo.flush(retiro)
    await estabilizar()
    expect(el.textContent).toContain('Pedimos tu retiro')
  })

  it('saldo insuficiente (AP-CU11-01) vuelve al paso del monto con el error en su campo', async () => {
    const { ctrl, el } = await montar()
    await hastaElCodigo(el, ctrl)
    await escribirCodigo(el, '123456')
    boton(el, 'Confirmar retiro')?.click()
    await estabilizar()
    pedido(ctrl, 'POST', VERIFICACION).flush(evidencia)
    await estabilizar()
    fallar(pedido(ctrl, 'POST', RETIROS), 422, error('AP-CU11-01'))
    await estabilizar()
    expect(el.querySelector('ap-campo-monto')!.textContent).toContain('El monto supera tu saldo disponible')
    expect(el.querySelector<HTMLInputElement>('ap-campo-monto input')!.value).toBe('500,00')
  })

  it('error 501 al leer la billetera → «todavía no disponible»', async () => {
    const { ctrl, el } = await montar(null)
    fallar(pedido(ctrl, 'GET', BILLETERA), 501, NO_IMPLEMENTADO)
    await estabilizar()
    expect(el.textContent).toContain('todavía no está disponible')
  })
})
