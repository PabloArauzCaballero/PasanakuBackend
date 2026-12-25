import { TestBed } from '@angular/core/testing'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { configurar, estabilizar, fallar, pedido, socioFijo } from '../../../../pruebas/entorno'
import { error, SOCIO_A } from '../../../../pruebas/doble/comunes'
import { SUC_1, sucursales } from '../../../../pruebas/doble/publicidad'
import type { Rol } from '../../nucleo/roles'
import { cierreDelContrato, coordenada, faltaDelHorario, resumenDelHorario } from './dominio/sucursales'
import { VistaDeSucursales } from './vista-de-sucursales'

const RUTA = `/socios/${SOCIO_A}/sucursales`

async function montar(rol: Rol = 'ADMIN', lista: object | null = sucursales.ok) {
  const ctrl = configurar({ providers: [socioFijo(rol)] })
  const el = TestBed.createComponent(VistaDeSucursales).nativeElement as HTMLElement
  await estabilizar()
  if (lista) pedido(ctrl, 'GET', RUTA).flush(lista)
  await estabilizar()
  return { ctrl, el }
}
const boton = (el: Element, texto: string) => [...el.querySelectorAll('button')].find((b) => b.textContent?.replace(/\s+/g, ' ').trim().startsWith(texto))!
async function escribir(el: HTMLElement, etiqueta: string, valor: string) {
  const id = [...el.querySelectorAll('label')].find((l) => l.textContent?.trim().startsWith(etiqueta))!.getAttribute('for')!
  const campo = el.querySelector<HTMLInputElement>(`#${id}`)!
  campo.value = valor
  campo.dispatchEvent(new Event('input'))
  await estabilizar()
}
async function pulsar(b: HTMLElement) {
  b.click()
  await estabilizar()
}

describe('Sucursales (CU-168)', () => {
  afterEach(() => vi.unstubAllGlobals())

  it('cargando, datos con el horario resumido y el estado con texto, y vacío que orienta', async () => {
    const cargando = await montar('ADMIN', null)
    expect(cargando.el.querySelector('ap-esqueleto')).not.toBeNull()
    pedido(cargando.ctrl, 'GET', RUTA).flush(sucursales.ok)
    await estabilizar()
    expect(cargando.el.textContent).toContain('Lun a Vie 08:30–12:30 y 14:30–18:30 · Sáb 09:00–13:00')
    expect(cargando.el.textContent).toContain('Horario a consultar')
    expect([...cargando.el.querySelectorAll('ap-chip-estado')].map((c) => c.textContent?.trim())).toEqual(['Abierta', 'Abierta', 'Cerrada'])
    TestBed.resetTestingModule()
    const vacia = await montar('ADMIN', sucursales.vacio)
    expect(vacia.el.textContent).toContain('no aparecen por cercanía')
  })

  it('quien administra solo algunas sucursales las edita, pero no abre una nueva', async () => {
    const ctrl = configurar({ providers: [socioFijo('ATENCION', true, { permisos: ['SUCURSALES_VER', 'SUCURSALES_GESTIONAR'], todas: false })] })
    const el = TestBed.createComponent(VistaDeSucursales).nativeElement as HTMLElement
    await estabilizar()
    pedido(ctrl, 'GET', RUTA).flush(sucursales.ok)
    await estabilizar()
    expect(boton(el, 'Editar')).toBeTruthy()
    expect(boton(el, 'Nueva sucursal')).toBeUndefined()
  })

  it('VENTAS las ve, sin crear ni editar; el error se explica', async () => {
    const { el } = await montar('VENTAS')
    expect(boton(el, 'Nueva sucursal')).toBeUndefined()
    expect(boton(el, 'Editar')).toBeUndefined()
    TestBed.resetTestingModule()
    const caida = await montar('ATENCION', null)
    fallar(pedido(caida.ctrl, 'GET', RUTA), 503, error('AP-CU00-02'))
    await estabilizar()
    expect(caida.el.textContent).toContain('no está disponible en este momento')
    expect(boton(caida.el, 'Volver a intentar')).toBeDefined()
  })

  it('alta: marca cada falta en su campo sin enviar; completa, manda coordenadas de seis decimales y su clave', async () => {
    const { ctrl, el } = await montar()
    await pulsar(boton(el, 'Nueva sucursal'))
    await pulsar(boton(el, 'Crear sucursal'))
    ctrl.expectNone((r) => r.method === 'POST')
    expect(el.textContent).toContain('Escribí un nombre que el cliente reconozca')
    expect(el.textContent).toContain('Marcá la ubicación')
    await escribir(el, 'Nombre', ' Centro ')
    await escribir(el, 'Dirección', 'Calle de prueba 123')
    await escribir(el, 'Ciudad', 'La Paz')
    await escribir(el, 'Latitud', '-16,4955451234')
    await escribir(el, 'Longitud', '-68.1336')
    await pulsar(boton(el, 'Lunes'))
    await pulsar(boton(el, 'Copiar el lunes'))
    await pulsar(boton(el, 'Crear sucursal'))
    const req = pedido(ctrl, 'POST', RUTA)
    expect(req.request.headers.get('Idempotency-Key')).toBeTruthy()
    expect(req.request.body).toEqual({ nombre: 'Centro', direccion: 'Calle de prueba 123', ciudad: 'La Paz', referencia: null, latitud: '-16.495545', longitud: '-68.1336', horario: [1, 2, 3, 4, 5].map((dia) => ({ dia, abre: '09:00', cierra: '18:00' })) })
    req.flush(sucursales.ok.items[0]!)
    await estabilizar()
    expect(el.textContent).toContain('Creamos «Centro»')
    pedido(ctrl, 'GET', RUTA).flush(sucursales.ok)
  })

  it('editar: cerrar avisa qué pasa con las compras; un nombre repetido (409) vuelve a su campo sin perder lo escrito', async () => {
    const { ctrl, el } = await montar()
    await pulsar(boton(el, 'Editar Centro'))
    await pulsar(boton(el, 'Abierta para retirar'))
    expect(el.textContent).toContain('Las que ya eligieron esta sucursal la conservan')
    await escribir(el, 'Nombre', 'Zona Sur')
    await pulsar(boton(el, 'Guardar cambios'))
    const req = pedido(ctrl, 'PUT', `${RUTA}/${SUC_1}`)
    expect(req.request.body).toMatchObject({ nombre: 'Zona Sur', estado: 'INACTIVA', horario: sucursales.ok.items[0]!.horario })
    fallar(req, 409, error('AP-CU168-03'))
    await estabilizar()
    const id = [...el.querySelectorAll('label')].find((l) => l.textContent?.trim().startsWith('Nombre'))!.getAttribute('for')!
    expect(el.querySelector(`#${id}`)!.getAttribute('aria-invalid')).toBe('true')
    expect(el.querySelector<HTMLInputElement>(`#${id}`)!.value).toBe('Zona Sur')
  })

  it('mi ubicación: la carga con aviso si es imprecisa, y sin permiso dice cómo seguir', async () => {
    let ok!: PositionCallback, mal!: PositionErrorCallback
    vi.stubGlobal('navigator', { geolocation: { getCurrentPosition: (a: PositionCallback, b: PositionErrorCallback) => { ok = a; mal = b } } })
    const { el } = await montar()
    await pulsar(boton(el, 'Nueva sucursal'))
    await pulsar(boton(el, 'Usar mi ubicación'))
    ok({ coords: { latitude: -16.49554567, longitude: -68.1336, accuracy: 450 } } as GeolocationPosition)
    await estabilizar()
    expect(el.textContent).toContain('corrida unos 450 metros')
    expect(el.querySelector<HTMLAnchorElement>('a[target="_blank"]')!.href).toContain('mlat=-16.495545')
    await pulsar(boton(el, 'Usar mi ubicación'))
    mal({} as GeolocationPositionError)
    await estabilizar()
    expect(el.textContent).toContain('No pudimos leer tu ubicación')
  })

  it('horario: detecta tramos que se pisan o al revés; medianoche es el fin del día', () => {
    expect(faltaDelHorario([{ dia: 2, abre: '08:00', cierra: '13:00' }, { dia: 2, abre: '12:00', cierra: '18:00' }])).toContain('martes')
    expect(faltaDelHorario([{ dia: 3, abre: '18:00', cierra: '08:00' }])).toContain('cierra antes de abrir')
    expect(faltaDelHorario([{ dia: 1, abre: '08:00', cierra: '12:00' }, { dia: 1, abre: '12:00', cierra: '24:00' }])).toBeUndefined()
    expect(cierreDelContrato('00:00')).toBe('24:00')
    expect(resumenDelHorario([{ dia: 7, abre: '20:00', cierra: '24:00' }])).toBe('Dom 20:00–24:00')
    expect([coordenada('90', 90), coordenada('90.1', 90), coordenada('1e3', 180), coordenada('', 90)]).toEqual(['90', undefined, undefined, undefined])
  })
})
