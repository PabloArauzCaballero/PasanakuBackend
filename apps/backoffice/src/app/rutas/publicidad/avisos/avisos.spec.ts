import type { Type } from '@angular/core'
import type { ComponentFixture } from '@angular/core/testing'
import { TestBed } from '@angular/core/testing'
import { Router } from '@angular/router'
import type { HttpTestingController } from '@angular/common/http/testing'
import { axe } from 'vitest-axe'
import { describe, expect, it, vi } from 'vitest'
import { boton, configurar, esperar, GW, montar, texto } from '../publicidad.apoyo'
import { aviso, enLaRuta, ID, MEDIDAS, POLITICA, PUBLICOS } from './avisos.apoyo'
import { EditorDeAviso } from './editor-de-aviso'
import { FichaDeAviso } from './ficha-de-aviso'
import { PantallaDeAvisos } from './pantalla-de-avisos'

const BASE = `${GW}/campanas-push`
const GESTIONAR = 'PUSH_CAMPANA_GESTIONAR'
const APROBAR = 'PUSH_CAMPANA_APROBAR'
const CONFLICTO = [{ codigo: 'AP-CU180-06', mensaje: 'x', trazaId: 't-1' }, { status: 409, statusText: 'x' }] as const

function escribir(f: ComponentFixture<unknown>, etiqueta: string, valor: string): void {
  const rotulo = [...(f.nativeElement as HTMLElement).querySelectorAll('label')].find((l) => l.textContent?.trim() === etiqueta)!
  const campo = (f.nativeElement as HTMLElement).querySelector(`#${rotulo.htmlFor}`) as HTMLInputElement
  campo.value = valor
  campo.dispatchEvent(new Event('input'))
}

async function pantalla<T>(tipo: Type<T>, permisos: string[], id: string | null): Promise<{ f: ComponentFixture<T>; http: HttpTestingController; ir: ReturnType<typeof vi.spyOn> }> {
  const http = configurar(permisos, [enLaRuta(id)])
  const ir = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true)
  return { f: await montar(tipo), http, ir }
}

async function ficha(permisos: string[], a = aviso()) {
  const p = await pantalla(FichaDeAviso, permisos, ID)
  p.http.expectOne(`${BASE}/${ID}`).flush(a)
  p.http.expectOne(`${BASE}/${ID}/resultados`).flush({ medidas: MEDIDAS })
  p.http.expectOne(`${BASE}/publicos`).flush({ items: PUBLICOS })
  await esperar(p.f)
  return p
}

async function editor(id: string | null = null) {
  const p = await pantalla(EditorDeAviso, [GESTIONAR], id)
  p.http.expectOne(`${BASE}/publicos`).flush({ items: PUBLICOS })
  p.http.expectOne(`${BASE}/politica`).flush(POLITICA)
  await esperar(p.f)
  return p
}

describe('avisos · lista', () => {
  it('lista, dice la política provisoria y sigue el cursor del contrato', async () => {
    const { f, http } = await pantalla(PantallaDeAvisos, [GESTIONAR], null)
    http.expectOne(`${BASE}?limite=100`).flush({ items: [aviso()], proximoAntesDe: '2026-12-25T12:00:00Z', proximoAntesDeId: ID })
    http.expectOne(`${BASE}/politica`).flush(POLITICA)
    await esperar(f)
    expect(texto(f)).toContain('Novedades de enero')
    expect(texto(f)).toContain('No sale nada entre las 20:00 y las 09:00')
    expect(texto(f)).toContain('provisorios')
    expect(boton(f.nativeElement, 'Revisar y confirmar')).toBeUndefined()
    boton(f.nativeElement, /Cargar 100 más/)!.click()
    http.expectOne(`${BASE}?limite=100&antesDe=2026-12-25T12:00:00Z&antesDeId=${ID}`).flush({ items: [] })
    expect(await axe(f.nativeElement)).toHaveNoViolations()
  })

  it('vacía orienta; quien solo aprueba no escribe, y cambia la política', async () => {
    const { f, http } = await pantalla(PantallaDeAvisos, [APROBAR], null)
    http.expectOne(`${BASE}?limite=100`).flush({ items: [] })
    http.expectOne(`${BASE}/politica`).flush(POLITICA)
    await esperar(f)
    expect(texto(f)).toContain('Todavía no hay avisos.')
    expect(boton(document, 'Escribir un aviso')).toBeUndefined()
    boton(f.nativeElement, 'Revisar y confirmar')!.click()
    await esperar(f)
    boton(document, 'Guardar')!.click()
    const pedido = http.expectOne((r) => r.method === 'PUT')
    expect(pedido.request.body).toEqual({ descansoDesde: '20:00', descansoHasta: '09:00', maximoEnvios: 2, ventanaDias: 7 })
    pedido.flush({ ...POLITICA, provisoria: false })
    await esperar(f)
    expect(texto(f)).toContain('Rige desde ahora')
    expect(texto(f)).not.toContain('provisorios')
  })

  it('un error se dice y se reintenta', async () => {
    const { f, http } = await pantalla(PantallaDeAvisos, [GESTIONAR], null)
    http.expectOne(`${BASE}?limite=100`).flush(null, { status: 403, statusText: 'x' })
    http.expectOne(`${BASE}/politica`).flush(null, { status: 403, statusText: 'x' })
    await esperar(f)
    expect(boton(f.nativeElement, 'Volver a intentar')).toBeDefined()
  })
})

describe('avisos · escribir', () => {
  it('sin completar no manda nada y dice qué falta', async () => {
    const { f, http } = await editor()
    boton(f.nativeElement, 'Guardar borrador')!.click()
    await esperar(f)
    expect(texto(f)).toContain('Falta completar esto.')
    http.verify()
  })

  it('la vista previa muestra lo escrito; guarda el borrador y va a la ficha', async () => {
    const { f, http, ir } = await editor()
    escribir(f, 'Nombre para encontrarlo', 'Enero')
    escribir(f, 'Título', 'Hay novedades')
    escribir(f, 'Mensaje', 'Entrá a verlas.')
    await esperar(f)
    expect((f.nativeElement as HTMLElement).querySelector('.aviso')?.textContent).toContain('Hay novedades')
    expect(texto(f)).toContain('Hoy: 1.200 personas.')
    expect(await axe(f.nativeElement)).toHaveNoViolations()
    boton(f.nativeElement, 'Guardar borrador')!.click()
    const pedido = http.expectOne((r) => r.method === 'POST' && r.url === BASE)
    expect(pedido.request.body).toEqual({ nombre: 'Enero', titulo: 'Hay novedades', cuerpo: 'Entrá a verlas.', ruta: '/pasanaku', publico: 'TODOS', objetivo: 'INFORMAR' })
    expect(pedido.request.headers.get('Idempotency-Key')).toBeTruthy()
    pedido.flush(aviso())
    await esperar(f)
    expect(ir).toHaveBeenCalledWith(['/publicidad/avisos', ID])
  })

  it('corregir manda la edición leída; un conflicto se explica y no borra lo escrito', async () => {
    const { f, http, ir } = await editor(ID)
    http.expectOne(`${BASE}/${ID}`).flush(aviso())
    await esperar(f)
    escribir(f, 'Título', 'Otro título')
    boton(f.nativeElement, 'Guardar borrador')!.click()
    const pedido = http.expectOne((r) => r.method === 'PUT')
    expect(pedido.request.body).toMatchObject({ edicion: 3, titulo: 'Otro título' })
    pedido.flush(...CONFLICTO)
    await esperar(f)
    expect(texto(f)).toContain('El aviso cambió mientras lo mirabas.')
    expect((f.nativeElement as HTMLElement).querySelector('.aviso')?.textContent).toContain('Otro título')
    expect(ir).not.toHaveBeenCalled()
  })
})

describe('avisos · ficha', () => {
  it('lo que nadie mide dice «Sin medición», y cada número trae su definición', async () => {
    const { f } = await ficha([GESTIONAR], aviso({ estado: 'ENVIADA' }))
    expect(texto(f)).toContain('Sin medición')
    expect(texto(f)).toContain('No quiere decir que llegaron.')
    expect(texto(f)).toContain('Es el 12,5 % de los aceptados.')
    expect(await axe(f.nativeElement)).toHaveNoViolations()
  })

  it('quien aprueba ve a cuántas personas sale antes de confirmar, y aprueba la edición que miró', async () => {
    const { f, http } = await ficha([APROBAR], aviso({ estado: 'EN_REVISION' }))
    expect(boton(f.nativeElement, 'Corregir')).toBeUndefined()
    boton(f.nativeElement, 'Aprobar')!.click()
    await esperar(f)
    expect(document.body.textContent).toContain('Va a salir a 1.200 personas.')
    const enElDialogo = [...document.querySelectorAll('button')].filter((b) => b.textContent?.trim() === 'Aprobar').at(-1)!
    enElDialogo.click()
    const pedido = http.expectOne(`${BASE}/${ID}/aprobacion`)
    expect(pedido.request.body).toEqual({ edicion: 3 })
    pedido.flush(aviso({ estado: 'APROBADA' }))
    await esperar(f)
    expect(texto(f)).toContain('Aprobado')
  })

  it('a quien lo escribió no se le ofrece aprobarlo', async () => {
    const { f } = await ficha([APROBAR], aviso({ estado: 'EN_REVISION', creadaPorMi: true }))
    expect(boton(f.nativeElement, 'Aprobar')).toBeUndefined()
    expect(texto(f)).toContain('lo tiene que aprobar otra persona')
  })

  it('devolver exige decir qué corregir', async () => {
    const { f, http } = await ficha([APROBAR], aviso({ estado: 'EN_REVISION' }))
    boton(f.nativeElement, 'Devolver')!.click()
    await esperar(f)
    ;[...document.querySelectorAll('button')].filter((b) => b.textContent?.trim() === 'Devolver').at(-1)!.click()
    await esperar(f)
    expect(document.body.textContent).toContain('Contá qué hay que corregir.')
    http.verify()
  })

  it('probar en el teléfono: aceptada no promete que llegó; rechazada lo dice', async () => {
    const { f, http } = await ficha([GESTIONAR])
    boton(f.nativeElement, 'Probar en mi teléfono')!.click()
    http.expectOne(`${BASE}/${ID}/prueba`).flush({ resultado: 'ACEPTADA' })
    await esperar(f)
    expect(texto(f)).toContain('La prueba salió hacia tu teléfono.')
    boton(f.nativeElement, 'Probar en mi teléfono')!.click()
    http.expectOne(`${BASE}/${ID}/prueba`).flush({ resultado: 'NO_SALIO' })
    await esperar(f)
    expect(texto(f)).toContain('La prueba no salió')
  })
})
