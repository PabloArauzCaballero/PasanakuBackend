import { RouterTestingHarness } from '@angular/router/testing'
import { axe } from 'vitest-axe'
import { describe, expect, it } from 'vitest'
import { configurar, estabilizar } from '../../../../pruebas/entorno'
import { PantallaDeInvitacion } from './pantalla-de-invitacion'

describe('PantallaDeInvitacion · accesibilidad', () => {
  it('el estado «enlace que no sirve» no tiene violaciones', async () => {
    configurar({ sinSesion: true, rutas: [{ path: 'invitacion', component: PantallaDeInvitacion }] })
    const harness = await RouterTestingHarness.create('/invitacion')
    await estabilizar()
    const el = harness.routeNativeElement as HTMLElement
    expect(el.textContent).toContain('Esta invitación no se puede usar')
    expect(await axe(el)).toHaveNoViolations()
  })
})
