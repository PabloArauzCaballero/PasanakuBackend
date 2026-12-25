import { provideHttpClient, withInterceptors } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { provideRouter } from '@angular/router'
import { beforeEach, describe, expect, it } from 'vitest'
import { erroresInterceptor } from '../../nucleo/errores.interceptor'
import { GATEWAY } from '../../nucleo/gateway'
import { Sesion } from '../../nucleo/sesion'
import { DetalleDeGrupo } from './detalle-de-grupo'

/**
 * R18-01 (REV-18, invertido por EJEC-18c) · el enlace «Cargar pagos simulados» solo existe donde el SERVIDOR tiene el
 * simulador: la sonda es la consulta existente `listarPagosSimuladosDelGrupo` (200 en local/test; 404 en cualquier otro
 * perfil). Fail-closed: 404, 5xx o sin red ⇒ sin enlace. Prueba de UI contra HTTP simulado; datos sintéticos.
 */
const GW = 'http://gw/api/v1'
const ID = 'c9900000-0000-4000-8000-000000000001'
const SONDA = `${GW}/qr/simulador/grupos/${ID}/pagos`

describe('R18-01 · enlace al simulador según el servidor · [UI contra HTTP simulado]', () => {
  let http: HttpTestingController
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
  })

  async function detalle(respuestaDeLaSonda: (r: ReturnType<HttpTestingController['expectOne']>) => void) {
    TestBed.inject(Sesion).abrir('t', ['ver:grupos', 'ADMIN_PLATAFORMA'], 'r')
    const f = TestBed.createComponent(DetalleDeGrupo)
    f.componentRef.setInput('grupoId', ID)
    f.detectChanges()
    http.expectOne(`${GW}/grupos/backoffice/${ID}`).flush({ grupo: null, cupos: [] })
    respuestaDeLaSonda(http.expectOne(SONDA))
    await f.whenStable()
    f.detectChanges()
    return [...(f.nativeElement as HTMLElement).querySelectorAll('a')].find((a) => a.textContent?.includes('simulados'))
  }

  it('producción (la sonda responde 404): NO hay enlace', async () => {
    const enlace = await detalle((r) => r.flush({ codigo: 'AP-NO-ENCONTRADO' }, { status: 404, statusText: 'Not Found' }))
    expect(enlace).toBeUndefined()
  })

  it('servidor caído (500): NO hay enlace (fail-closed)', async () => {
    const enlace = await detalle((r) => r.flush({}, { status: 500, statusText: 'Error' }))
    expect(enlace).toBeUndefined()
  })

  it('TEST (la sonda responde 200): el enlace lleva a la pantalla con el grupo', async () => {
    const enlace = await detalle((r) => r.flush({ items: [] }))
    expect(enlace?.textContent?.trim()).toBe('Cargar pagos simulados (solo entorno de prueba)')
    expect(enlace?.getAttribute('href')).toBe(`/operacion/pagos-simulados?grupo=${ID}`)
  })

  it('sin ADMIN_PLATAFORMA no se pregunta al simulador ni hay enlace', async () => {
    TestBed.inject(Sesion).abrir('t', ['ver:grupos'], 'r')
    const f = TestBed.createComponent(DetalleDeGrupo)
    f.componentRef.setInput('grupoId', ID)
    f.detectChanges()
    http.expectOne(`${GW}/grupos/backoffice/${ID}`).flush({ grupo: null, cupos: [] })
    await f.whenStable()
    f.detectChanges()
    http.expectNone(SONDA)
    expect((f.nativeElement as HTMLElement).textContent).not.toContain('simulados')
  })
})
