import { provideHttpClient, withInterceptors } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed, type ComponentFixture } from '@angular/core/testing'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { axe } from 'vitest-axe'
import { erroresInterceptor } from '../../../nucleo/errores.interceptor'
import { GATEWAY, GW } from '../../../nucleo/gateway'
import { SERVICIOS_CON_ENVIOS } from '../dominio/envios-fallidos'
import { EnviosFallidos } from './envios-fallidos'

/** Cada servicio es un doble declarado (regla 65) con la forma de su contrato. Datos sintéticos. */
const envio = (id: string, ocurridoEn = '2026-12-01T10:00:00Z') => ({ eventoId: id, tipo: 'aportes.aviso', ocurridoEn, intentos: 3, motivo: 'El envío falló.' })
const pagina = (envios: object[] = [], hayMas = false) => ({ envios, hayMas })

describe('EnviosFallidos · CU-191', () => {
  let vista: ComponentFixture<EnviosFallidos>
  let http: HttpTestingController
  const texto = () => (vista.nativeElement as HTMLElement).textContent ?? ''
  const boton = (nombre: RegExp) => [...(vista.nativeElement as HTMLElement).querySelectorAll('button')].find((b) => nombre.test(b.textContent ?? ''))
  const pendientes = () => http.match((r) => r.url.startsWith(`${GW}/envios-fallidos/`))
  const asentar = async () => {
    await new Promise((r) => setTimeout(r))
    vista.detectChanges()
  }
  /** Contesta lo que esté pedido: `null` en un servicio es que no contesta. */
  const responder = async (porServicio: Record<string, object | null> = {}) => {
    const pedidos = pendientes()
    for (const p of pedidos) {
      const servicio = p.request.url.split('/').at(-1)!
      const cuerpo = servicio in porServicio ? porServicio[servicio] : pagina()
      if (cuerpo) p.flush(cuerpo)
      else p.flush('', { status: 503, statusText: 'No disponible' })
    }
    await asentar()
    return pedidos.map((p) => p.request)
  }

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideZonelessChangeDetection(), provideHttpClient(withInterceptors([erroresInterceptor])), provideHttpClientTesting(), { provide: GATEWAY, useValue: GW }] })
    http = TestBed.inject(HttpTestingController)
    vista = TestBed.createComponent(EnviosFallidos)
    vista.detectChanges()
  })
  afterEach(() => vista.destroy())

  it('cargando: no dice que está vacía', () => {
    expect(texto()).toContain('Cargando los envíos')
    expect(texto()).not.toContain('No hay envíos fallidos')
  })

  it('pregunta a cada servicio y junta lo de todos, los más viejos primero, sin violaciones de accesibilidad', async () => {
    const pedidos = await responder({ aportes: pagina([envio('ev-nuevo', '2026-12-02T10:00:00Z')]), kyc: pagina([envio('ev-viejo')]) })
    expect(pedidos).toHaveLength(SERVICIOS_CON_ENVIOS.length)
    expect(texto().indexOf('ev-viejo')).toBeLessThan(texto().indexOf('ev-nuevo'))
    expect((await axe(vista.nativeElement)).violations).toEqual([])
  })

  it('vacía: todos contestaron y no hay nada', async () => {
    await responder()
    expect(texto()).toContain('No hay envíos fallidos.')
  })

  it('un servicio caído: muestra los otros, dice cuál falta y lo vuelve a pedir solo a él', async () => {
    await responder({ aportes: pagina([envio('ev-1')]), erp: null })
    expect(texto()).toContain('ev-1')
    expect(texto()).toContain('No contestaron: erp.')

    boton(/Volver a pedirlos/)!.click()
    await asentar()
    const pedidos = await responder({ erp: pagina([envio('ev-2')]) })
    expect(pedidos.map((p) => p.url)).toEqual([`${GW}/envios-fallidos/erp`])
    expect(texto()).toContain('ev-2')
    expect(texto()).not.toContain('No contestaron')
  })

  it('un servicio caído y el resto vacío: no afirma que no hay envíos fallidos', async () => {
    await responder({ erp: null })
    expect(texto()).toContain('en los servicios que contestaron')
  })

  it('ninguno contesta: error con reintento, no lista vacía', async () => {
    await responder(Object.fromEntries(SERVICIOS_CON_ENVIOS.map((s) => [s, null])))
    expect(texto()).toContain('en ningún servicio')
    expect(boton(/Volver a intentar/)).toBeDefined()
    expect(texto()).not.toContain('No hay envíos fallidos.')
  })

  it('ver más pide solo a quien tiene más, desde el último, y en la última página se va el botón', async () => {
    await responder({ tarifas: pagina([envio('ev-1')], true) })
    boton(/Ver más/)!.click()
    await asentar()
    const pedidos = await responder({ tarifas: pagina([envio('ev-2', '2026-12-02T10:00:00Z')]) })
    expect(pedidos).toHaveLength(1)
    expect(pedidos[0]!.params.get('despuesDe')).toBe('ev-1')
    expect(texto()).toContain('ev-1')
    expect(texto()).toContain('ev-2')
    expect(boton(/Ver más/)).toBeUndefined()
  })
})
