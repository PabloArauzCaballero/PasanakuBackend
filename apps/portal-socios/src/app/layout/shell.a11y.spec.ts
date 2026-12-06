import { TestBed } from '@angular/core/testing'
import { axe } from 'vitest-axe'
import { describe, expect, it } from 'vitest'
import { configurar, estabilizar, pedido } from '../../../pruebas/entorno'
import { billetera } from '../../../pruebas/doble/nucleo'
import { misSocios } from '../../../pruebas/doble/publicidad'
import { SOCIO_A } from '../../../pruebas/doble/comunes'
import { Shell } from './shell'

describe('Shell del portal · accesibilidad', () => {
  it('con el negocio cargado: sin violaciones, menú con nombre accesible y un solo main', async () => {
    const ctrl = configurar()
    const f = TestBed.createComponent(Shell)
    await estabilizar()
    pedido(ctrl, 'GET', '/socios/mios').flush(misSocios.uno)
    await estabilizar()
    pedido(ctrl, 'GET', `/billeteras-de-socio/${SOCIO_A}`).flush(billetera.ok)
    await estabilizar()
    const el = f.nativeElement as HTMLElement
    expect(await axe(el)).toHaveNoViolations()
    expect(el.querySelectorAll('main')).toHaveLength(1)
    const menu = el.querySelector('ap-menu-lateral')
    expect(menu?.getAttribute('role')).toBe('navigation')
    expect(menu?.getAttribute('aria-label')).toBe('Secciones del portal')
  })
})
