import { provideHttpClient } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { describe, expect, it, vi } from 'vitest'
import { GATEWAY } from '../../../nucleo/gateway'
import { botonDe, escribir, pintar, textoDe } from '../../configuracion/mensajeria/formulario.apoyo'
import { PUERTO_PROVEEDORES } from '../dominio/puertos'
import { PantallaProveedores } from './pantalla-proveedores'

const GW = 'http://gw/api/v1'

/** L11 · Dobles del puerto y de `HttpTestingController` (regla 65): datos sintéticos. */
describe('PantallaProveedores · «Dar de alta proveedor»', () => {
  it('aceptado: abre el diálogo, el 201 lo cierra, avisa que nace inactivo y recarga la lista', async () => {
    const obtener = vi.fn(() => Promise.resolve([]))
    TestBed.configureTestingModule({ providers: [provideZonelessChangeDetection(), provideHttpClient(), provideHttpClientTesting(), { provide: GATEWAY, useValue: GW }, { provide: PUERTO_PROVEEDORES, useValue: { obtener } }] })
    const fixture = TestBed.createComponent(PantallaProveedores)
    const raiz = fixture.nativeElement as HTMLElement
    await pintar(fixture)
    expect(obtener).toHaveBeenCalledTimes(1)
    botonDe(raiz, 'Dar de alta proveedor').click()
    await pintar(fixture)
    expect(raiz.querySelector('ap-dialogo-alta-proveedor dialog[open]')).not.toBeNull()
    escribir(raiz, 'Código', 'SMS_PRUEBA')
    escribir(raiz, 'Nombre', 'SMS de prueba')
    escribir(raiz, 'URL base', 'https://sms.example.test')
    escribir(raiz, 'Nombre del secreto', 'SMS_PRUEBA_TOKEN')
    const correo = Array.from(raiz.querySelectorAll('ap-casilla')).find((c) => textoDe(c) === 'Correo')!.querySelector('input') as HTMLInputElement
    correo.checked = true
    correo.dispatchEvent(new Event('change'))
    await pintar(fixture)
    botonDe(raiz, 'Dar de alta').click()
    await pintar(fixture)
    TestBed.inject(HttpTestingController).expectOne(`${GW}/notificaciones/proveedores`).flush({ id: 'pr-1', codigo: 'SMS_PRUEBA', nombre: 'SMS de prueba', canales: 'CORREO', activo: false, prioridad: 50, saludPorcentaje: '100.00' }, { status: 201, statusText: 'Created' })
    await pintar(fixture)
    expect(raiz.querySelector('ap-dialogo-alta-proveedor')).toBeNull()
    expect(textoDe(raiz.querySelector('[role="status"] ap-alerta'))).toContain('SMS de prueba (SMS_PRUEBA) quedó registrado como inactivo')
    expect(obtener).toHaveBeenCalledTimes(2)
  })

  it('límite: cancelar cierra sin pedir nada al servidor', async () => {
    TestBed.configureTestingModule({ providers: [provideZonelessChangeDetection(), provideHttpClient(), provideHttpClientTesting(), { provide: GATEWAY, useValue: GW }, { provide: PUERTO_PROVEEDORES, useValue: { obtener: () => Promise.resolve([]) } }] })
    const fixture = TestBed.createComponent(PantallaProveedores)
    const raiz = fixture.nativeElement as HTMLElement
    await pintar(fixture)
    botonDe(raiz, 'Dar de alta proveedor').click()
    await pintar(fixture)
    botonDe(raiz, 'Cancelar').click()
    await pintar(fixture)
    expect(raiz.querySelector('ap-dialogo-alta-proveedor')).toBeNull()
    TestBed.inject(HttpTestingController).verify()
  })
})
