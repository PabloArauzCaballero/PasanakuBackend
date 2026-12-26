import type { ComponentFixture } from '@angular/core/testing'
import { TestBed } from '@angular/core/testing'
import { Router } from '@angular/router'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { olvidarIntentos } from '../../../nucleo/idempotencia.interceptor'
import { anunciante, boton, configurar, esperar, GW, montar, pagina, texto } from '../publicidad.apoyo'
import { anuncio, enLaRuta, ID, imagen, LUGARES, PUBLICOS } from './anuncios.apoyo'
import { EditorDeAnuncio } from './editor-de-anuncio'

const BASE = `${GW}/anuncios`
const ARMAR = 'PUBLICIDAD_ANUNCIANTES'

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

/** R-PUB-43 · un anuncio sin autor registrado no se reanuda: se duplica, y la copia guarda a quien la manda. */
describe('anuncios · duplicar', () => {
  const copiando = async (imagenes = [imagen()]) => {
    const http = configurar([ARMAR], [enLaRuta(null, { copiar: ID })])
    const f = await montar(EditorDeAnuncio)
    http.expectOne((r) => r.url === `${GW}/publicidad/anunciantes`).flush(pagina([anunciante({ limiteGastoMensual: { monto: '900.00', moneda: 'BOB' } })]))
    http.expectOne(`${BASE}/lugares`).flush({ items: LUGARES })
    http.expectOne(`${BASE}/publicos`).flush({ items: PUBLICOS })
    return { f, http, traer: async () => {
      http.expectOne(`${BASE}/campanas/${ID}`).flush(anuncio({ sinAutor: true, estado: 'PAUSADA', lugar: 'GRUPOS', publico: 'ANDROID' }))
      await esperar(f)
      http.expectOne(`${BASE}/imagenes?anuncianteId=a-1`).flush({ items: imagenes })
      await esperar(f)
    } }
  }

  it('duplicar trae lo del original y su imagen, pide fechas nuevas y manda uno nuevo', async () => {
    const { f, http, traer } = await copiando()
    const ir = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true)
    await traer()
    http.expectOne(`${BASE}/imagenes/p-1/contenido`).flush(new Blob(['x']))
    expect(texto(f)).toContain('Copiamos lo que tenía el original')
    boton(f.nativeElement, 'Mandar a aprobar')!.click()
    await esperar(f)
    http.expectNone(`${BASE}/campanas`)
    escribir(f, 'Hasta, ese día incluido', '2099-01-10')
    boton(f.nativeElement, 'Mandar a aprobar')!.click()
    const pedido = http.expectOne(`${BASE}/campanas`)
    expect(pedido.request.body).toMatchObject({ cuentaPublicitariaId: 'cp-1', piezaCreativaId: 'p-1', lugar: 'GRUPOS', publico: 'ANDROID', presupuestoTotal: '500.00', presupuestoDiario: '50.00' })
    pedido.flush(anuncio({ campanaId: 'copia' }))
    await esperar(f)
    expect(ir).toHaveBeenCalledWith(['/publicidad/anuncios', 'copia'])
  })

  it('duplicar con una imagen que ya no sirve lo dice; si el original no llega, deja reintentar', async () => {
    const { f, traer } = await copiando([imagen({ piezaCreativaId: 'p-9' })])
    await traer()
    expect(texto(f)).toContain('La imagen del original no se puede volver a usar')
    TestBed.resetTestingModule()
    const otro = await copiando()
    otro.http.expectOne(`${BASE}/campanas/${ID}`).flush({ codigo: 'AP-CU183-04' }, { status: 404, statusText: 'x' })
    await esperar(otro.f)
    expect(texto(otro.f)).toContain('No pudimos traer el original')
    boton(otro.f.nativeElement, 'Volver a intentar')!.click()
    otro.http.expectOne(`${BASE}/campanas/${ID}`)
  })
})
