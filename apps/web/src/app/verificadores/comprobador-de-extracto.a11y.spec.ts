import { provideHttpClient, withInterceptors } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { provideRouter } from '@angular/router'
import { ejemploDe } from '@aportaya/simulado'
import { axe } from 'vitest-axe'
import { beforeEach, describe, expect, it } from 'vitest'
import { erroresInterceptor } from '../nucleo/errores.interceptor'
import { GATEWAY } from '../nucleo/gateway'
import { ComprobadorDeExtracto } from './comprobador-de-extracto'

describe('ComprobadorDeExtracto · accesibilidad', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideZonelessChangeDetection(), provideHttpClient(withInterceptors([erroresInterceptor])), provideHttpClientTesting(), { provide: GATEWAY, useValue: 'http://gw/api/v1' }, provideRouter([])],
    })
  })

  it.each(['ok', 'vacio'] as const)('el formulario y el resultado «%s» no tienen violaciones', async (escenario) => {
    const fixture = TestBed.createComponent(ComprobadorDeExtracto)
    fixture.autoDetectChanges()
    expect(await axe(fixture.nativeElement)).toHaveNoViolations()

    const campo = fixture.nativeElement.querySelector('input') as HTMLInputElement
    campo.value = 'AP15T5N9KZ2RMM9SNA0F'
    campo.dispatchEvent(new Event('input'))
    ;(fixture.nativeElement.querySelector('form') as HTMLFormElement).dispatchEvent(new Event('submit'))
    TestBed.tick()
    TestBed.inject(HttpTestingController)
      .expectOne(() => true)
      .flush(ejemploDe('nucleo-financiero', 'comprobarExtracto', escenario).cuerpo as object)
    await fixture.whenStable()
    expect(await axe(fixture.nativeElement)).toHaveNoViolations()
  })
})
