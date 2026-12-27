import { provideHttpClient, withInterceptors } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { axe } from 'vitest-axe'
import { beforeEach, describe, expect, it } from 'vitest'
import { erroresInterceptor } from '../../../nucleo/errores.interceptor'
import { GATEWAY } from '../../../nucleo/gateway'
import { idempotenciaInterceptor, olvidarIntentos } from '../../../nucleo/idempotencia.interceptor'
import { Sesion } from '../../../nucleo/sesion'
import { boton, CODIGO, CUENTA, FILA, firmarCuenta, GW, llenar, mirar, MOTIVO, URL } from './cuenta-destino.pruebas'
import { PantallaDeCuentaDestino } from './pantalla-de-cuenta-destino'
import { textosCuentaDestino as T } from './textos'

describe('PantallaDeCuentaDestino · accesibilidad (axe, [UI contra HTTP simulado])', () => {
  let http: HttpTestingController
  beforeEach(() => {
    olvidarIntentos()
    TestBed.configureTestingModule({
      providers: [provideZonelessChangeDetection(), provideHttpClient(withInterceptors([idempotenciaInterceptor, erroresInterceptor])), provideHttpClientTesting(), { provide: GATEWAY, useValue: GW }],
    })
    http = TestBed.inject(HttpTestingController)
    TestBed.inject(Sesion).abrir('t', ['VERIFICACION_RESOLVER'], 'ANALISTA_CUMPLIMIENTO', 'op-1')
  })

  it('sin violaciones en el formulario inicial', async () => {
    const f = TestBed.createComponent(PantallaDeCuentaDestino)
    f.componentRef.setInput('cuenta', FILA)
    f.detectChanges()
    expect(await axe(f.nativeElement)).toHaveNoViolations()
  })

  it('sin violaciones con los errores de campo a la vista', async () => {
    const f = TestBed.createComponent(PantallaDeCuentaDestino)
    f.componentRef.setInput('cuenta', FILA)
    f.detectChanges()
    boton(f.nativeElement, T.confirmar.VERIFICADA)!.click()
    f.detectChanges()
    expect(await axe(f.nativeElement)).toHaveNoViolations()
  })

  it('sin violaciones con la decisión registrada', async () => {
    const f = TestBed.createComponent(PantallaDeCuentaDestino)
    f.componentRef.setInput('cuenta', FILA)
    f.detectChanges()
    await mirar(f, http)
    expect(await axe(f.nativeElement)).toHaveNoViolations()
    llenar(f, { decision: 'VERIFICADA', motivo: MOTIVO, codigo: CODIGO })
    f.componentInstance['enviar']()
    firmarCuenta(http)
    http.expectOne(URL).flush({ cuentaId: CUENTA, verificacionId: '9a000000-0000-4000-8000-000000000001', estado: 'VERIFICADA', disponibleDesde: null, esNueva: true })
    await f.whenStable()
    f.detectChanges()
    expect(await axe(f.nativeElement)).toHaveNoViolations()
  })
})
