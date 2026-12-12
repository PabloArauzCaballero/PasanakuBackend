import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { describe, expect, it } from 'vitest'
import { axe } from 'vitest-axe'
import { CajonFichaDeServicio } from './cajon-ficha-de-servicio'
import { PUERTO_FICHA_DE_SERVICIO, type Ficha } from '../dominio/ficha-de-servicio'

// Synthetic card (declared as such).
const FICHA: Ficha = {
  id: 'kyc',
  icono: 'escudo',
  proposito: 'Expediente de identidad.',
  lenguaje: 'Java 21',
  stack: ['Java 21', 'Spring Boot 3.5.16'],
  identidad: [{ etiqueta: 'Esquema', valor: 'kyc', mono: true }],
  contrato: [{ etiqueta: 'Rutas declaradas', valor: 14 }],
  salud: [{ etiqueta: 'Veredicto del SLO', valor: 'SLO incumplido: el presupuesto de error se agotó', tono: 'aviso' }],
  incidentes: [],
}

async function abrir(obtener: (id: string) => Promise<Ficha>, esperar = true) {
  TestBed.configureTestingModule({ providers: [provideZonelessChangeDetection(), { provide: PUERTO_FICHA_DE_SERVICIO, useValue: { obtener } }] })
  const fixture = TestBed.createComponent(CajonFichaDeServicio)
  fixture.componentRef.setInput('servicioId', 'kyc')
  fixture.componentRef.setInput('abierto', true)
  fixture.detectChanges()
  if (esperar) await fixture.whenStable()
  fixture.detectChanges()
  return fixture
}

describe('CajonFichaDeServicio · los estados', () => {
  it('cerrado: no pide nada al servidor', async () => {
    const pedidos: string[] = []
    TestBed.configureTestingModule({ providers: [provideZonelessChangeDetection(), { provide: PUERTO_FICHA_DE_SERVICIO, useValue: { obtener: (id: string) => (pedidos.push(id), Promise.resolve(FICHA)) } }] })
    const fixture = TestBed.createComponent(CajonFichaDeServicio)
    fixture.componentRef.setInput('servicioId', 'kyc')
    fixture.detectChanges()
    await fixture.whenStable()
    expect(pedidos).toEqual([])
  })

  it('cargando: muestra la carga mientras la ficha no llegó', async () => {
    const el: HTMLElement = (await abrir(() => new Promise(() => {}), false)).nativeElement
    expect(el.querySelector('ap-esqueleto')).toBeTruthy()
  })

  it('datos: propósito, stack, secciones y el vacío orientador de incidentes', async () => {
    const el: HTMLElement = (await abrir(() => Promise.resolve(FICHA))).nativeElement
    expect(el.textContent).toContain('Expediente de identidad.')
    expect(el.querySelector('[aria-label="Lenguaje y stack"]')?.textContent).toContain('Spring Boot 3.5.16')
    expect(el.textContent).toContain('SLO incumplido: el presupuesto de error se agotó')
    expect(el.textContent).toContain('No hay incidentes registrados para este servicio')
  })

  it('error: dice qué pasó y ofrece reintentar, sin el error crudo', async () => {
    let intentos = 0
    const fixture = await abrir(() => (intentos++, Promise.reject(Object.assign(new Error('503'), { mensaje: 'No pudimos cargar la ficha. Probá de nuevo.' }))))
    const el: HTMLElement = fixture.nativeElement
    expect(el.querySelector('[role="alert"]')?.textContent).toContain('No pudimos cargar la ficha')
    const reintentar = [...el.querySelectorAll('button')].find((b) => /volver a intentar|reintentar/i.test(b.textContent ?? ''))
    expect(reintentar).toBeTruthy()
    reintentar!.click()
    fixture.detectChanges()
    await fixture.whenStable()
    expect(intentos).toBe(2)
  })

  it('accesibilidad: sin violaciones con la ficha cargada', async () => {
    const fixture = await abrir(() => Promise.resolve(FICHA))
    expect(await axe(fixture.nativeElement)).toHaveNoViolations()
  })
})
