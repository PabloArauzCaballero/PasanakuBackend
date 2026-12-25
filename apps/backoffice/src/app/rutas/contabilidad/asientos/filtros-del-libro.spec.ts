import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { describe, expect, it } from 'vitest'
import type { Filtros } from '../dominio/cu192-libro'
import { esDia } from '../dominio/filtros-en-la-url'
import { boton } from '../listado/libro.apoyo'
import { FiltrosDelLibro } from './filtros-del-libro'

describe('Filtros del libro', () => {
  function montar(vigentes: Filtros) {
    TestBed.configureTestingModule({ providers: [provideZonelessChangeDetection()] })
    const f = TestBed.createComponent(FiltrosDelLibro)
    f.componentRef.setInput('vigentes', vigentes)
    const emitidos: Filtros[] = []
    f.componentInstance.aplicar.subscribe((x) => emitidos.push(x))
    f.detectChanges()
    return { f, el: f.nativeElement as HTMLElement, emitidos }
  }

  it('no aplica un rango al revés y lo dice en el campo', () => {
    const { f, el, emitidos } = montar({ desde: '2026-12-10', hasta: '2026-12-01' })
    expect(el.textContent).toContain('anterior a «Desde»')
    expect(boton(el, 'Aplicar filtros')!.disabled).toBe(true)
    el.querySelector('form')!.dispatchEvent(new Event('submit'))
    expect(emitidos).toEqual([])
    f.componentRef.setInput('vigentes', { desde: '2026-12-10', hasta: '2026-12-10' })
    f.detectChanges()
    el.querySelector('form')!.dispatchEvent(new Event('submit'))
    expect(emitidos).toEqual([{ desde: '2026-12-10', hasta: '2026-12-10' }])
  })

  it('escribir no consulta: espera a «Aplicar»', () => {
    const { f, el, emitidos } = montar({})
    f.componentInstance['poner']('cuentaCodigo', ' 1.1.01 ')
    expect(emitidos).toEqual([])
    el.querySelector('form')!.dispatchEvent(new Event('submit'))
    expect(emitidos).toEqual([{ cuentaCodigo: '1.1.01' }])
  })

  it('un día inexistente no es un día', () => {
    expect(['2026-02-28', '2026-02-31', '2026-2-1', 'hoy', ''].map(esDia)).toEqual([true, false, false, false, false])
  })
})
