import { provideHttpClient } from '@angular/common/http'
import { provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { describe, expect, it } from 'vitest'
import { axe } from 'vitest-axe'
import { GATEWAY } from '../../../nucleo/gateway'
import { estabilizar, pulsar } from '../compartido/pruebas.apoyo'
import { ModalElementoCatalogo } from './modal-elemento-catalogo'

describe('ModalElementoCatalogo · accesibilidad', () => {
  it('sin violaciones WCAG con el formulario de alta abierto y los errores por campo visibles', async () => {
    TestBed.configureTestingModule({ providers: [provideZonelessChangeDetection(), provideHttpClient(), provideHttpClientTesting(), { provide: GATEWAY, useValue: 'http://gw/api/v1' }] })
    const f = TestBed.createComponent(ModalElementoCatalogo)
    f.componentRef.setInput('catalogoCodigo', 'CATALOGO_SINTETICO')
    const el = await estabilizar(f)
    pulsar(el.querySelector('dialog[open]')!, 'Agregar')
    await estabilizar(f)
    expect(el.querySelectorAll('[aria-invalid="true"]').length).toBeGreaterThan(0)
    expect(await axe(el)).toHaveNoViolations()
  })
})
