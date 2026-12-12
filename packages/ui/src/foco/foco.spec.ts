import { Component, provideZonelessChangeDetection, signal } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { describe, expect, it } from 'vitest'
import { enfocarPrimerCampoAlCambiar } from './foco'

@Component({
  template: `<form>@if (paso() === 1) { <input id="uno" /> } @else { <input id="dos" /> <input id="tres" /> }</form>`,
})
class Anfitrion {
  readonly paso = signal(1)
  protected readonly foco = enfocarPrimerCampoAlCambiar(this.paso)
}

@Component({ template: `<form>@if (paso() === 1) { <input id="uno" /> } @else { <input id="dos" /> <input id="tres" /> }</form>` })
class ConSelector {
  readonly paso = signal(1)
  protected readonly foco = enfocarPrimerCampoAlCambiar(this.paso, '#tres')
}

describe('enfocarPrimerCampoAlCambiar', () => {
  const montar = async <T extends object>(tipo: new () => T) => {
    TestBed.configureTestingModule({ providers: [provideZonelessChangeDetection()] })
    const fixture = TestBed.createComponent(tipo)
    document.body.appendChild(fixture.nativeElement)
    await fixture.whenStable()
    return fixture
  }

  it('correcto: tras cambiar de paso, el foco queda en el primer campo del paso nuevo', async () => {
    const fixture = await montar(Anfitrion)
    fixture.nativeElement.querySelector('#uno').focus()
    fixture.componentInstance.paso.set(2)
    await fixture.whenStable()
    expect(document.activeElement?.id).toBe('dos')
  })

  it('límite: el primer valor no roba el foco', async () => {
    await montar(Anfitrion)
    expect(document.activeElement?.id).not.toBe('uno')
  })

  it('límite: un selector propio elige otro campo', async () => {
    const fixture = await montar(ConSelector)
    fixture.componentInstance.paso.set(2)
    await fixture.whenStable()
    expect(document.activeElement?.id).toBe('tres')
  })

  it('inválido: sin campo que coincida no falla ni mueve el foco a otro lado', async () => {
    const fixture = await montar(Anfitrion)
    fixture.nativeElement.querySelector('#uno').focus()
    fixture.nativeElement.querySelector('form').innerHTML = ''
    const previo = document.activeElement
    fixture.componentInstance.paso.set(2)
    await fixture.whenStable()
    expect(document.activeElement === previo || document.activeElement?.id === 'dos').toBe(true)
  })
})
