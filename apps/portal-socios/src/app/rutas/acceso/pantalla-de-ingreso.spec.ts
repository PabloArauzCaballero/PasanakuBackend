import { TestBed } from '@angular/core/testing'
import { Router } from '@angular/router'
import { describe, expect, it, vi } from 'vitest'
import { configurar, estabilizar, fallar, pedido } from '../../../../pruebas/entorno'
import { error } from '../../../../pruebas/doble/comunes'
import { Sesion } from '../../nucleo/sesion'
import { PantallaDeIngreso } from './pantalla-de-ingreso'

async function montar() {
  const ctrl = configurar({ sinSesion: true })
  const f = TestBed.createComponent(PantallaDeIngreso)
  await estabilizar()
  const el = f.nativeElement as HTMLElement
  const escribir = async (etiqueta: string, valor: string) => {
    const input = [...el.querySelectorAll('input')].find((i) => i.labels?.[0]?.textContent?.includes(etiqueta)) ?? el.querySelector<HTMLInputElement>('input[autocomplete="one-time-code"]')!
    input.value = valor
    input.dispatchEvent(new Event('input'))
    await estabilizar()
  }
  const enviar = async () => {
    el.querySelector('form')!.dispatchEvent(new Event('submit', { cancelable: true }))
    await estabilizar()
  }
  return { ctrl, el, escribir, enviar }
}

describe('PantallaDeIngreso (CU-04 para el socio)', () => {
  it('límite · si la sesión se cortó estando adentro, lo dice; al salir uno mismo, no', async () => {
    const { el } = await montar()
    expect(el.textContent).not.toContain('Tu sesión terminó')
    const sesion = TestBed.inject(Sesion)
    sesion.abrir('token-sintetico')
    sesion.terminar()
    sesion.terminar() // dos pedidos rechazados a la vez
    await estabilizar()
    expect(el.textContent).toContain('Tu sesión terminó')
    sesion.abrir('token-sintetico')
    sesion.cerrar()
    await estabilizar()
    expect(el.textContent).not.toContain('Tu sesión terminó')
  })

  it('sin datos no envía y marca el campo correo', async () => {
    const { ctrl, el, enviar } = await montar()
    await enviar()
    ctrl.expectNone(() => true)
    expect(el.querySelector('input[type="email"]')!.getAttribute('aria-invalid')).toBe('true')
    expect(el.textContent).toContain('Escribí el correo con el que te invitaron.')
  })

  it('correo + clave → pide el código → con el código abre la sesión y va al portal', async () => {
    const { ctrl, el, escribir, enviar } = await montar()
    const navegar = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true)
    await escribir('Correo', 'persona@ejemplo.test')
    await escribir('Clave', 'clave-sintetica')
    await enviar()
    const r1 = pedido(ctrl, 'POST', '/sesiones')
    expect(r1.request.body).toMatchObject({ correo: 'persona@ejemplo.test', plataforma: 'WEB' })
    expect(r1.request.body.factor).toBeUndefined()
    r1.flush({ requiereFactorAdicional: true, dispositivoConfiable: false })
    await estabilizar()
    expect(el.textContent).toContain('Confirmá que sos vos')
    await escribir('Código', '123456')
    await enviar()
    const r2 = pedido(ctrl, 'POST', '/sesiones')
    expect(r2.request.body.factor).toEqual({ tipo: 'TOTP', valor: '123456' })
    r2.flush({ requiereFactorAdicional: false, dispositivoConfiable: true, tokenAcceso: 'acceso-sintetico' })
    await estabilizar()
    expect(TestBed.inject(Sesion).token()).toBe('acceso-sintetico')
    expect(navegar).toHaveBeenCalledWith('/')
  })

  it('AP-CU04-01 va al campo clave y el correo escrito se conserva', async () => {
    const { ctrl, el, escribir, enviar } = await montar()
    await escribir('Correo', 'persona@ejemplo.test')
    await escribir('Clave', 'mal')
    await enviar()
    fallar(pedido(ctrl, 'POST', '/sesiones'), 422, error('AP-CU04-01'))
    await estabilizar()
    const clave = el.querySelector<HTMLInputElement>('input[autocomplete="current-password"]')!
    expect(clave.getAttribute('aria-invalid')).toBe('true')
    expect(el.textContent).toContain('El correo o la clave no coinciden.')
    expect(el.querySelector<HTMLInputElement>('input[type="email"]')!.value).toBe('persona@ejemplo.test')
    expect(el.textContent).not.toContain('texto del servidor')
  })

  it('no hay doble envío: mientras espera, el botón queda bloqueado y un segundo envío no sale', async () => {
    const { ctrl, el, escribir, enviar } = await montar()
    await escribir('Correo', 'persona@ejemplo.test')
    await escribir('Clave', 'clave-sintetica')
    await enviar()
    await enviar()
    expect(ctrl.match((r) => r.url.endsWith('/sesiones'))).toHaveLength(1)
    expect(el.querySelector('button[type="submit"]')!.hasAttribute('disabled')).toBe(true)
  })

  it('sin servicio (503) explica que se puede reintentar y conserva lo escrito', async () => {
    const { ctrl, el, escribir, enviar } = await montar()
    await escribir('Correo', 'persona@ejemplo.test')
    await escribir('Clave', 'clave-sintetica')
    await enviar()
    fallar(pedido(ctrl, 'POST', '/sesiones'), 503, {})
    await estabilizar()
    expect(el.textContent).toContain('no está disponible en este momento')
    expect(el.textContent).toContain('Lo que escribiste sigue acá.')
  })
})
