import { describe, expect, it } from 'vitest'
import { GW, boton, configurar, esperar, montar, pagina, texto } from '../../publicidad/publicidad.apoyo'
import { enlace, propuesta } from '../enlaces.apoyo'
import { textosEnlaces as t } from '../textos'
import { PantallaDeEnlaces } from './pantalla-de-enlaces'

const LISTA = (r: { url: string; method: string }) => r.url === `${GW}/enlaces` && r.method === 'GET'

function escribir(etiqueta: string, valor: string): void {
  const campo = [...document.querySelectorAll('ap-campo')].find((c) => c.textContent?.includes(etiqueta))!.querySelector('input')!
  campo.value = valor
  campo.dispatchEvent(new Event('input'))
}

describe('PantallaDeEnlaces · CU-185', () => {
  it('muestra situación, lo que espera aprobación y a dónde lleva', async () => {
    const http = configurar(['ENLACES_GESTIONAR'])
    const f = await montar(PantallaDeEnlaces)
    http.expectOne(LISTA).flush(pagina([enlace(), enlace({ enlaceId: 'e-2', nombre: 'Volante', situacion: 'PAUSADO', propuestaPendiente: propuesta() })]))
    await esperar(f)
    expect(texto(f)).toContain('Cartel de la feria')
    expect(texto(f)).toContain(t.situaciones.PAUSADO)
    expect(texto(f)).toContain(t.porAprobar)
    expect(texto(f)).not.toContain(t.sinDominio)
  })

  it('sin dominio configurado lo dice; vacío orienta; un error se puede reintentar', async () => {
    const http = configurar(['ENLACES_GESTIONAR'])
    const f = await montar(PantallaDeEnlaces)
    http.expectOne(LISTA).flush({ codigo: 'X' }, { status: 503, statusText: 'x' })
    await esperar(f)
    boton(f.nativeElement, /intentar|reintentar/i)!.click()
    await esperar(f)
    http.expectOne(LISTA).flush(pagina([enlace({ urlCorta: null, urlDelQr: null })]))
    await esperar(f)
    expect(texto(f)).toContain('ENLACES_URL_BASE')
  })

  it('quien solo aprueba no ve «Nuevo enlace»', async () => {
    const http = configurar(['ENLACES_APROBAR'])
    const f = await montar(PantallaDeEnlaces)
    http.expectOne(LISTA).flush(pagina([]))
    await esperar(f)
    expect(boton(f.nativeElement, t.nuevo)).toBeUndefined()
    expect(texto(f)).toContain(t.vacio)
  })

  it('un destino rechazado sale en su campo, no borra lo escrito y no hay doble envío', async () => {
    const http = configurar(['ENLACES_GESTIONAR'])
    const f = await montar(PantallaDeEnlaces)
    http.expectOne(LISTA).flush(pagina([]))
    await esperar(f)
    boton(f.nativeElement, t.nuevo)!.click()
    await esperar(f)

    boton(document, t.crear)!.click()
    await esperar(f)
    expect(texto(f)).toContain(t.nombreCorto)
    expect(texto(f)).toContain(t.razones['VACIO'])

    escribir(t.nombre, 'Volante')
    escribir(t.destino, 'http://a.example')
    await esperar(f)
    const crear = boton(document, t.crear)!
    crear.click()
    crear.click()
    await esperar(f)
    const pedido = http.expectOne((r) => r.method === 'POST')
    expect(pedido.request.body).toEqual({ nombre: 'Volante', destino: 'http://a.example', venceEn: null })
    expect(pedido.request.headers.get('Idempotency-Key')).toBeTruthy()
    pedido.flush({ codigo: 'AP-CU185-01', mensaje: 'x', detalle: { razon: 'NO_ES_HTTPS' } }, { status: 422, statusText: 'x' })
    await esperar(f)
    expect(texto(f)).toContain(t.razones['NO_ES_HTTPS'])
    expect([...document.querySelectorAll('input')].map((i) => i.value)).toContain('http://a.example')
  })
})
