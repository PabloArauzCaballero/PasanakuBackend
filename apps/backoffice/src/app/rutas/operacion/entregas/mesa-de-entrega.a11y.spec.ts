import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { provideRouter } from '@angular/router'
import { axe } from 'vitest-axe'
import { describe, expect, it } from 'vitest'
import { MesaDeEntrega } from './mesa-de-entrega'

/** Accesibilidad (axe) y contenido de la pantalla de entregas (D35: explica, no opera; no hay formularios ni red). */
describe('Entregas · accesibilidad (axe) y contenido', () => {
  const montar = () => {
    TestBed.configureTestingModule({ providers: [provideZonelessChangeDetection(), provideRouter([])] })
    const f = TestBed.createComponent(MesaDeEntrega)
    f.detectChanges()
    return f
  }

  it('sin violaciones', async () => {
    const f = montar()
    await f.whenStable()
    expect((await axe(f.nativeElement as HTMLElement)).violations).toEqual([])
  })

  it('dice que nadie fondea, autoriza ni emite a mano y lista los cuatro pasos del sistema', () => {
    const f = montar()
    const texto = (f.nativeElement as HTMLElement).textContent ?? ''
    expect(texto).toContain('Nadie fondea, autoriza ni emite a mano')
    expect((f.nativeElement as HTMLElement).querySelectorAll('ol.pasos li')).toHaveLength(4)
  })

  it('no ofrece ningún botón ni campo que mande datos: el único camino es el enlace a la bandeja de desembolsos', () => {
    const f = montar()
    const el = f.nativeElement as HTMLElement
    expect(el.querySelectorAll('button, input, select, textarea, form')).toHaveLength(0)
    expect(el.querySelector('a.accion')?.getAttribute('href')).toBe('/operacion/desembolsos')
  })
})
