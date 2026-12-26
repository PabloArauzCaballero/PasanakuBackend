import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { axe } from 'vitest-axe'
import { beforeEach, describe, expect, it } from 'vitest'
import { GraficoDeEvolucion } from './grafico-de-evolucion'

describe('ap-grafico-de-evolucion · accesibilidad', () => {
  beforeEach(() => TestBed.configureTestingModule({ providers: [provideZonelessChangeDetection()] }))
  for (const tema of ['light', 'dark'] as const) {
    it(`sin violaciones, con un hueco y un cambio de fórmula, tema ${tema}`, async () => {
      document.documentElement.setAttribute('data-theme', tema)
      const fixture = TestBed.createComponent(GraficoDeEvolucion)
      fixture.componentRef.setInput('etiqueta', 'Saldo cargado')
      fixture.componentRef.setInput('puntos', [
        { periodo: 'enero', valor: '10', texto: 'Bs 10' },
        { periodo: 'febrero', texto: 'Sin datos' },
        { periodo: 'marzo', valor: '20', texto: 'Bs 20', corte: true },
      ])
      fixture.detectChanges()
      expect(await axe(fixture.nativeElement, { rules: { 'color-contrast': { enabled: false } } })).toHaveNoViolations()
    })
  }
})
