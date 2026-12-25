import { provideHttpClient, withInterceptors } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { provideRouter, Router, UrlSegment, UrlTree, type Route } from '@angular/router'
import { firstValueFrom, isObservable, of, type Observable } from 'rxjs'
import { beforeEach, describe, expect, it } from 'vitest'
import { erroresInterceptor } from '../../../nucleo/errores.interceptor'
import { GATEWAY } from '../../../nucleo/gateway'
import { Sesion } from '../../../nucleo/sesion'
import { requiereCorreoConfirmado } from './requiere-correo'

const GW = 'https://gateway.test/api/v1'
const ESTADO = `${GW}/sesion/correo`
const token = (sub: string) => `x.${btoa(JSON.stringify({ permisos: [], rol: 'oficial', sub })).replace(/=+$/, '')}.f`

/** CU-194 · quien nunca confirmó su correo pasa antes por esa pantalla; si no se puede saber, entra. */
describe('requiereCorreoConfirmado', () => {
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
  const correr = (ruta = 'tablero', antes: boolean | UrlTree = true): Promise<boolean | UrlTree> => {
    const promesa = TestBed.runInInjectionContext(() => {
      const r = requiereCorreoConfirmado(() => of(antes))({} as Route, ruta.split('/').map((p) => new UrlSegment(p, {})), {} as never) as Observable<boolean | UrlTree> | boolean | UrlTree
      return firstValueFrom(isObservable(r) ? r : of(r))
    })
    TestBed.tick()
    return promesa
  }
  const destino = (r: boolean | UrlTree) => (r instanceof UrlTree ? r.toString() : r)

  it('correcto: con el correo confirmado, el shell monta', async () => {
    sesion.abrirConToken(token('op-1'))
    const resultado = correr()
    http.expectOne(ESTADO).flush({ confirmado: true })
    expect(await resultado).toBe(true)
  })

  it('correcto: sin confirmarlo, va a /ingreso/correo conservando la ruta pedida', async () => {
    sesion.abrirConToken(token('op-1'))
    const resultado = correr('grupos/lista')
    http.expectOne(ESTADO).flush({ confirmado: false })
    expect(destino(await resultado)).toBe('/ingreso/correo?volverA=%2Fgrupos%2Flista')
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

  it('límite: otra persona en la misma pestaña vuelve a preguntar', async () => {
    sesion.abrirConToken(token('op-1'))
    const primera = correr()
    http.expectOne(ESTADO).flush({ confirmado: true })
    await primera
    sesion.abrirConToken(token('op-2'))
    const segunda = correr()
    http.expectOne(ESTADO).flush({ confirmado: false })
    expect(destino(await segunda)).toBe('/ingreso/correo?volverA=%2Ftablero')
  })

  it('límite: si el autenticador no dejó pasar, gana su destino y del correo no se pregunta nada', async () => {
    sesion.abrirConToken(token('op-1'))
    const aEnrolar = TestBed.inject(Router).parseUrl('/ingreso/autenticador')
    expect(await correr('tablero', aEnrolar)).toBe(aEnrolar)
    http.expectNone(ESTADO)
  })

  it('inválido: si no se puede leer el estado deja pasar, y la próxima navegación vuelve a preguntar', async () => {
    sesion.abrirConToken(token('op-1'))
    const resultado = correr()
    http.expectOne(ESTADO).flush({ codigo: 'AP-SYS-01' }, { status: 503, statusText: 'Service Unavailable' })
    expect(await resultado).toBe(true)
    const otra = correr()
    http.expectOne(ESTADO).flush({ confirmado: true })
    expect(await otra).toBe(true)
  })
})
