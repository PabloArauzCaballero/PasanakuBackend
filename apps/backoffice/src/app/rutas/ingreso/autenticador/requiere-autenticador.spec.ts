import { provideHttpClient, withInterceptors } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { provideRouter, UrlSegment, UrlTree, type Route } from '@angular/router'
import { firstValueFrom, isObservable, of, type Observable } from 'rxjs'
import { beforeEach, describe, expect, it } from 'vitest'
import { erroresInterceptor } from '../../../nucleo/errores.interceptor'
import { GATEWAY } from '../../../nucleo/gateway'
import { Sesion } from '../../../nucleo/sesion'
import { requiereAutenticador } from './requiere-autenticador'

const GW = 'https://gateway.test/api/v1'
const ESTADO = `${GW}/sesion/factores/totp`
const token = (sub: string) => `x.${btoa(JSON.stringify({ permisos: [], rol: 'oficial', sub })).replace(/=+$/, '')}.f`

/** L2 · the shell guard: an operator without a confirmed TOTP is sent to the enrolment screen. */
describe('requiereAutenticador', () => {
  let http: HttpTestingController
  let sesion: Sesion

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideZonelessChangeDetection(),
        provideRouter([]),
        provideHttpClient(withInterceptors([erroresInterceptor])),
        provideHttpClientTesting(),
        { provide: GATEWAY, useValue: GW },
      ],
    })
    http = TestBed.inject(HttpTestingController)
    sesion = TestBed.inject(Sesion)
  })

  /** Subscribes inside the injection context (like the router does) and flushes the session effect. */
  const correr = (ruta = 'tablero'): Promise<boolean | UrlTree> => {
    const promesa = TestBed.runInInjectionContext(() => {
      const r = requiereAutenticador()({} as Route, ruta.split('/').map((p) => new UrlSegment(p, {})), {} as never) as Observable<boolean | UrlTree> | boolean | UrlTree
      return firstValueFrom(isObservable(r) ? r : of(r))
    })
    TestBed.tick()
    return promesa
  }
  const destino = (r: boolean | UrlTree) => (r instanceof UrlTree ? r.toString() : r)

  it('correcto: con el TOTP confirmado, el shell monta', async () => {
    sesion.abrirConToken(token('op-1'))
    const resultado = correr()
    http.expectOne(ESTADO).flush({ confirmado: true })
    expect(await resultado).toBe(true)
  })

  it('correcto: sin TOTP confirmado, va a /ingreso/autenticador conservando la ruta pedida', async () => {
    sesion.abrirConToken(token('op-1'))
    const resultado = correr('grupos/lista')
    http.expectOne(ESTADO).flush({ confirmado: false })
    expect(destino(await resultado)).toBe('/ingreso/autenticador?volverA=%2Fgrupos%2Flista')
  })

  it('límite: una vez confirmado no vuelve a preguntar en cada navegación del mismo titular', async () => {
    sesion.abrirConToken(token('op-1'))
    const primera = correr()
    http.expectOne(ESTADO).flush({ confirmado: true })
    expect(await primera).toBe(true)
    expect(await correr('grupos')).toBe(true)
    http.expectNone(ESTADO)
  })

  it('límite: sin sesión no consulta nada y deja decidir a requiereSesion()', async () => {
    sesion.restaurando()
    sesion.anonima()
    expect(await correr()).toBe(true)
    http.expectNone(ESTADO)
  })

  it('inválido: si no se puede leer el estado, falla cerrada hacia el enrolamiento', async () => {
    sesion.abrirConToken(token('op-1'))
    const resultado = correr()
    http.expectOne(ESTADO).flush({ codigo: 'AP-SYS-01' }, { status: 503, statusText: 'Service Unavailable' })
    expect(destino(await resultado)).toBe('/ingreso/autenticador?volverA=%2Ftablero')
  })
})
