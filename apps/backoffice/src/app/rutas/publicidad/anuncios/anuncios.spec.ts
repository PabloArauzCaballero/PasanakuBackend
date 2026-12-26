import type { Type } from '@angular/core'
import type { ComponentFixture } from '@angular/core/testing'
import { TestBed } from '@angular/core/testing'
import { Router } from '@angular/router'
import type { HttpTestingController } from '@angular/common/http/testing'
import { axe } from 'vitest-axe'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { olvidarIntentos } from '../../../nucleo/idempotencia.interceptor'
import { anunciante, boton, configurar, elegir, esperar, GW, montar, pagina, texto } from '../publicidad.apoyo'
import { anuncio, CON_VISTAS, enLaRuta, ID, imagen, LUGARES, PUBLICOS } from './anuncios.apoyo'
import { EditorDeAnuncio } from './editor-de-anuncio'
import { PantallaDeAnuncios } from './pantalla-de-anuncios'

const BASE = `${GW}/anuncios`
const ARMAR = 'PUBLICIDAD_ANUNCIANTES'
const APROBAR = 'PUBLICIDAD_APROBAR_CAMPANA'

beforeEach(() => {
  olvidarIntentos()
  Object.assign(URL, { createObjectURL: vi.fn(() => 'blob:imagen'), revokeObjectURL: vi.fn() })
})

function escribir(f: ComponentFixture<unknown>, etiqueta: string | RegExp, valor: string): void {
  const rotulo = [...document.querySelectorAll('label')].find((l) => (typeof etiqueta === 'string' ? l.textContent?.trim() === etiqueta : etiqueta.test(l.textContent?.trim() ?? '')))!
  const campo = document.getElementById(rotulo.htmlFor) as HTMLInputElement
  campo.value = valor
  campo.dispatchEvent(new Event('input'))
  campo.dispatchEvent(new Event('blur'))
  f.detectChanges()
}

async function pantalla<T>(tipo: Type<T>, permisos: string[], id: string | null): Promise<{ f: ComponentFixture<T>; http: HttpTestingController; ir: ReturnType<typeof vi.spyOn> }> {
  const http = configurar(permisos, [enLaRuta(id)])
  const ir = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true)
  return { f: await montar(tipo), http, ir }
}

async function editor(imagenes = [imagen(), imagen({ piezaCreativaId: 'p-2', titulo: 'Otra', estadoModeracion: 'PENDIENTE' })]) {
  const p = await pantalla(EditorDeAnuncio, [ARMAR], null)
  p.http.expectOne((r) => r.url === `${GW}/publicidad/anunciantes`).flush(pagina([anunciante({ limiteGastoMensual: { monto: '900.00', moneda: 'BOB' } })]))
  p.http.expectOne(`${BASE}/lugares`).flush({ items: LUGARES })
  p.http.expectOne(`${BASE}/publicos`).flush({ items: PUBLICOS })
  await esperar(p.f)
  await elegir(p.f, 'Quién anuncia', 'cp-1')
  p.http.expectOne(`${BASE}/imagenes?anuncianteId=a-1`).flush({ items: imagenes })
  await esperar(p.f)
  return p
}

async function completar(p: Awaited<ReturnType<typeof editor>>): Promise<void> {
  ;(document.querySelector('input[type=radio][value="p-1"]') as HTMLInputElement).click()
  await esperar(p.f)
  p.http.expectOne(`${BASE}/imagenes/p-1/contenido`).flush(new Blob(['x']))
  escribir(p.f, 'Nombre para encontrarlo', 'Enero')
  escribir(p.f, 'Hasta, ese día incluido', '2099-01-10')
  escribir(p.f, /^Precio de mil vistas/, '20')
  escribir(p.f, /^Lo máximo por día/, '50')
  escribir(p.f, /^Lo máximo en total/, '500')
  await esperar(p.f)
}

describe('anuncios · lista', () => {
  it('muestra el resultado de cada uno y sigue el cursor del contrato', async () => {
    const { f, http } = await pantalla(PantallaDeAnuncios, [ARMAR], null)
    http.expectOne(`${BASE}/campanas?limite=100`).flush({ items: [anuncio(), anuncio({ campanaId: 'otra', nombre: 'Con vistas', desempeno: CON_VISTAS })], proximoAntesDe: '2026-12-26T04:00:00Z', proximoAntesDeId: ID })
    await esperar(f)
    expect(texto(f)).toContain('Sin medición')
    expect(texto(f)).toContain('1.250 vistas · 4,00 % lo tocó')
    expect(texto(f)).not.toContain(ID)
    boton(f.nativeElement, /Cargar 100 más/)!.click()
    http.expectOne(`${BASE}/campanas?limite=100&antesDe=2026-12-26T04:00:00Z&antesDeId=${ID}`).flush({ items: [] })
    expect(await axe(f.nativeElement)).toHaveNoViolations()
  })

  it('vacía orienta; quien solo aprueba no arma; un error se reintenta', async () => {
    const { f, http } = await pantalla(PantallaDeAnuncios, [APROBAR], null)
    http.expectOne(`${BASE}/campanas?limite=100`).flush({ items: [] })
    await esperar(f)
    expect(texto(f)).toContain('Todavía no hay anuncios.')
    expect(boton(document, 'Armar un anuncio')).toBeUndefined()
  })

  it('un error se dice y se reintenta', async () => {
    const { f, http } = await pantalla(PantallaDeAnuncios, [ARMAR], null)
    http.expectOne(`${BASE}/campanas?limite=100`).flush(null, { status: 500, statusText: 'x' })
    await esperar(f)
    expect(boton(f.nativeElement, 'Volver a intentar')).toBeDefined()
  })
})

describe('anuncios · armar', () => {
  it('cada lugar y cada público dice su nombre, cuánta gente es y un ejemplo; ningún identificador a la vista', async () => {
    const { f } = await editor()
    expect(texto(f)).toContain('Unas 1.200 personas en los últimos 30 días.')
    expect(texto(f)).toContain('Todavía no sabemos cuántas personas son.')
    expect(texto(f).match(/Por ejemplo, /g)?.length).toBeGreaterThanOrEqual(LUGARES.length + PUBLICOS.length)
    expect(texto(f)).not.toMatch(/[0-9a-f]{8}-[0-9a-f]{4}-/)
  })

  it('no pide identificadores, avisa si el lugar está lleno y manda lo elegido', async () => {
    const p = await editor()
    expect(texto(p.f)).not.toMatch(/identificador|UUID|segmento|CPM|puja/i)
    expect(texto(p.f)).toContain('Espera revisión')
    expect(document.querySelector('input[type=radio][value="p-2"]')).toBeNull()
    ;(document.querySelector('input[type=radio][value="GRUPOS"]') as HTMLInputElement).click()
    await esperar(p.f)
    expect(texto(p.f)).toContain('Ese lugar ya tiene todos sus anuncios')

    await completar(p)
    expect(await axe(p.f.nativeElement)).toHaveNoViolations()
    boton(p.f.nativeElement, 'Mandar a aprobar')!.click()
    const pedido = p.http.expectOne(`${BASE}/campanas`)
    expect(pedido.request.body).toMatchObject({ cuentaPublicitariaId: 'cp-1', piezaCreativaId: 'p-1', lugar: 'GRUPOS', publico: 'TODAS', moneda: 'BOB', presupuestoTotal: '500.00', cobro: 'POR_MIL_VISTAS', topePorPersonaDia: 3 })
    expect(pedido.request.headers.get('Idempotency-Key')).toBeTruthy()
    pedido.flush(anuncio())
    await esperar(p.f)
    expect(p.ir).toHaveBeenCalledWith(['/publicidad/anuncios', ID])
  })

  it('con cobro por toque dice que lo que pasa de lo del día no se cobra; por vistas, no hace falta', async () => {
    const { f } = await editor()
    expect(texto(f)).not.toContain('ese toque no se cobra')
    ;(document.querySelector('input[type=radio][value="POR_TOQUE"]') as HTMLInputElement).click()
    await esperar(f)
    expect(texto(f)).toContain('Lo máximo por día se cumple siempre')
    expect(texto(f)).toContain('ese toque no se cobra')
    expect(await axe(f.nativeElement)).toHaveNoViolations()
  })

  it('sin completar no manda nada y marca cada campo', async () => {
    const p = await editor()
    boton(p.f.nativeElement, 'Mandar a aprobar')!.click()
    await esperar(p.f)
    p.http.expectNone(`${BASE}/campanas`)
    expect(texto(p.f)).toContain('Falta algo: revisá lo marcado arriba.')
  })

  it('si la respuesta se pierde, lo escrito queda y el reintento lleva la misma clave', async () => {
    const p = await editor()
    await completar(p)
    boton(p.f.nativeElement, 'Mandar a aprobar')!.click()
    const uno = p.http.expectOne(`${BASE}/campanas`)
    const clave = uno.request.headers.get('Idempotency-Key')
    uno.flush(null, { status: 503, statusText: 'x' })
    await esperar(p.f)
    expect((document.querySelector('input[type=radio][value="p-1"]') as HTMLInputElement).checked).toBe(true)
    boton(p.f.nativeElement, 'Mandar a aprobar')!.click()
    expect(p.http.expectOne(`${BASE}/campanas`).request.headers.get('Idempotency-Key')).toBe(clave)
  })

  it('sube una imagen: un archivo que no sirve no sale; si el servidor la rechaza se dice qué revisar', async () => {
    const p = await editor([])
    expect(texto(p.f)).toContain('todavía no tiene ninguna imagen aprobada')
    boton(p.f.nativeElement, 'Subir una imagen')!.click()
    await esperar(p.f)
    const elegirArchivo = async (archivo: File) => {
      const campo = document.querySelector('input[type=file]') as HTMLInputElement
      Object.defineProperty(campo, 'files', { value: [archivo], configurable: true })
      campo.dispatchEvent(new Event('change'))
      await esperar(p.f)
    }
    escribir(p.f, 'Título', 'Llevate dos')
    await elegirArchivo(new File(['x'], 'x.pdf', { type: 'application/pdf' }))
    boton(document, 'Subir y mandar a revisar')!.click()
    p.http.expectNone((r) => r.method === 'POST')
    expect(document.body.textContent).toContain('Tiene que ser JPG o PNG.')

    await elegirArchivo(new File(['x'], 'x.png', { type: 'image/png' }))
    boton(document, 'Subir y mandar a revisar')!.click()
    const pedido = p.http.expectOne(`${BASE}/imagenes`)
    expect((pedido.request.body as FormData).get('anuncianteId')).toBe('a-1')
    pedido.flush({ codigo: 'AP-CU183-01', mensaje: 'La imagen es muy chica: se veria borrosa.', trazaId: 't-1' }, { status: 422, statusText: 'x' })
    await esperar(p.f)
    expect(document.body.textContent).toContain('entre 600 y 4096 píxeles')

    boton(document, 'Subir y mandar a revisar')!.click()
    p.http.expectOne(`${BASE}/imagenes`).flush(imagen({ estadoModeracion: 'PENDIENTE' }))
    await esperar(p.f)
    expect(texto(p.f)).toContain('La imagen se subió')
  })
})
