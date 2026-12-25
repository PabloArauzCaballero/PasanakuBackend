import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { provideRouter } from '@angular/router'
import { describe, expect, it } from 'vitest'
import { EnlaceAlLibro } from './enlace-al-libro'
import { Sesion } from './sesion'

describe('EnlaceAlLibro', () => {
  it.each([
    [['AUDITORIA_LEER', 'CONTABILIDAD_ERP_COBRAR'], '/contabilidad/operaciones/ENTREGA/e-1'],
    [['CONTABILIDAD', 'CONTABILIDAD_ERP_CERRAR'], '/contabilidad/operaciones/ENTREGA/e-1'],
    [['AUDITORIA_LEER'], undefined],
    [['CONTABILIDAD_ERP_COBRAR'], undefined],
  ])('con %j ⇒ %s', (permisos, destino) => {
    TestBed.configureTestingModule({ providers: [provideZonelessChangeDetection(), provideRouter([])] })
    TestBed.inject(Sesion).abrir('t', permisos, 'r')
    const f = TestBed.createComponent(EnlaceAlLibro)
    f.componentRef.setInput('clase', 'ENTREGA')
    f.componentRef.setInput('operacionId', 'e-1')
    f.detectChanges()
    expect((f.nativeElement as HTMLElement).querySelector('a')?.getAttribute('href')).toBe(destino)
  })
})
