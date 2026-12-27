import type { HttpTestingController } from '@angular/common/http/testing'
import type { ComponentFixture } from '@angular/core/testing'
import { TestBed } from '@angular/core/testing'
import { describe, expect, it } from 'vitest'
import { GW, boton, configurar, esperar, texto } from '../../publicidad/publicidad.apoyo'
import { enlace, propuesta } from '../enlaces.apoyo'
import { textosEnlaces as t } from '../textos'
import { FichaDeEnlace } from './ficha-de-enlace'

const FICHA = `${GW}/enlaces/e-1`

async function abrir(permisos: string[], dato: unknown, estado = 200): Promise<{ f: ComponentFixture<FichaDeEnlace>; http: HttpTestingController }> {
  const http = configurar(permisos)
  const f = TestBed.createComponent(FichaDeEnlace)
  f.componentRef.setInput('enlaceId', 'e-1')
  f.detectChanges()
  await esperar(f)
  http.expectOne(FICHA).flush(dato as object, estado === 200 ? undefined : { status: estado, statusText: 'x' })
  await esperar(f)
  return { f, http }
}

const historial = (http: HttpTestingController, items: unknown[] = []) => http.match((r) => r.url === `${FICHA}/historial`).forEach((p) => p.flush({ items }))

function escribirMotivo(valor: string): void {
  const area = document.querySelector('dialog textarea, [role=dialog] textarea, textarea') as HTMLTextAreaElement
  area.value = valor
  area.dispatchEvent(new Event('input'))
}

describe('FichaDeEnlace · CU-185', () => {
  it('muestra el QR con texto alternativo que dice que no sirve para pagar', async () => {
    const { f, http } = await abrir(['ENLACES_GESTIONAR'], enlace())
    historial(http)
    const img = f.nativeElement.querySelector('ap-tarjeta-de-qr img') as HTMLImageElement
    expect(img.alt).toContain(t.qr.noPaga)
    expect(decodeURIComponent(img.src)).toContain('ir.aportaya.example/q/Kx7mPq2RtZ')
  })

  it('sin dominio no hay QR; en pausa avisa que no lo impriman', async () => {
    const sin = await abrir(['ENLACES_GESTIONAR'], enlace({ urlCorta: null, urlDelQr: null }))
    expect(sin.f.nativeElement.querySelector('ap-tarjeta-de-qr img')).toBeNull()
    TestBed.resetTestingModule()
    const pausa = await abrir(['ENLACES_GESTIONAR'], enlace({ situacion: 'PAUSADO' }))
    expect(texto(pausa.f)).toContain(t.qr.noAbre)
    expect(boton(pausa.f.nativeElement, t.ficha.reanudar)).toBeDefined()
  })

  it('pausar exige motivo y manda la versión que se estaba mirando', async () => {
    const { f, http } = await abrir(['ENLACES_GESTIONAR'], enlace())
    historial(http)
    boton(f.nativeElement, t.ficha.pausar)!.click()
    await esperar(f)
    const confirmar = [...document.querySelectorAll('button')].filter((b) => b.textContent?.trim() === t.ficha.pausar).at(-1)!
    confirmar.click()
    await esperar(f)
    http.expectNone((r) => r.method === 'POST')
    expect(texto(f)).toContain(t.motivoObligatorio)
    escribirMotivo('terminó la feria')
    await esperar(f)
    confirmar.click()
    await esperar(f)
    const pedido = http.expectOne(`${FICHA}/estado`)
    expect(pedido.request.body).toEqual({ estado: 'PAUSADO', motivo: 'terminó la feria', version: 3 })
    pedido.flush(enlace({ situacion: 'PAUSADO', version: 4 }))
    await esperar(f)
    expect(texto(f)).toContain(t.ficha.guardado)
    historial(http)
  })

  it('quien aprueba ve el sitio aparte, sin enlace para tocar, y decide', async () => {
    const { f, http } = await abrir(['ENLACES_APROBAR'], enlace({ propuestaPendiente: propuesta() }))
    http.match(`${GW}/usuarios-internos/nombres`).forEach((p) => p.flush([{ usuarioId: 'u-2', nombre: 'Persona Dos' }]))
    historial(http)
    await esperar(f)
    expect(texto(f)).toContain('Persona Dos')
    expect(f.nativeElement.querySelector('ap-aprobacion-de-destino a')).toBeNull()
    expect(boton(f.nativeElement, t.ficha.cambiarDestino)).toBeUndefined()
    boton(f.nativeElement, t.aprobacion.aprobar)!.click()
    await esperar(f)
    ;[...document.querySelectorAll('button')].filter((b) => b.textContent?.trim() === t.aprobacion.aprobar).at(-1)!.click()
    await esperar(f)
    const pedido = http.expectOne(`${FICHA}/destinos/p-1/decision`)
    expect(pedido.request.body).toEqual({ decision: 'APROBAR', motivo: undefined })
    pedido.flush(enlace({ destinoVigente: propuesta().destino, version: 4 }))
    await esperar(f)
    expect(f.nativeElement.querySelector('ap-aprobacion-de-destino')).toBeNull()
  })

  it('quien lo pidió no puede decidirlo, y un dominio en otro alfabeto se avisa', async () => {
    const { f } = await abrir(['ENLACES_GESTIONAR', 'ENLACES_APROBAR'], enlace({ propuestaPendiente: propuesta({ laPropuseYo: true, anfitrion: 'xn--aportya-3wa.example' }) }))
    expect(texto(f)).toContain(t.aprobacion.esTuya)
    expect(texto(f)).toContain(t.aprobacion.codificado)
    expect(boton(f.nativeElement, t.aprobacion.aprobar)).toBeUndefined()
  })

  it('el historial dice quién, con lo de antes y lo de después; sin nombre lo aclara', async () => {
    const { f, http } = await abrir(['ENLACES_GESTIONAR'], enlace())
    historial(http, [{ cambioId: 'c-1', accion: 'DESTINO_PUBLICADO', antes: 'https://a.example', despues: 'https://b.example', motivo: 'mudanza', hechoPor: 'u-9', hechoEn: '2026-12-02T12:00:00Z' }])
    await esperar(f)
    http.expectOne(`${GW}/usuarios-internos/nombres`).flush({}, { status: 403, statusText: 'x' })
    await esperar(f)
    expect(texto(f)).toContain(t.historial.acciones.DESTINO_PUBLICADO)
    expect(texto(f)).toContain('https://a.example')
    expect(texto(f)).toContain(t.historial.operadorNoDisponible)
  })

  it('inexistente orienta y otro error se puede reintentar', async () => {
    const no = await abrir(['ENLACES_GESTIONAR'], { codigo: 'AP-CU185-09' }, 404)
    expect(texto(no.f)).toContain(t.ficha.noExiste)
    TestBed.resetTestingModule()
    const caido = await abrir(['ENLACES_GESTIONAR'], {}, 503)
    expect(boton(caido.f.nativeElement, /intentar/i)).toBeDefined()
  })
})
