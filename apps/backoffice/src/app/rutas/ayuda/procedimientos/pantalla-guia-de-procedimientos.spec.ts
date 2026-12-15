import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { provideRouter, Router } from '@angular/router'
import { RouterTestingHarness } from '@angular/router/testing'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { rutasAyuda } from '../ayuda.routes'
import { GUIA } from './guia'

describe('PantallaGuiaDeProcedimientos', () => {
  const scrollOriginal = Element.prototype.scrollIntoView
  afterEach(() => {
    Element.prototype.scrollIntoView = scrollOriginal
    vi.unstubAllGlobals()
  })

  beforeEach(() => {
    // jsdom has neither layout scrolling nor media queries; the browser does (Playwright covers the real scroll).
    Element.prototype.scrollIntoView = vi.fn()
    vi.stubGlobal('matchMedia', vi.fn(() => ({ matches: true })))
    TestBed.configureTestingModule({ providers: [provideZonelessChangeDetection(), provideRouter([{ path: 'ayuda', children: rutasAyuda }])] })
  })

  it('correcto: la ruta carga la guía con una sección por módulo y su índice', async () => {
    const harness = await RouterTestingHarness.create('/ayuda/procedimientos')
    const el = harness.routeNativeElement!
    expect(el.querySelector('h1')?.textContent).toContain('Guía de procedimientos')
    expect(el.querySelectorAll('section.modulo')).toHaveLength(GUIA.length)
    expect(el.querySelectorAll('nav[aria-label="Módulos de la guía"] a')).toHaveLength(GUIA.length)
    const billetera = el.querySelector('#proc-tutorial-operacion-billetera')
    expect(billetera?.closest('section')?.id).toBe('proc-modulo-operacion')
    expect(billetera?.querySelectorAll('ol > li').length).toBeGreaterThan(1)
  })

  it('conserva las seis explicaciones de identidad y sus fuentes en la guía única', async () => {
    const harness = await RouterTestingHarness.create('/ayuda/procedimientos')
    const detalle = harness.routeNativeElement!.querySelector('#proc-verificacion-identidad')!
    const titulos = Array.from(detalle.querySelectorAll('section h4')).map((h) => h.textContent?.trim())
    expect(titulos).toEqual(['Para qué existe esta revisión (negocio)', 'El recorrido de un expediente', 'Las reglas que hace cumplir el servidor', 'Por qué decide una persona y no un motor', 'Datos personales: qué se ve y qué no', 'Qué pasa por detrás (sistema)'])
    expect(detalle.textContent).toContain('AP-CU01-09')
    expect(detalle.querySelectorAll('.fuente')).toHaveLength(6)
  })

  it('límite: con fragmento, la sección pedida recibe el foco', async () => {
    const vista = GUIA.find((m) => m.vistas.length > 0)!.vistas[0]!
    const harness = await RouterTestingHarness.create()
    await harness.navigateByUrl(`/ayuda/procedimientos#${vista.id}`)
    await harness.fixture.whenStable()
    await new Promise((r) => requestAnimationFrame(r))
    expect(document.activeElement?.id).toBe(vista.id)
  })

  it('inválido: un fragmento desconocido no rompe la pantalla ni mueve el foco', async () => {
    const harness = await RouterTestingHarness.create()
    await harness.navigateByUrl('/ayuda/procedimientos#proc-no-existe')
    await harness.fixture.whenStable()
    expect(harness.routeNativeElement!.querySelectorAll('section.modulo')).toHaveLength(GUIA.length)
    expect(document.activeElement?.closest('section.modulo')).toBeNull()
    expect(TestBed.inject(Router).url).toBe('/ayuda/procedimientos#proc-no-existe')
  })
})
