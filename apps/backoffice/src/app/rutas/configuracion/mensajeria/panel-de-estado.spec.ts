import { provideHttpClient } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { provideRouter } from '@angular/router'
import { describe, expect, it } from 'vitest'
import { GATEWAY } from '../../../nucleo/gateway'
import { pintar, textoDe } from './formulario.apoyo'
import { PanelDeEstadoDeMensajeria } from './panel-de-estado'

const GW = 'http://gw/api/v1'
const ESTADO = `${GW}/notificaciones/estado`
// L11 · Doble de `HttpTestingController` (regla 65): respuestas sintéticas con la forma de `EstadoDeLaMensajeria`.
const canal = (canal: string, estado: string, activos = 0, inactivos = 0) => ({ canal, estado, proveedoresActivos: activos, proveedoresInactivos: inactivos })

async function montar() {
  TestBed.configureTestingModule({ providers: [provideZonelessChangeDetection(), provideHttpClient(), provideHttpClientTesting(), provideRouter([]), { provide: GATEWAY, useValue: GW }] })
  const fixture = TestBed.createComponent(PanelDeEstadoDeMensajeria)
  fixture.detectChanges()
  await new Promise<void>((r) => setTimeout(r, 0))
  return { fixture, http: TestBed.inject(HttpTestingController), raiz: fixture.nativeElement as HTMLElement }
}

describe('PanelDeEstadoDeMensajeria · estados reales en vez de «no disponible»', () => {
  it('cargando: muestra el esqueleto mientras el estado no llega', async () => {
    const { fixture, http, raiz } = await montar()
    fixture.detectChanges()
    expect(raiz.querySelector('ap-esqueleto')).not.toBeNull()
    http.expectOne(ESTADO).flush({ despachoHabilitado: true, canales: [] })
  })

  it('aceptado: despacho apagado y un renglón por cada uno de los cuatro estados, con texto accionable y chip con nombre', async () => {
    const { fixture, http, raiz } = await montar()
    http.expectOne(ESTADO).flush({
      despachoHabilitado: false,
      canales: [canal('CORREO', 'SIN_CONFIGURAR'), canal('SMS', 'SIMULADO', 1), canal('WHATSAPP', 'INACTIVO', 0, 2), canal('PUSH', 'ACTIVO', 1), canal('LLAMADA_VOZ', 'INACTIVO', 0, 1)],
    })
    await pintar(fixture)
    const texto = textoDe(raiz)
    expect(texto).toContain('El despachador está apagado: los mensajes quedan en cola. Se enciende con NOTIFICACIONES_DESPACHO_HABILITADO=true en el entorno.')
    const renglones = Array.from(raiz.querySelectorAll('li')).map(textoDe)
    expect(renglones[0]).toContain('Correo')
    expect(renglones[0]).toContain('Sin configurar: no hay proveedor para este canal. Dalo de alta en Sistemas → Proveedores.')
    expect(raiz.querySelector('li a')?.getAttribute('href')).toBe('/sistemas/proveedores')
    expect(renglones[1]).toContain('Simulado: los envíos no salen de verdad; falta conectar la integración real.')
    expect(renglones[2]).toContain('Inactivo: hay 2 proveedores dados de alta pero ninguno activo.')
    expect(renglones[3]).toContain('Activo')
    expect(renglones[3]).toContain('1 proveedor activo')
    expect(renglones[4]).toContain('Inactivo: hay 1 proveedor dado de alta pero ninguno activo.')
    // Nunca solo color: cada chip lleva el nombre del estado.
    expect(Array.from(raiz.querySelectorAll('ap-chip-estado')).map(textoDe)).toEqual(['Sin configurar', 'Simulado', 'Inactivo', 'Activo', 'Inactivo'])
    expect(texto).not.toContain('no disponible')
    http.verify()
  })

  it('límite: despacho encendido lo dice sin alerta; sin canales, el vacío explica qué hacer', async () => {
    const { fixture, http, raiz } = await montar()
    http.expectOne(ESTADO).flush({ despachoHabilitado: true, canales: [] })
    await pintar(fixture)
    expect(textoDe(raiz)).toContain('No hay canales que informar.')
    expect(textoDe(raiz)).toContain('Recargá la pantalla')
    expect(raiz.querySelector('ap-alerta')).toBeNull()
  })

  it('límite: despacho encendido con canales activos no muestra la alerta de despacho', async () => {
    const { fixture, http, raiz } = await montar()
    http.expectOne(ESTADO).flush({ despachoHabilitado: true, canales: [canal('SMS', 'ACTIVO', 2)] })
    await pintar(fixture)
    expect(textoDe(raiz)).toContain('Despachador encendido')
    expect(textoDe(raiz)).toContain('2 proveedores activos')
    expect(raiz.querySelector('ap-alerta')).toBeNull()
  })

  it('error: 500 muestra un error accionable sin el crudo y «Volver a intentar» vuelve a pedir', async () => {
    const { fixture, http, raiz } = await montar()
    http.expectOne(ESTADO).flush({ codigo: 'X', mensaje: 'NullPointerException en ConsultarMensajeria' }, { status: 500, statusText: 'Error' })
    await pintar(fixture)
    expect(raiz.querySelector('[role="alert"]')).not.toBeNull()
    expect(textoDe(raiz)).not.toContain('NullPointerException')
    ;(Array.from(raiz.querySelectorAll('button')).find((b) => textoDe(b).includes('Volver a intentar')) as HTMLButtonElement).click()
    fixture.detectChanges()
    await new Promise<void>((r) => setTimeout(r, 0))
    http.expectOne(ESTADO).flush({ despachoHabilitado: true, canales: [canal('SMS', 'ACTIVO', 1)] })
    await pintar(fixture)
    expect(textoDe(raiz)).toContain('SMS')
  })
})
