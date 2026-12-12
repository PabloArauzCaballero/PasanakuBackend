import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { provideRouter } from '@angular/router'
import { describe, expect, it } from 'vitest'
import { ServicioFlujos } from './dominio/servicio-flujos'
import { PantallaFlujos } from './pantalla-flujos'

function montar(flujos?: unknown[]) {
  const providers: unknown[] = [provideZonelessChangeDetection(), provideRouter([])]
  if (flujos) providers.push({ provide: ServicioFlujos, useValue: { flujos: () => flujos, buscarPorId: () => undefined } })
  TestBed.configureTestingModule({ providers: providers as never[] })
  const fixture = TestBed.createComponent(PantallaFlujos)
  fixture.detectChanges()
  return fixture.nativeElement as HTMLElement
}

describe('PantallaFlujos · grafo del catálogo real', () => {
  it('reemplaza la lista plana por el grafo del primer flujo, con un nodo por paso', () => {
    const el = montar()
    expect(el.querySelector('ap-grafo-de-flujo')).toBeTruthy()
    const servicio = TestBed.inject(ServicioFlujos)
    const primero = servicio.flujos()[0]!
    expect(el.querySelectorAll('ap-nodo-de-flujo').length).toBe(primero.nodos.length + 1)
  })

  it('un paso con operación es un enlace a su ficha', () => {
    const el = montar()
    const enlace = el.querySelector<HTMLAnchorElement>('ap-nodo-de-flujo a')!
    expect(enlace.getAttribute('href')).toMatch(/^\/sistemas\/operaciones\/[a-z-]+-\w+$/)
    expect(enlace.getAttribute('aria-label')).toContain('abre su ficha')
  })

  it('los 15 flujos del catálogo tienen pasos', () => {
    montar()
    const flujos = TestBed.inject(ServicioFlujos).flujos()
    expect(flujos.length).toBe(15)
    expect(flujos.filter((f) => f.nodos.length === 0).map((f) => f.id)).toEqual([])
  })

  it('vacío: sin flujos orienta a dónde se escriben', () => {
    const el = montar([])
    expect(el.textContent).toContain('Todavía no hay flujos catalogados')
    expect(el.querySelector('ap-grafo-de-flujo')).toBeNull()
  })
})
