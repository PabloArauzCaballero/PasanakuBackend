import { of } from 'rxjs'
import { describe, expect, it, vi } from 'vitest'
import { arnesDelDialogo, EVIDENCIA, GW } from './dialogo-de-acto.pruebas'

describe('DialogoDeActo · código por correo (factor de mensaje)', () => {
  const { backend: b, abrir, escribirMotivo, escribirCodigo, confirmar, VENCE } = arnesDelDialogo()
  const backend = { expectOne: (u: string) => b().expectOne(u), expectNone: (u: string) => b().expectNone(u) }
  it('correo: dice que el código llegó por correo, verifica con ese factor y ofrece reenviar', async () => {
    const accion = vi.fn(() => of('hecho'))
    const { f, el } = await abrir(accion, undefined, 'CORREO')
    expect(el.querySelector('[data-testid="origen-del-codigo"]')?.textContent).toContain('Te enviamos un código a tu correo')
    expect(el.textContent).not.toContain('aplicación de autenticación')
    expect(el.textContent).toContain('Mandarme otro código')
    escribirMotivo(el, 'Alta de la analista nueva')
    escribirCodigo(el, '481516')
    f.detectChanges()
    confirmar(el).click()
    const v = backend.expectOne(`${GW}/sesiones/desafios/d1/verificacion`)
    expect(v.request.body).toEqual({ factor: { tipo: 'CORREO', valor: '481516' } })
    v.flush({ evidencia: EVIDENCIA, expiraEn: VENCE(), jti: 'j1' })
    await f.whenStable()
    expect(accion).toHaveBeenCalledWith(EVIDENCIA, 'Alta de la analista nueva')
  })

  it('correo: un código equivocado gasta el desafío, así que se manda uno nuevo y se avisa en el campo', async () => {
    const { f, el } = await abrir(vi.fn(() => of('ok')), undefined, 'CORREO')
    escribirMotivo(el, 'Alta de la analista nueva')
    escribirCodigo(el, '000000')
    f.detectChanges()
    confirmar(el).click()
    backend.expectOne(`${GW}/sesiones/desafios/d1/verificacion`).flush({ codigo: 'AP-CU04-04', mensaje: 'CRUDO' }, { status: 422, statusText: 'x' })
    backend.expectOne(`${GW}/sesiones/desafios`).flush({ desafioId: 'd2', expiraEn: VENCE(), tipoDeFactor: 'CORREO' })
    await f.whenStable()
    f.detectChanges()
    expect(el.querySelector('ap-campo-otp [role="alert"]')?.textContent).toContain('Te enviamos uno nuevo')
    escribirCodigo(el, '123456')
    f.detectChanges()
    confirmar(el).click()
    backend.expectOne(`${GW}/sesiones/desafios/d2/verificacion`).flush({ evidencia: EVIDENCIA, expiraEn: VENCE(), jti: 'j2' })
    await f.whenStable()
    expect(f.componentInstance.abierto()).toBe(false)
  })

  it('correo: si el desafío no se pudo abrir al entrar, confirmar lo abre, manda el código y NO verifica el escrito antes', async () => {
    const accion = vi.fn(() => of('ok'))
    const { f, el } = await abrir(accion, undefined, null)
    backend.expectOne(`${GW}/sesiones/desafios`).flush({ codigo: 'AP-500', mensaje: 'x' }, { status: 503, statusText: 'x' })
    await f.whenStable()
    escribirMotivo(el, 'Alta de la analista nueva')
    escribirCodigo(el, '111111')
    f.detectChanges()
    confirmar(el).click()
    backend.expectOne(`${GW}/sesiones/desafios`).flush({ desafioId: 'd3', expiraEn: VENCE(), tipoDeFactor: 'CORREO' })
    backend.expectNone(`${GW}/sesiones/desafios/d3/verificacion`)
    await f.whenStable()
    f.detectChanges()
    expect(accion).not.toHaveBeenCalled()
    expect(el.querySelector('ap-campo-otp [role="alert"]')?.textContent).toContain('Te enviamos un código nuevo')
  })

  it('correo: «Mandarme otro código» abre un desafío nuevo', async () => {
    const { f, el } = await abrir(undefined, undefined, 'CORREO')
    ;(Array.from(el.querySelectorAll('button')).find((b) => b.textContent?.includes('Mandarme otro código')) as HTMLButtonElement).click()
    backend.expectOne(`${GW}/sesiones/desafios`).flush({ desafioId: 'd4', expiraEn: VENCE(), tipoDeFactor: 'CORREO' })
    await f.whenStable()
  })

  it('correo: dos toques seguidos en «Mandarme otro código» piden uno solo', async () => {
    const { f, el } = await abrir(undefined, undefined, 'CORREO')
    const otro = Array.from(el.querySelectorAll('button')).find((b) => b.textContent?.includes('Mandarme otro código')) as HTMLButtonElement
    otro.click()
    otro.click()
    backend.expectOne(`${GW}/sesiones/desafios`).flush({ desafioId: 'd5', expiraEn: VENCE(), tipoDeFactor: 'CORREO' })
    await f.whenStable()
  })
})
