import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { provideRouter } from '@angular/router'
import { beforeEach, describe, expect, it } from 'vitest'
import { Sesion } from '../nucleo/sesion'
import { MenuDeUsuario } from './menu-de-usuario'

describe('MenuDeUsuario', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideZonelessChangeDetection(), provideRouter([]), { provide: Sesion, useValue: { rol: () => null } }],
    })
  })

  // En móvil el texto del rol se oculta con CSS y el avatar es aria-hidden: sin aria-label el botón quedaba sin nombre (axe button-name).
  it('el disparador tiene nombre accesible que incluye el rol visible', async () => {
    const fixture = TestBed.createComponent(MenuDeUsuario)
    await fixture.whenStable()
    const boton: HTMLButtonElement = fixture.nativeElement.querySelector('button.disparador')
    expect(boton.getAttribute('aria-label')).toBe('Cuenta: Operador')
    expect(boton.getAttribute('aria-haspopup')).toBe('menu')
  })
})
