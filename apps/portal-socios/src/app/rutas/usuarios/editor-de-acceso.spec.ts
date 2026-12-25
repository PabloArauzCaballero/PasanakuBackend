import { TestBed } from '@angular/core/testing'
import { describe, expect, it } from 'vitest'
import { configurar, estabilizar, pedido } from '../../../../pruebas/entorno'
import { conRol } from '../../../../pruebas/doble/publicidad'
import { SOCIO_A } from '../../../../pruebas/doble/comunes'
import { SocioActivo } from '../../nucleo/socio-activo'
import { AREAS, type Acceso } from './dominio/permisos'
import { EditorDeAcceso } from './editor-de-acceso'

/** CU-145 · AP-CU145-16: el dinero es de todo el negocio y no se da a quien trabaja en algunas sucursales. */
describe('EditorDeAcceso · dinero y sucursales', () => {
  it('al limitar a algunas sucursales el dinero se desmarca y no se puede dar; con todas vuelve a ofrecerse', async () => {
    const ctrl = configurar()
    TestBed.inject(SocioActivo)
    await estabilizar()
    pedido(ctrl, 'GET', '/socios/mios').flush(conRol('ATENCION'))
    await estabilizar()
    const f = TestBed.createComponent(EditorDeAcceso)
    f.componentRef.setInput('acceso', { plantilla: 'A_MEDIDA', permisos: new Set(['VENTAS_VER']), todas: true, sucursales: new Set() } satisfies Acceso)
    f.componentRef.setInput('miAlcance', { permisos: new Set(AREAS.flatMap((a) => a.filas.map((x) => x.permiso))), todas: true, sucursales: new Set() })
    await estabilizar()
    const el = f.nativeElement as HTMLElement
    const casilla = (texto: string) => [...el.querySelectorAll('ap-casilla')].find((c) => c.textContent?.includes(texto))!.querySelector('input')!
    const donde = async (texto: string) => {
      ;[...el.querySelectorAll<HTMLInputElement>('input[type=radio]')].find((r) => r.closest('label')?.textContent?.includes(texto))!.click()
      await estabilizar()
    }
    casilla('Retirar dinero').click()
    await estabilizar()
    expect([casilla('Retirar dinero').checked, casilla('Ver la billetera').checked]).toEqual([true, true])
    await donde('Solo en algunas sucursales')
    pedido(ctrl, 'GET', `/socios/${SOCIO_A}/sucursales`).flush({ items: [{ sucursalId: 's-1', nombre: 'Centro', estado: 'ACTIVA' }] })
    await estabilizar()
    for (const t of ['Ver la billetera', 'Retirar dinero', 'Cambiar la cuenta bancaria']) expect([t, casilla(t).checked, casilla(t).disabled]).toEqual([t, false, true])
    expect(casilla('Ver las ventas').checked).toBe(true)
    expect(el.textContent).toContain('La billetera y la cuenta bancaria son de todo el negocio')
    await donde('En todo el negocio')
    expect(casilla('Retirar dinero').disabled).toBe(false)
  })
})
