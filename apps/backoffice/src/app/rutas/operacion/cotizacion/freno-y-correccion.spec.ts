import type { HttpTestingController } from '@angular/common/http/testing'
import { beforeEach, describe, expect, it } from 'vitest'
import { type CotizacionesDelDolar } from '../dominio/cu30-cotizacion-del-dolar'
import { URL, boton, datos, escribir, estable, manual, montar, preparar, raiz, texto, tocar } from './apoyo-de-pruebas'
import { textosCotizacion as T } from './textos-cotizacion'

/** Condición 102 · autorizar una que se aparta de la oficial y corregir una equivocada. */
describe('PantallaDeCotizacionDelDolar · freno y corrección [UI con API simulada]', () => {
  let http: HttpTestingController

  beforeEach(() => {
    http = preparar()
  })

  it('freno: si se aparta de la oficial, lo dice y no autoriza sin un motivo', async () => {
    const f = await montar(datos([manual({ bolivianosPorDolar: '0.697000', exigeMotivo: true, desvioPorciento: '-89.99' })]))
    await tocar(f, T.autorizar)
    expect(texto(f)).toContain('Está un 89,99 % por debajo de la última oficial')
    await tocar(f, T.autorizar, boton(f, T.autorizar).length - 1)
    expect(texto(f)).toContain(T.motivoCorto)
    http.expectNone({ method: 'POST', url: `${URL}/c-1/autorizacion` })
    await escribir(f, T.motivoDeAutorizar, ' La comparé con el boletín ')
    await tocar(f, T.autorizar, boton(f, T.autorizar).length - 1)
    const firma = http.expectOne({ method: 'POST', url: `${URL}/c-1/autorizacion` })
    expect(firma.request.body).toEqual({ motivo: 'La comparé con el boletín' })
    firma.flush(manual({ estado: 'AUTORIZADA', motivoAutorizacion: 'La comparé con el boletín' }))
    http.expectOne(URL).flush(datos([manual({ estado: 'AUTORIZADA', motivoAutorizacion: 'La comparé con el boletín' })]))
    await estable(f)
    expect(texto(f)).toContain('«La comparé con el boletín»')
  })

  it('freno sin oficial: dice que no hay con qué comparar', async () => {
    const f = await montar({ cargadas: [manual({ exigeMotivo: true })] } as unknown as CotizacionesDelDolar)
    await tocar(f, T.autorizar)
    expect(texto(f)).toContain(T.autorizarSinOficial)
  })

  it('corregir: mismo día, con motivo, y la reemplazada queda a la vista', async () => {
    const f = await montar(datos([manual({ estado: 'AUTORIZADA' })]))
    await tocar(f, T.corregir)
    expect(texto(f)).toContain('Reemplaza la de 6,97 bolivianos por dólar')
    expect(raiz(f).querySelector<HTMLInputElement>('input[type=date]')!.disabled).toBe(true)
    await escribir(f, T.campos.valor, '7,00')
    await escribir(f, T.campos.fuente, 'Boletín impreso')
    await escribir(f, T.campos.enlace, 'https://ejemplo.invalid/b')
    await tocar(f, T.enviar)
    expect(texto(f)).toContain(T.errores.motivo)
    http.expectNone({ method: 'POST', url: URL })
    await escribir(f, T.motivoDeCorregir, 'Se corrió la coma')
    await tocar(f, T.enviar)
    const pedido = http.expectOne({ method: 'POST', url: URL })
    expect(pedido.request.body).toEqual({ fecha: '2026-12-24', bolivianosPorDolar: '7.00', fuenteNombre: 'Boletín impreso', fuenteUrl: 'https://ejemplo.invalid/b', corrige: { cotizacionId: 'c-1', motivo: 'Se corrió la coma' } })
    pedido.flush(manual({ id: 'c-2', laPediVos: true }))
    http.expectOne(URL).flush(datos([manual({ id: 'c-2', estado: 'AUTORIZADA', corrigeId: 'c-1', motivoCorreccion: 'Se corrió la coma' }), manual({ estado: 'REEMPLAZADA', reemplazadaEn: '2026-12-24T15:00:00Z' })]))
    await estable(f)
    expect(texto(f)).toContain(T.estados.REEMPLAZADA)
    expect(texto(f)).toContain('«Se corrió la coma»')
    expect(boton(f, T.corregir)).toHaveLength(1)
  })
})
