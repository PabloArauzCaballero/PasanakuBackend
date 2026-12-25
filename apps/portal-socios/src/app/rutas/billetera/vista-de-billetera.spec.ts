import { TestBed } from '@angular/core/testing'
import { describe, expect, it } from 'vitest'
import { configurar, estabilizar, fallar, pedido, socioFijo } from '../../../../pruebas/entorno'
import { error, NO_IMPLEMENTADO, SOCIO_A } from '../../../../pruebas/doble/comunes'
import { billetera, movimientos, retiros } from '../../../../pruebas/doble/nucleo'
import type { Rol } from '../../nucleo/roles'
import { noEsCero, VistaDeBilletera } from './vista-de-billetera'
import { ESTADO_DE_RETIRO, rotuloDe } from '../comun/estados'

const B = `/billeteras-de-socio/${SOCIO_A}`

async function montar(rol: Rol = 'ADMIN', habilitados = true) {
  const ctrl = configurar({ providers: [socioFijo(rol, habilitados)] })
  const f = TestBed.createComponent(VistaDeBilletera)
  await estabilizar()
  return { ctrl, el: f.nativeElement as HTMLElement }
}
async function servir(ctrl: ReturnType<typeof configurar>, b: object, m: object, r: object) {
  pedido(ctrl, 'GET', B).flush(b)
  pedido(ctrl, 'GET', `${B}/movimientos`).flush(m)
  pedido(ctrl, 'GET', `${B}/retiros`).flush(r)
  await estabilizar()
}

describe('Billetera (CU-148)', () => {
  it('noEsCero no usa punto flotante', () => {
    expect(noEsCero('0.00')).toBe(false)
    expect(noEsCero('0.01')).toBe(true)
    expect(noEsCero('-120.50')).toBe(true)
  })

  it('cargando → tres esqueletos con nombre (saldos, movimientos, retiros)', async () => {
    const { el } = await montar()
    expect(el.querySelectorAll('ap-esqueleto').length).toBe(3)
  })

  it('datos: Disponible, Por liberar y En retiro tal como llegan, con «Procesando» y la cuenta verificada', async () => {
    const { ctrl, el } = await montar()
    await servir(ctrl, billetera.ok, movimientos.ok, retiros.ok)
    const kpis = [...el.querySelectorAll('ap-tarjeta-kpi')]
    expect(kpis.map((k) => k.getAttribute('aria-label'))).toEqual(['Disponible', 'Por liberar', 'En retiro'])
    expect(kpis[0]!.textContent).toContain('Bs 1.840,50')
    expect(el.textContent).toContain('Procesando')
    expect(kpis[2]!.textContent, 'sin prometer un plazo').toContain('lo enviamos a tu banco')
    expect(rotuloDe(ESTADO_DE_RETIRO, 'AUTORIZADA').texto).toBe(rotuloDe(ESTADO_DE_RETIRO, 'EN_PROCESO').texto)
    expect(el.textContent).toContain('****4321')
    expect(el.textContent).toContain('Verificada')
    expect(el.querySelectorAll('tbody tr')).toHaveLength(4)
    expect(el.textContent).toContain('Venta liberada')
  })

  it('límite: saldo en cero, sin cuenta y listas vacías orientan', async () => {
    const { ctrl, el } = await montar()
    await servir(ctrl, billetera.cero, movimientos.vacio, retiros.vacio)
    expect(el.textContent).toContain('Sin retiros en curso')
    expect(el.textContent).not.toContain('Procesando')
    expect(el.textContent).toContain('Todavía no hay una cuenta bancaria')
    expect(el.textContent).toContain('Todavía no hay movimientos')
    expect(el.textContent).toContain('Todavía no hiciste retiros')
  })

  it('cuenta en enfriamiento: lo explica con la fecha', async () => {
    const { ctrl, el } = await montar()
    await servir(ctrl, billetera.enEnfriamiento, movimientos.vacio, retiros.vacio)
    expect(el.textContent).toContain('los retiros se habilitan desde el')
  })

  it('con el período de seguridad ya cumplido no dice que haya que esperar', async () => {
    const { ctrl, el } = await montar()
    const cuentaBancaria = { ...billetera.enEnfriamiento.cuentaBancaria!, bloqueadoHasta: '2020-01-01T00:00:00Z' }
    await servir(ctrl, { ...billetera.enEnfriamiento, cuentaBancaria }, movimientos.vacio, retiros.vacio)
    expect(el.textContent).toContain('Verificada')
    expect(el.textContent).not.toContain('cambió hace poco')
  })

  it('ADMIN con retiros habilitados ve «Retirar»; VENTAS y retiros deshabilitados, no', async () => {
    let m = await montar('ADMIN', true)
    expect(m.el.querySelector('a[href="/retirar"]')).not.toBeNull()
    TestBed.resetTestingModule()
    m = await montar('VENTAS')
    expect(m.el.querySelector('a[href="/retirar"]')).toBeNull()
    TestBed.resetTestingModule()
    m = await montar('ADMIN', false)
    expect(m.el.querySelector('a[href="/retirar"]')).toBeNull()
  })

  it('errores: 403 AP-CU148-01 explicado y 501 «todavía no disponible», cada bloque por su cuenta', async () => {
    const { ctrl, el } = await montar()
    fallar(pedido(ctrl, 'GET', B), 403, error('AP-CU148-01'))
    fallar(pedido(ctrl, 'GET', `${B}/movimientos`), 501, NO_IMPLEMENTADO)
    pedido(ctrl, 'GET', `${B}/retiros`).flush(retiros.ok)
    await estabilizar()
    expect(el.textContent).toContain('Tu rol no puede ver las ventas ni la billetera')
    expect(el.textContent).toContain('todavía no está disponible')
    expect(el.textContent).toContain('Procesando')
  })

  describe('listas con cursor (R0-637 H2: nada se corta en silencio)', () => {
    const filas = (el: HTMLElement, id: string) => el.querySelector(`section[aria-labelledby="${id}"]`)!.querySelectorAll('tbody tr').length
    const verMas = (el: HTMLElement, texto: string) => [...el.querySelectorAll('button')].find((b) => b.textContent?.includes(texto))

    it('50 movimientos con cursor → «Ver más movimientos» pide el cursor y agrega la página siguiente', async () => {
      const { ctrl, el } = await montar()
      await servir(ctrl, billetera.ok, movimientos.llena, retiros.ok)
      expect(filas(el, 'titulo-movimientos')).toBe(50)
      verMas(el, 'Ver más movimientos')!.click()
      await estabilizar()
      const req = pedido(ctrl, 'GET', `${B}/movimientos`)
      expect(req.request.urlWithParams).toContain('cursor=cursor-sintetico-2')
      req.flush(movimientos.segunda)
      await estabilizar()
      expect(filas(el, 'titulo-movimientos')).toBe(52)
      expect(verMas(el, 'Ver más movimientos')).toBeUndefined()
    })

    it('si falla la página siguiente, la primera se conserva y se puede volver a pedir', async () => {
      const { ctrl, el } = await montar()
      await servir(ctrl, billetera.ok, movimientos.llena, retiros.ok)
      verMas(el, 'Ver más movimientos')!.click()
      await estabilizar()
      fallar(pedido(ctrl, 'GET', `${B}/movimientos`), 503, error('X'))
      await estabilizar()
      expect(filas(el, 'titulo-movimientos')).toBe(50)
      expect(el.querySelector('section[aria-labelledby="titulo-movimientos"] [role="alert"]')?.textContent).toContain('no está disponible en este momento')
      expect(verMas(el, 'Ver más movimientos')).toBeDefined()
    })

    it('retiros: 50 con cursor → «Ver más retiros» agrega la página siguiente', async () => {
      const { ctrl, el } = await montar()
      await servir(ctrl, billetera.ok, movimientos.ok, retiros.llena)
      expect(filas(el, 'titulo-retiros')).toBe(50)
      verMas(el, 'Ver más retiros')!.click()
      await estabilizar()
      pedido(ctrl, 'GET', `${B}/retiros`).flush(retiros.segunda)
      await estabilizar()
      expect(filas(el, 'titulo-retiros')).toBe(51)
    })
  })

  describe('errores accionables (R0-637 H8)', () => {
    const botonReintentar = (el: Element) => [...el.querySelectorAll('button')].filter((b) => b.textContent?.includes('Volver a intentar'))

    it('403 sin «Volver a intentar» y con salida a Analítica; un 503 sí ofrece reintentar', async () => {
      const { ctrl, el } = await montar()
      fallar(pedido(ctrl, 'GET', B), 403, error('AP-CU148-01'))
      fallar(pedido(ctrl, 'GET', `${B}/movimientos`), 503, error('X'))
      pedido(ctrl, 'GET', `${B}/retiros`).flush(retiros.ok)
      await estabilizar()
      expect(botonReintentar(el)).toHaveLength(1)
      expect(botonReintentar(el.querySelector('section[aria-labelledby="titulo-movimientos"]')!)).toHaveLength(1)
      expect(el.querySelector('a[href="/analitica"]')?.textContent).toContain('Ir a Analítica')
    })

    it('las tres lecturas en 501: un único estado de error, no tres apilados', async () => {
      const { ctrl, el } = await montar()
      fallar(pedido(ctrl, 'GET', B), 501, NO_IMPLEMENTADO)
      fallar(pedido(ctrl, 'GET', `${B}/movimientos`), 501, NO_IMPLEMENTADO)
      fallar(pedido(ctrl, 'GET', `${B}/retiros`), 501, NO_IMPLEMENTADO)
      await estabilizar()
      expect(el.querySelectorAll('ap-estado-de-error')).toHaveLength(1)
      expect(botonReintentar(el)).toHaveLength(0)
      expect(el.textContent).toContain('Mientras tanto, podés seguir con el resto del portal')
    })
  })
})
