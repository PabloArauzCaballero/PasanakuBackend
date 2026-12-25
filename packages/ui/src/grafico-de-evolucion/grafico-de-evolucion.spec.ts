import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { beforeEach, describe, expect, it } from 'vitest'
import { GraficoDeEvolucion, type PuntoDeEvolucion } from './grafico-de-evolucion'

const p = (periodo: string, valor?: string, corte?: boolean): PuntoDeEvolucion => ({ periodo, valor, texto: valor ? `Bs ${valor}` : 'Sin datos', corte })

function montar(puntos: PuntoDeEvolucion[]) {
  const fixture = TestBed.createComponent(GraficoDeEvolucion)
  fixture.componentRef.setInput('etiqueta', 'Saldo cargado')
  fixture.componentRef.setInput('puntos', puntos)
  fixture.detectChanges()
  const raiz = fixture.nativeElement as HTMLElement
  const control = raiz.querySelector<HTMLElement>('[role="slider"]')!
  const pulsar = (key: string) => {
    control.dispatchEvent(new KeyboardEvent('keydown', { key }))
    fixture.detectChanges()
  }
  return { raiz, control, pulsar }
}

describe('ap-grafico-de-evolucion', () => {
  beforeEach(() => TestBed.configureTestingModule({ providers: [provideZonelessChangeDetection()] }))

  it('un período sin dato corta la línea y la tabla lo dice, sin un cero', () => {
    const { raiz } = montar([p('enero', '10'), p('febrero', '20'), p('marzo'), p('abril', '30'), p('mayo', '40')])

    expect([...raiz.querySelectorAll('polyline')].map((l) => l.getAttribute('points'))).toEqual(['0,30 25,20', '75,10 100,0'])
    expect([...raiz.querySelectorAll('tbody tr')].map((f) => f.textContent!.trim())).toEqual(['eneroBs 10', 'febreroBs 20', 'marzoSin datos', 'abrilBs 30', 'mayoBs 40'])
  })

  it('un valor entre dos huecos se ve como punto', () => {
    const { raiz } = montar([p('enero', '10'), p('febrero'), p('marzo', '5'), p('abril')])

    expect(raiz.querySelectorAll('polyline')).toHaveLength(0)
    expect(raiz.querySelectorAll('.punto:not(.elegido)')).toHaveLength(2)
  })

  it('un cambio de fórmula no se une con lo anterior y se explica', () => {
    const { raiz } = montar([p('enero', '10'), p('febrero', '20'), p('marzo', '5', true), p('abril', '6')])

    expect(raiz.querySelectorAll('polyline')).toHaveLength(2)
    expect(raiz.textContent).toContain('cambió la fórmula')
  })

  it('con negativos la línea del cero queda en su lugar', () => {
    const { raiz } = montar([p('enero', '-10'), p('febrero', '30')])

    expect(raiz.querySelector('.base')!.getAttribute('y1')).toBe('30')
  })

  it('teclado: abre en el último, las flechas recorren y no se salen de los extremos', () => {
    const { control, pulsar, raiz } = montar([p('enero', '10'), p('febrero'), p('marzo', '30')])
    expect(control.getAttribute('aria-valuetext')).toBe('marzo: Bs 30')

    pulsar('ArrowLeft')
    expect(control.getAttribute('aria-valuetext')).toBe('febrero: Sin datos')
    pulsar('Home')
    pulsar('ArrowLeft')
    expect(control.getAttribute('aria-valuetext')).toBe('enero: Bs 10')
    expect(raiz.querySelector('.lectura')!.textContent).toBe('enero: Bs 10')
    pulsar('End')
    pulsar('ArrowRight')
    expect(control.getAttribute('aria-valuenow')).toBe('3')
  })
})
