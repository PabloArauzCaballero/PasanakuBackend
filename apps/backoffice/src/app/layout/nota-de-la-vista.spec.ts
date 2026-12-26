import { Component, provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { provideRouter, Router } from '@angular/router'
import { beforeEach, describe, expect, it } from 'vitest'
import { CARGAR_LA_GUIA, NotaDeLaVista } from './nota-de-la-vista'

@Component({ template: '' })
class Vacia {}

describe('NotaDeLaVista · «Sobre esta pantalla»', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideZonelessChangeDetection(), provideRouter([{ path: 'a', component: Vacia }, { path: 'b', component: Vacia }])],
    })
  })

  async function montar() {
    await TestBed.inject(Router).navigateByUrl('/a')
    const fixture = TestBed.createComponent(NotaDeLaVista)
    fixture.componentRef.setInput('texto', 'Qué muestra esta pantalla.')
    await fixture.whenStable()
    const el = fixture.nativeElement as HTMLElement
    const boton = el.querySelector('button')!
    return { fixture, el, boton }
  }

  it('correcto: plegada de entrada; el botón tiene nombre y abre el panel con el texto', async () => {
    const { fixture, el, boton } = await montar()
    expect(boton.getAttribute('aria-label')).toBe('Sobre esta pantalla')
    expect(boton.getAttribute('aria-expanded')).toBe('false')
    expect(el.querySelector('[role="note"]')).toBeNull()
    boton.click()
    await fixture.whenStable()
    expect(boton.getAttribute('aria-expanded')).toBe('true')
    expect(el.querySelector('[role="note"]')?.textContent?.trim()).toBe('Qué muestra esta pantalla.')
  })

  it('límite: Escape la cierra', async () => {
    const { fixture, el, boton } = await montar()
    boton.click()
    await fixture.whenStable()
    el.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape' }))
    await fixture.whenStable()
    expect(el.querySelector('[role="note"]')).toBeNull()
  })

  it('inválido: al navegar a otra pantalla la nota de la anterior no queda abierta', async () => {
    const { fixture, el, boton } = await montar()
    boton.click()
    await fixture.whenStable()
    await TestBed.inject(Router).navigateByUrl('/b')
    await fixture.whenStable()
    expect(el.querySelector('[role="note"]')).toBeNull()
  })

  describe('«Ver procedimiento»', () => {
    async function montarEn(url: string, texto: string | null) {
      TestBed.resetTestingModule()
      TestBed.configureTestingModule({
        providers: [provideZonelessChangeDetection(), provideRouter([{ path: '**', component: Vacia }])],
      })
      await TestBed.inject(Router).navigateByUrl(url)
      const fixture = TestBed.createComponent(NotaDeLaVista)
      fixture.componentRef.setInput('texto', texto)
      await fixture.whenStable()
      return fixture.nativeElement as HTMLElement
    }

    it('correcto: en una pantalla explicada, el enlace lleva a su sección de la guía', async () => {
      const el = await montarEn('/operacion/billetera/cta-1', 'Qué muestra.')
      const enlace = el.querySelector<HTMLAnchorElement>('a.procedimiento')!
      expect(enlace.textContent?.trim()).toBe('Ver procedimiento')
      expect(enlace.getAttribute('aria-label')).toBe('Ver procedimiento de esta pantalla')
      expect(enlace.getAttribute('href')).toMatch(/^\/ayuda\/procedimientos#proc-operacion-billetera/)
    })

    it('límite: sin nota fijada el enlace sigue y el botón ⓘ no se pinta', async () => {
      const el = await montarEn('/configuracion', null)
      expect(el.querySelector('button')).toBeNull()
      expect(el.querySelector('a.procedimiento')?.getAttribute('href')).toMatch(/^\/ayuda\/procedimientos#proc-/)
    })

    it('inválido: si la guía no se pudo bajar, el enlace lleva a la guía entera; al navegar se pide de nuevo y vuelve la sección', async () => {
      let intentos = 0
      TestBed.resetTestingModule()
      TestBed.configureTestingModule({
        providers: [
          provideZonelessChangeDetection(),
          provideRouter([{ path: '**', component: Vacia }]),
          { provide: CARGAR_LA_GUIA, useValue: () => (++intentos === 1 ? Promise.reject(new TypeError('Failed to fetch')) : import('../rutas/ayuda/procedimientos/guia')) },
        ],
      })
      const router = TestBed.inject(Router)
      await router.navigateByUrl('/operacion/custodia')
      const fixture = TestBed.createComponent(NotaDeLaVista)
      fixture.componentRef.setInput('texto', 'Qué muestra.')
      await fixture.whenStable()
      const el = fixture.nativeElement as HTMLElement
      const enlace = () => el.querySelector<HTMLAnchorElement>('a.procedimiento')?.getAttribute('href')
      expect(enlace()).toBe('/ayuda/procedimientos')
      el.querySelector<HTMLButtonElement>('button')!.click()
      await fixture.whenStable()
      expect(el.querySelector('[role="note"]')?.textContent).toContain('Qué muestra.')

      await router.navigateByUrl('/operacion/reclamos')
      await fixture.whenStable()
      expect(intentos).toBe(2)
      expect(enlace()).toMatch(/^\/ayuda\/procedimientos#proc-/)
      await router.navigateByUrl('/configuracion')
      await fixture.whenStable()
      expect(intentos).toBe(2)
    })

    it('límite: si se navega con el pedido en vuelo y ese falla, se pide una vez más y vuelve la sección', async () => {
      const fallar: (() => void)[] = []
      let intentos = 0
      TestBed.resetTestingModule()
      TestBed.configureTestingModule({
        providers: [
          provideZonelessChangeDetection(),
          provideRouter([{ path: '**', component: Vacia }]),
          {
            provide: CARGAR_LA_GUIA,
            useValue: () =>
              ++intentos === 1
                ? new Promise((_, rechazar) => fallar.push(() => rechazar(new TypeError('Failed to fetch'))))
                : import('../rutas/ayuda/procedimientos/guia'),
          },
        ],
      })
      const router = TestBed.inject(Router)
      await router.navigateByUrl('/operacion/custodia')
      const fixture = TestBed.createComponent(NotaDeLaVista)
      fixture.detectChanges()
      await router.navigateByUrl('/operacion/reclamos')
      fixture.detectChanges()
      expect(intentos).toBe(1)

      fallar[0]!()
      await fixture.whenStable()
      expect(intentos).toBe(2)
      const enlace = (fixture.nativeElement as HTMLElement).querySelector('a.procedimiento')
      expect(enlace?.getAttribute('href')).toMatch(/^\/ayuda\/procedimientos#proc-/)
    })

    it('inválido: una URL sin explicación ni la propia guía pintan un enlace', async () => {
      expect((await montarEn('/no-existe', null)).querySelector('a.procedimiento')).toBeNull()
      expect((await montarEn('/ayuda/procedimientos', null)).querySelector('a.procedimiento')).toBeNull()
    })
  })
})
