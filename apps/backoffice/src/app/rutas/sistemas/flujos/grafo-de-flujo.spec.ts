import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { provideRouter } from '@angular/router'
import { describe, expect, it } from 'vitest'
import { ServicioFlujos } from './dominio/servicio-flujos'
import { GrafoDeFlujo } from './grafo-de-flujo'

function montar() {
  TestBed.configureTestingModule({ providers: [provideZonelessChangeDetection(), provideRouter([])] })
  const fixture = TestBed.createComponent(GrafoDeFlujo)
  fixture.componentRef.setInput('flujo', TestBed.inject(ServicioFlujos).flujos()[0])
  fixture.detectChanges()
  return fixture
}

const nivel = (el: HTMLElement) => el.querySelector('.nivel')!.textContent!.trim()

describe('GrafoDeFlujo · zoom y teclado', () => {
  it('los botones acercan y alejan, y el nivel se anuncia', () => {
    const fixture = montar()
    const el = fixture.nativeElement as HTMLElement
    expect(nivel(el)).toBe('100 %')
    const [alejar, acercar] = [...el.querySelectorAll<HTMLButtonElement>(".controles ap-boton button")] as [HTMLButtonElement, HTMLButtonElement]
    acercar.click()
    fixture.detectChanges()
    expect(nivel(el)).toBe('120 %')
    alejar.click()
    alejar.click()
    fixture.detectChanges()
    expect(nivel(el)).toBe('80 %')
  })

  it('con el foco en el visor, + / − / 0 cambian el zoom', () => {
    const fixture = montar()
    const el = fixture.nativeElement as HTMLElement
    const visor = el.querySelector<HTMLElement>('.visor')!
    expect(visor.tabIndex).toBe(0)
    visor.dispatchEvent(new KeyboardEvent('keydown', { key: '-' }))
    fixture.detectChanges()
    expect(nivel(el)).toBe('80 %')
    visor.dispatchEvent(new KeyboardEvent('keydown', { key: '0' }))
    fixture.detectChanges()
    expect(nivel(el)).toBe('100 %')
  })

  it('no baja del mínimo: el botón Alejar se deshabilita', () => {
    const fixture = montar()
    const el = fixture.nativeElement as HTMLElement
    const alejar = el.querySelector<HTMLButtonElement>('.controles ap-boton button')!
    for (let i = 0; i < 10; i++) alejar.click()
    fixture.detectChanges()
    expect(nivel(el)).toBe('40 %')
    expect(alejar.disabled).toBe(true)
  })

  it('cada paso asíncrono es enfocable aunque no sea enlace', () => {
    const el = montar().nativeElement as HTMLElement
    el.querySelectorAll<HTMLElement>('ap-nodo-de-flujo .asincrono').forEach((n) => expect(n.tabIndex).toBe(0))
  })
})
