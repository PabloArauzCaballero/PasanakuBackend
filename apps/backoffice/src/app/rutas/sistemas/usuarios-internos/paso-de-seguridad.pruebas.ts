import type { HttpTestingController } from '@angular/common/http/testing'
import { expect } from 'vitest'

export const EVIDENCIA_DE_PRUEBA = 'e'.repeat(40)

export function escribirCodigoDePrueba(dialogo: Element, codigo = '123456'): void {
  const campo = dialogo.querySelector<HTMLInputElement>('ap-campo-otp input')!
  campo.value = codigo
  campo.dispatchEvent(new Event('input'))
}

/**
 * Step-up v2 (B-59, H5.S1.M4): el desafío va atado al acto de gobierno y a lo que toca (`identidad.yaml` 1.1.0):
 * `aud = aportaya-identidad`, sin monto ni moneda, y `recurso` (en minúsculas) salvo en las altas.
 *
 * Two steps: the dialog opens a challenge when it opens; if that answer never came, confirming opens another. Every
 * pending challenge is answered (TOTP) and the code is verified against the last one.
 */
export function verificarPasoDeSeguridad(http: HttpTestingController, gateway: string, atadura: { acto: string; recurso?: string }): void {
  const desafios = http.match(`${gateway}/sesiones/desafios`)
  expect(desafios.length).toBeGreaterThan(0)
  const recurso = atadura.recurso === undefined ? {} : { recurso: atadura.recurso.toLowerCase() }
  const vence = new Date(Date.now() + 5 * 60_000).toISOString()
  desafios.forEach((d, i) => {
    expect(d.request.body).toEqual({ proposito: 'ADMIN', audiencia: 'aportaya-identidad', acto: atadura.acto, ...recurso })
    d.flush({ desafioId: i === desafios.length - 1 ? 'd1' : `d0-${i}`, expiraEn: vence, tipoDeFactor: 'TOTP' })
  })
  const verificacion = http.expectOne(`${gateway}/sesiones/desafios/d1/verificacion`)
  expect(verificacion.request.body).toEqual({ factor: { tipo: 'TOTP', valor: '123456' } })
  verificacion.flush({ evidencia: EVIDENCIA_DE_PRUEBA, expiraEn: vence, jti: 'j1' })
}

/** Answers the challenge a dialog opens when it opens (TOTP), for tests that open it and do not confirm. */
export function atenderDesafioAlAbrir(http: HttpTestingController, gateway: string): void {
  for (const d of http.match(`${gateway}/sesiones/desafios`)) d.flush({ desafioId: 'd0', expiraEn: new Date(Date.now() + 5 * 60_000).toISOString(), tipoDeFactor: 'TOTP' })
}
