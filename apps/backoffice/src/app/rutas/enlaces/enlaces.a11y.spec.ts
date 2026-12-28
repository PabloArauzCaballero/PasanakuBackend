import { TestBed } from '@angular/core/testing'
import { axe } from 'vitest-axe'
import { describe, expect, it } from 'vitest'
import { GW, boton, configurar, esperar, montar, pagina } from '../publicidad/publicidad.apoyo'
import { FichaDeEnlace } from './cortos/ficha-de-enlace'
import { PantallaDeEnlaces } from './cortos/pantalla-de-enlaces'
import { aperturas, enlace, pagina186, propuesta, version186 } from './enlaces.apoyo'
import { FichaDePagina } from './paginas/ficha-de-pagina'
import { PantallaDePaginas } from './paginas/pantalla-de-paginas'
import { textosPaginas as p } from './paginas/textos-de-paginas'
import { textosEnlaces as t } from './textos'

describe('Enlaces · accesibilidad (CU-185, CU-186)', () => {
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
    http.expectOne(`${GW}/enlaces/e-1/estadisticas`).flush(aperturas())
    http.expectOne((r) => r.url.endsWith('/historial')).flush({ items: [{ cambioId: 'c', accion: 'CREADO', despues: 'x', hechoPor: 'u', hechoEn: '2026-12-01T12:00:00Z' }] })
    await esperar(f)
    expect(await axe(f.nativeElement)).toHaveNoViolations()
  })

  it('lista de páginas con el alta abierta, sin violaciones', async () => {
    const http = configurar(['ENLACES_GESTIONAR'])
    const f = await montar(PantallaDePaginas)
    http.expectOne((r) => r.url === `${GW}/paginas-de-enlaces`).flush(pagina([]))
    await esperar(f)
    boton(f.nativeElement, p.nueva)!.click()
    await esperar(f)
    expect(await axe(f.nativeElement)).toHaveNoViolations()
  })

  it('ficha de página con editor, aprobación, versiones y aperturas, sin violaciones', async () => {
    const http = configurar(['ENLACES_GESTIONAR', 'ENLACES_APROBAR'])
    const f = TestBed.createComponent(FichaDePagina)
    f.componentRef.setInput('paginaId', 'pg-1')
    f.detectChanges()
    await esperar(f)
    http.expectOne(`${GW}/paginas-de-enlaces/pg-1`).flush(pagina186({ pendiente: version186() }))
    await esperar(f)
    http.expectOne((r) => r.url.endsWith('/versiones')).flush({ items: [version186()] })
    http.expectOne((r) => r.url.endsWith('/estadisticas')).flush(aperturas())
    await esperar(f)
    expect(await axe(f.nativeElement)).toHaveNoViolations()
  })
})
