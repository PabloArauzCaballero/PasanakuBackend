import { TestBed } from '@angular/core/testing'
import { Router } from '@angular/router'
import { RouterTestingHarness } from '@angular/router/testing'
import { describe, expect, it } from 'vitest'
import { configurar, estabilizar, fallar, pedido } from '../../../../pruebas/entorno'
import { error } from '../../../../pruebas/doble/comunes'
import { PantallaDeInvitacion } from './pantalla-de-invitacion'

const CONSULTA = { alcance: 'INVITACION_SOCIO', nombres: 'Persona', venceEn: '2026-12-08T00:00:00Z', requiereClaveActual: false, requiereFactor: true }
const FACTOR = { factorId: '77770000-0000-4000-8000-000000000001', semilla: 'SEMILLASINTETICA', uriOtpauth: 'otpauth://totp/AportaYa:sintetico?secret=SEMILLASINTETICA' }

async function abrir(url: string) {
  const ctrl = configurar({ sinSesion: true, rutas: [{ path: 'invitacion', component: PantallaDeInvitacion }, { path: 'ingreso', children: [] }] })
  const harness = await RouterTestingHarness.create(url)
  await estabilizar()
  const el = harness.routeNativeElement as HTMLElement
  const escribir = async (selector: string, valor: string, indice = 0) => {
    const i = el.querySelectorAll<HTMLInputElement>(selector)[indice]!
    i.value = valor
    i.dispatchEvent(new Event('input'))
    await estabilizar()
  }
  const enviar = async () => {
    el.querySelector('form')!.dispatchEvent(new Event('submit', { cancelable: true }))
    await estabilizar()
  }
  return { ctrl, el, escribir, enviar }
}

describe('PantallaDeInvitacion (CU-145, enlace → autenticador → clave)', () => {
  it('sin token en el enlace dice que no sirve y no llama a nadie', async () => {
    const { ctrl, el } = await abrir('/invitacion')
    ctrl.expectNone(() => true)
    expect(el.textContent).toContain('Esta invitación no se puede usar')
  })

  it('camino completo: el token sale de la URL, va en el cuerpo y termina en «Listo»', async () => {
    const { ctrl, el, escribir, enviar } = await abrir('/invitacion#token=tok-sintetico')
    const consulta = pedido(ctrl, 'POST', '/cuenta/invitacion/consultar')
    expect(consulta.request.body).toEqual({ token: 'tok-sintetico' })
    expect(TestBed.inject(Router).url).not.toContain('tok-sintetico')
    consulta.flush(CONSULTA)
    await estabilizar()
    expect(el.textContent).toContain('Hola, Persona.')
    ;[...el.querySelectorAll('button')].find((b) => b.textContent?.includes('Generar mi código QR'))!.click()
    await estabilizar()
    pedido(ctrl, 'POST', '/cuenta/invitacion/factor').flush(FACTOR)
    await estabilizar()
    expect(el.querySelector('ap-codigo-qr')).not.toBeNull()
    await escribir('input[autocomplete="one-time-code"]', '654321')
    await escribir('input[autocomplete="new-password"]', 'una-clave-larga-sintetica', 0)
    await escribir('input[autocomplete="new-password"]', 'una-clave-larga-sintetica', 1)
    await enviar()
    const completar = pedido(ctrl, 'POST', '/cuenta/invitacion/completar')
    expect(completar.request.body).toEqual({ token: 'tok-sintetico', claveNueva: 'una-clave-larga-sintetica', factorId: FACTOR.factorId, codigo: '654321' })
    completar.flush({ alcance: 'INVITACION_SOCIO', sesionesCerradas: 0 })
    await estabilizar()
    expect(el.textContent).toContain('Tu acceso al portal quedó activo.')
  })

  it('un token vencido o usado (AP-CU09-04) se explica igual que uno falso', async () => {
    const { ctrl, el } = await abrir('/invitacion#token=viejo')
    fallar(pedido(ctrl, 'POST', '/cuenta/invitacion/consultar'), 422, error('AP-CU09-04'))
    await estabilizar()
    expect(el.textContent).toContain('Este enlace ya no sirve')
  })

  it('sin servicio ofrece reintentar con el mismo enlace', async () => {
    const { ctrl, el } = await abrir('/invitacion#token=tok')
    fallar(pedido(ctrl, 'POST', '/cuenta/invitacion/consultar'), 503, {})
    await estabilizar()
    expect(el.textContent).toContain('No pudimos revisar tu invitación')
    ;[...el.querySelectorAll('button')].find((b) => b.textContent?.includes('Volver a intentar'))!.click()
    await estabilizar()
    expect(pedido(ctrl, 'POST', '/cuenta/invitacion/consultar').request.body).toEqual({ token: 'tok' })
  })

  it('la clave rechazada por el servidor (AP-CU09-02) se marca en su campo', async () => {
    const { ctrl, el, escribir, enviar } = await abrir('/invitacion#token=tok')
    pedido(ctrl, 'POST', '/cuenta/invitacion/consultar').flush({ ...CONSULTA, requiereFactor: false })
    await estabilizar()
    await escribir('input[autocomplete="new-password"]', 'clave-sintetica-123', 0)
    await escribir('input[autocomplete="new-password"]', 'clave-sintetica-123', 1)
    await enviar()
    fallar(pedido(ctrl, 'POST', '/cuenta/invitacion/completar'), 422, error('AP-CU09-02'))
    await estabilizar()
    expect(el.querySelectorAll('input[autocomplete="new-password"]')[0]!.getAttribute('aria-invalid')).toBe('true')
    expect(el.textContent).toContain('Esa clave no sirve')
  })
})
