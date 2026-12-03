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
 * REV-18 (revisora independiente) · ataque R18-01: en un entorno SIN pasarela simulada (producción: las rutas
 * /qr/simulador/** responden 404), ¿el detalle del grupo igual ofrece «Cargar pagos simulados»? El servidor de este
 * escenario NO expone el simulador. Prueba de UI contra HTTP simulado; datos sintéticos.
 */
const GW = 'http://gw/api/v1'
const ID = 'c9900000-0000-4000-8000-000000000001'

describe('REV-18 · enlace al simulador en un entorno sin simulador · [UI contra HTTP simulado]', () => {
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

  it('ADMIN_PLATAFORMA en producción: el enlace «Cargar pagos simulados» se pinta sin preguntar al servidor', async () => {
    TestBed.inject(Sesion).abrir('t', ['ver:grupos', 'ADMIN_PLATAFORMA'], 'r')
    const f = TestBed.createComponent(DetalleDeGrupo)
    f.componentRef.setInput('grupoId', ID)
    f.detectChanges()
    http.expectOne(`${GW}/grupos/backoffice/${ID}`).flush({ grupo: null, cupos: [] })
    await f.whenStable()
    f.detectChanges()
    const pedidosAlSimulador = http.match((r) => r.url.includes('/qr/simulador/'))
    const enlace = [...(f.nativeElement as HTMLElement).querySelectorAll('a')].find((a) => a.textContent?.includes('simulados'))
    // Lo que documenta el hallazgo (se espera que FALLE cuando se corrija): el enlace existe y nadie le preguntó al servidor.
    expect(enlace?.textContent?.trim()).toBe('Cargar pagos simulados (solo entorno de prueba)')
    expect(enlace?.getAttribute('href')).toBe(`/operacion/pagos-simulados?grupo=${ID}`)
    expect(pedidosAlSimulador.length).toBe(0)
  })
})
