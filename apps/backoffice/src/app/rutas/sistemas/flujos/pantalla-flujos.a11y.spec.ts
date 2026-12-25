import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { provideRouter } from '@angular/router'
import { axe } from 'vitest-axe'
import { describe, expect, it } from 'vitest'
import { PantallaFlujos } from './pantalla-flujos'

describe('PantallaFlujos · accesibilidad', () => {
  it('sin violaciones serias con el grafo y la lista alternativa', async () => {
    TestBed.configureTestingModule({ providers: [provideZonelessChangeDetection(), provideRouter([])] })
    const fixture = TestBed.createComponent(PantallaFlujos)
    fixture.detectChanges()
    await fixture.whenStable()
    fixture.nativeElement.querySelector('details')?.setAttribute('open', '')
    fixture.detectChanges()
    expect(await axe(fixture.nativeElement)).toHaveNoViolations()
  })
})
