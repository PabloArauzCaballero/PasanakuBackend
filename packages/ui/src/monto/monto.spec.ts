import { Component } from '@angular/core'
import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import vectores from '@aportaya/tokens/vectores/monto.json'
import { describe, expect, it } from 'vitest'
import { Monto } from './monto'

@Component({ imports: [Monto], template: `<ap-monto monto="1240.00" moneda="BOB" etiqueta="Saldo disponible" />` })
class Anfitrion {}

describe('ap-monto', () => {
  it('formatea como la maqueta y se anuncia con su concepto', async () => {
    TestBed.configureTestingModule({ providers: [provideZonelessChangeDetection()] })
    const fixture = TestBed.createComponent(Anfitrion)
    await fixture.whenStable()
    const el = fixture.nativeElement.querySelector('ap-monto') as HTMLElement
    expect(el.textContent).toBe('Bs 1.240,00')
    expect(el.getAttribute('aria-label')).toBe('Saldo disponible: Bs 1.240,00')
    // Sin rol, el nombre de un elemento genérico no llega al lector de pantalla: la cifra quedaba muda.
    expect(el.getAttribute('role')).toBe('img')
  })

  it('pasa los mismos vectores que el Monto de Flutter', async () => {
    TestBed.configureTestingModule({ providers: [provideZonelessChangeDetection()] })
    const fixture = TestBed.createComponent(Monto)
    // detectChanges sincrónico y no `await whenStable()` por vector: 500 vueltas
    // asíncronas pasaban de los 5 s del runner (vencía siempre, también en 22c5e687).
    // Lo que se compara es lo mismo: el texto renderizado de cada vector.
    for (const v of vectores.slice(0, 500)) {
      fixture.componentRef.setInput('monto', v.monto)
      fixture.componentRef.setInput('moneda', v.moneda)
      fixture.detectChanges()
      expect(fixture.nativeElement.textContent).toBe(v.esperado)
    }
  })
})
