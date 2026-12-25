import { TestBed } from '@angular/core/testing'
import { axe } from 'vitest-axe'
import { describe, expect, it } from 'vitest'
import { GW, boton, configurar, esperar, montar, pagina } from '../publicidad/publicidad.apoyo'
import { FichaDeEnlace } from './cortos/ficha-de-enlace'
import { PantallaDeEnlaces } from './cortos/pantalla-de-enlaces'
import { enlace, propuesta } from './enlaces.apoyo'
import { textosEnlaces as t } from './textos'

describe('Enlaces · accesibilidad (CU-185)', () => {
  it('lista con datos y formulario abierto, sin violaciones', async () => {
    const http = configurar(['ENLACES_GESTIONAR'])
    const f = await montar(PantallaDeEnlaces)
    http.expectOne((r) => r.url === `${GW}/enlaces`).flush(pagina([enlace(), enlace({ enlaceId: 'e-2', situacion: 'SIN_DESTINO', destinoVigente: null, propuestaPendiente: propuesta() })]))
    await esperar(f)
    boton(f.nativeElement, t.nuevo)!.click()
    await esperar(f)
    expect(await axe(f.nativeElement)).toHaveNoViolations()
  })

  it('ficha con QR, aprobación e historial, sin violaciones', async () => {
    const http = configurar(['ENLACES_GESTIONAR', 'ENLACES_APROBAR'])
    const f = TestBed.createComponent(FichaDeEnlace)
    f.componentRef.setInput('enlaceId', 'e-1')
    f.detectChanges()
    await esperar(f)
    http.expectOne(`${GW}/enlaces/e-1`).flush(enlace({ propuestaPendiente: propuesta() }))
    await esperar(f)
    http.expectOne((r) => r.url.endsWith('/historial')).flush({ items: [{ cambioId: 'c', accion: 'CREADO', despues: 'x', hechoPor: 'u', hechoEn: '2026-12-01T12:00:00Z' }] })
    await esperar(f)
    expect(await axe(f.nativeElement)).toHaveNoViolations()
  })
})
