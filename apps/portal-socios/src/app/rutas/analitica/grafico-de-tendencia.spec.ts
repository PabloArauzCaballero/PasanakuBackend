import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { describe, expect, it } from 'vitest'
import { analitica } from '../../../../pruebas/doble/publicidad'
import { estabilizar } from '../../../../pruebas/entorno'
import type { Semana } from './dominio/analitica'
import { GraficoDeTendencia } from './grafico-de-tendencia'

async function montar(semanas: Semana[]) {
  TestBed.configureTestingModule({ providers: [provideZonelessChangeDetection()] })
  const f = TestBed.createComponent(GraficoDeTendencia)
  f.componentRef.setInput('semanas', semanas)
  await estabilizar()
  return f.nativeElement as HTMLElement
}
const tramos = (d: string | null | undefined) => (d ?? '').split(' ').filter((c) => c.startsWith('M')).length
const xs = (el: HTMLElement) => [...el.querySelectorAll('circle.punto')].map((c) => Number(c.getAttribute('cx')))

describe('Tendencia semanal (R0-637 H1: el eje de tiempo no miente)', () => {
  it('con semanas seguidas dibuja un solo tramo', async () => {
    const el = await montar(analitica.ok.tendencia)
    expect(tramos(el.querySelector('path.linea')?.getAttribute('d'))).toBe(1)
    expect(xs(el)).toHaveLength(6)
  })

  it('cada punto se ubica por su semana: siete semanas vacías ocupan su lugar en el eje', async () => {
    const el = await montar(analitica.conHuecos.tendencia)
    const [a, b, c] = xs(el)
    expect(xs(el)).toHaveLength(3)
    expect(b! - a!).toBeCloseTo(8 * (c! - b!), 5)
  })

  it('la línea y el área se cortan en el hueco: no se une el 7-sep con el 2-nov', async () => {
    const el = await montar(analitica.conHuecos.tendencia)
    const d = el.querySelector('path.linea')?.getAttribute('d')
    expect(tramos(d)).toBe(1)
    expect([...el.querySelectorAll('path.area')].length).toBe(1)
    expect(d!.match(/[ML]/g)).toHaveLength(2)
  })

  it('rotula las semanas sin reseñas en el eje y lo dice el resumen accesible', async () => {
    const el = await montar(analitica.conHuecos.tendencia)
    expect(el.textContent).toContain('sin reseñas')
    expect(el.querySelector('svg')!.getAttribute('aria-label')).toContain('7 semanas sin reseñas')
  })
})
