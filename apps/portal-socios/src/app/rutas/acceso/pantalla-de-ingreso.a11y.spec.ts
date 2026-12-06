import { TestBed } from '@angular/core/testing'
import { axe } from 'vitest-axe'
import { describe, expect, it } from 'vitest'
import { configurar, estabilizar } from '../../../../pruebas/entorno'
import { PantallaDeIngreso } from './pantalla-de-ingreso'

describe('PantallaDeIngreso · accesibilidad', () => {
  it('sin violaciones y con cada campo etiquetado', async () => {
    configurar({ sinSesion: true })
    const f = TestBed.createComponent(PantallaDeIngreso)
    await estabilizar()
    const el = f.nativeElement as HTMLElement
    expect(await axe(el)).toHaveNoViolations()
    const sinEtiqueta = [...el.querySelectorAll('input')].filter((i) => !i.labels?.length && !i.getAttribute('aria-label'))
    expect(sinEtiqueta).toHaveLength(0)
  })

  it('con el error de campo visible sigue sin violaciones y el error queda vinculado al campo', async () => {
    configurar({ sinSesion: true })
    const f = TestBed.createComponent(PantallaDeIngreso)
    await estabilizar()
    const el = f.nativeElement as HTMLElement
    el.querySelector('form')!.dispatchEvent(new Event('submit', { cancelable: true }))
    await estabilizar()
    const correo = el.querySelector('input[type="email"]')!
    expect(correo.getAttribute('aria-invalid')).toBe('true')
    const ids = (correo.getAttribute('aria-describedby') ?? '').split(' ').filter(Boolean)
    expect(ids.some((id) => el.querySelector(`#${id}`)?.textContent?.includes('Escribí el correo'))).toBe(true)
    expect(await axe(el)).toHaveNoViolations()
  })
})
