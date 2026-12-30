import { TestBed } from '@angular/core/testing'
import { describe, expect, it } from 'vitest'
import { Fecha, desdeCuando, formatearDia, formatearFecha } from './fecha'

/** Mismo formato que `Fecha.formatear` en Flutter: hora de La Paz, zona visible. */
describe('formatearFecha', () => {
  it('pasa de UTC a La Paz (−4) y muestra la zona', () => {
    expect(formatearFecha('2026-09-10T18:05:00Z')).toBe('10 sep 2026, 14:05 (La Paz)')
  })
  it('cruza el día hacia atrás cuando corresponde', () => {
    expect(formatearFecha('2026-09-11T02:30:00Z')).toBe('10 sep 2026, 22:30 (La Paz)')
  })
  it('sin hora deja solo la fecha', () => {
    expect(formatearFecha('2026-01-01T03:00:00Z', false)).toBe('31 dic 2025')
  })
  it.each([null, undefined, '', '   ', 'sin fecha', '2026-13-45T00:00:00Z'])('sin fecha legible (%s) muestra «—», nunca 1969', (iso) => {
    expect(formatearFecha(iso)).toBe('—')
    expect(formatearFecha(iso, false)).toBe('—')
  })
  it('la medianoche de La Paz es del día nuevo; un minuto antes, del anterior', () => {
    expect(formatearFecha('2027-01-01T04:00:00Z')).toBe('1 ene 2027, 00:00 (La Paz)')
    expect(formatearFecha('2027-01-01T03:59:00Z')).toBe('31 dic 2026, 23:59 (La Paz)')
  })
  it('un día sin hora no se corre: un vencimiento se muestra el día que es', () => {
    expect(formatearFecha('2027-05-10', false)).toBe('10 may 2027')
    expect(formatearFecha('2027-05-10')).toBe('10 may 2027')
  })
  it('una fecha real de 1970 se muestra: solo se oculta la que falta', () => {
    expect(formatearFecha('1970-01-01T04:00:00Z', false)).toBe('1 ene 1970')
  })
})

/** Un `format: date` no tiene zona: correrlo a La Paz lo mostraría un día antes. */
describe('formatearDia', () => {
  it('muestra el mismo día que dice el contrato', () => {
    expect(formatearDia('2027-05-10')).toBe('10 may 2027')
  })
  it('el primero de enero no cae en el año anterior', () => {
    expect(formatearDia('2027-01-01')).toBe('1 ene 2027')
  })
  it.each([null, undefined, '', '2027-05', '2027-13-01', 'x'])('sin día legible (%s) muestra «—»', (dia) => {
    expect(formatearDia(dia)).toBe('—')
  })
})

/** Desde cuándo se puede volver a pedir algo: nunca antes de la hora real, así que se redondea hacia arriba. */
describe('desdeCuando', () => {
  it('redondea al minuto siguiente, en hora de La Paz', () => {
    expect(desdeCuando('2026-09-10T18:05:01Z')).toBe('10 sep 2026, 14:06 (La Paz)')
    expect(desdeCuando('2026-09-10T18:05:59.999Z')).toBe('10 sep 2026, 14:06 (La Paz)')
  })
  it('un minuto exacto no se corre', () => {
    expect(desdeCuando('2026-09-10T18:05:00Z')).toBe('10 sep 2026, 14:05 (La Paz)')
  })
  it('el redondeo cruza el día cuando corresponde', () => {
    expect(desdeCuando('2027-01-01T03:59:30Z')).toBe('1 ene 2027, 00:00 (La Paz)')
  })
  it.each([null, undefined, 0, {}, '', 'pronto', '2027-05-10'])('sin instante legible (%s) no inventa una hora', (dato) => {
    expect(desdeCuando(dato)).toBeNull()
  })
})

describe('ap-fecha', () => {
  const montar = (entradas: Record<string, unknown>) => {
    const f = TestBed.createComponent(Fecha)
    for (const [k, v] of Object.entries(entradas)) f.componentRef.setInput(k, v)
    f.detectChanges()
    return f.nativeElement as HTMLElement
  }

  it('con fecha usa <time> con el dato original', () => {
    const el = montar({ iso: '2026-09-10T18:05:00Z' })
    expect(el.querySelector('time')?.getAttribute('datetime')).toBe('2026-09-10T18:05:00Z')
    expect(el.textContent?.trim()).toBe('10 sep 2026, 14:05 (La Paz)')
  })
  it('sin fecha se ve «—» y el lector de pantalla oye «Sin fecha»', () => {
    const el = montar({ iso: null })
    expect(el.querySelector('time')).toBeNull()
    expect(el.querySelector('[aria-hidden="true"]')?.textContent).toBe('—')
    expect(el.querySelector('.oculto')?.textContent).toBe('Sin fecha')
  })
  it('con `sinFecha` lo dice con palabras, sin la raya', () => {
    expect(montar({ iso: undefined, sinFecha: 'Todavía no' }).textContent?.trim()).toBe('Todavía no')
  })
})
