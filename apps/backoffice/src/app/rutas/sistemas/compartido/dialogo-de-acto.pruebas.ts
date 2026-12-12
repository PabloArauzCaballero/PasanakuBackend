import { provideHttpClient, withInterceptors } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { Component, provideZonelessChangeDetection, signal } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { of, type Observable } from 'rxjs'
import { afterEach, beforeEach, expect } from 'vitest'
import { GATEWAY } from '../../../nucleo/gateway'
import { erroresInterceptor } from '../../../nucleo/errores.interceptor'
import { idempotenciaInterceptor, olvidarIntentos } from '../../../nucleo/idempotencia.interceptor'
import type { AtaduraSinMonto } from '../dominio/paso-de-seguridad-v2'
import { DialogoDeActo } from './dialogo-de-acto'

export const GW = 'http://gw/api/v1'
export const EVIDENCIA = 'e'.repeat(40)
export const OPERADOR = '5A0C38BF-2985-4B9D-87C9-332257D1445C'

@Component({
  selector: 'ap-anfitrion',
  imports: [DialogoDeActo],
  template: `<ap-dialogo-de-acto titulo="Suspender" textoDeConfirmar="Suspender" efecto="Se revocan todos sus roles." [accion]="accion" [atadura]="atadura" [(abierto)]="abierto" (completado)="hecho.set($event)" />`,
})
export class Anfitrion {
  abierto = signal(true)
  hecho = signal<unknown>(null)
  atadura: AtaduraSinMonto = { acto: 'DAR_DE_BAJA_OPERADOR', recurso: OPERADOR }
  accion: (evidencia: string, motivo: string) => Observable<unknown> = () => of('ok')
}

/** Test bed for `DialogoDeActo`: registers its hooks in the calling `describe` and returns the helpers. */
export function arnesDelDialogo() {
  let backend!: HttpTestingController
  beforeEach(() => {
    olvidarIntentos()
    TestBed.configureTestingModule({ providers: [provideZonelessChangeDetection(), provideHttpClient(withInterceptors([idempotenciaInterceptor, erroresInterceptor])), provideHttpClientTesting(), { provide: GATEWAY, useValue: GW }] })
    backend = TestBed.inject(HttpTestingController)
  })
  afterEach(() => backend.verify())

  const VENCE = () => new Date(Date.now() + 5 * 60_000).toISOString()
  /** The dialog opens its challenge on open; `factor` is what identity answers (null = the challenge is left pending). */
  async function abrir(accion?: Anfitrion['accion'], atadura?: AtaduraSinMonto, factor: 'TOTP' | 'CORREO' | null = 'TOTP') {
    const f = TestBed.createComponent(Anfitrion)
    if (accion) f.componentInstance.accion = accion
    if (atadura) f.componentInstance.atadura = atadura
    f.detectChanges()
    if (factor) backend.expectOne(`${GW}/sesiones/desafios`).flush({ desafioId: 'd1', expiraEn: VENCE(), tipoDeFactor: factor })
    await f.whenStable()
    f.detectChanges()
    const el = f.nativeElement as HTMLElement
    return { f, el }
  }
  const escribirMotivo = (el: HTMLElement, texto: string) => {
    const t = el.querySelector('textarea') as HTMLTextAreaElement
    t.value = texto
    t.dispatchEvent(new Event('input'))
  }
  const escribirCodigo = (el: HTMLElement, codigo: string) => {
    const i = el.querySelector('ap-campo-otp input') as HTMLInputElement
    i.value = codigo
    i.dispatchEvent(new Event('input'))
  }
  const confirmar = (el: HTMLElement) => (Array.from(el.querySelectorAll('button')).find((b) => b.textContent?.trim() === 'Suspender') as HTMLButtonElement)
  /** Answers the verification; `abre` when no live challenge is left (spent) and confirming opens a new one first. */
  const responderStepUp = (abre = false) => {
    let id = 'd1'
    if (abre) {
      const desafio = backend.expectOne(`${GW}/sesiones/desafios`)
      // Step-up v2 (H5.S1.M4): el desafío va atado al acto y a lo que toca, con la audiencia de identidad y sin monto.
      expect(desafio.request.body).toEqual({ proposito: 'ADMIN', audiencia: 'aportaya-identidad', acto: 'DAR_DE_BAJA_OPERADOR', recurso: OPERADOR.toLowerCase() })
      desafio.flush({ desafioId: 'd2', expiraEn: VENCE(), tipoDeFactor: 'TOTP' })
      id = 'd2'
    }
    const v = backend.expectOne(`${GW}/sesiones/desafios/${id}/verificacion`)
    expect(v.request.body).toEqual({ factor: { tipo: 'TOTP', valor: expect.stringMatching(/^\d{6}$/) } })
    v.flush({ evidencia: EVIDENCIA, expiraEn: VENCE(), jti: 'j1' })
  }

  return { backend: () => backend, VENCE, abrir, escribirMotivo, escribirCodigo, confirmar, responderStepUp }
}
