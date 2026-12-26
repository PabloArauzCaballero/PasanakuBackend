import { Router } from '@angular/router'
import { TestBed } from '@angular/core/testing'
import { describe, expect, it, vi } from 'vitest'
import { boton, buscar, campana, configurar, elegir, esperar, GW, montar, pagina, texto } from '../publicidad.apoyo'
import { PantallaDeCampanas } from './pantalla-de-campanas'

/** H1.S3.M3 · CU-111 · `listarCampanas` por lotes; acepta PUBLICIDAD_APROBAR_CAMPANA o PUBLICIDAD_ANUNCIANTES. */
const URL = `${GW}/publicidad/campanas?limite=100&estados=EN_REVISION`
const TODOS = `${GW}/publicidad/campanas?limite=100&estados=BORRADOR,EN_REVISION,ACTIVA,PAUSADA,RECHAZADA,FINALIZADA`

describe('PantallaDeCampanas · CU-111', () => {
  it('aceptado · abre en «En revisión», con presupuesto y consumido como Dinero', async () => {
    const http = configurar(['PUBLICIDAD_ANUNCIANTES', 'PUBLICIDAD_APROBAR_CAMPANA'])
    const f = await montar(PantallaDeCampanas)
    http.expectOne(URL).flush(pagina([campana()]))
    await esperar(f)
    expect(texto(f)).toContain('Lanzamiento')
    expect(f.nativeElement.querySelectorAll('ap-tabla-de-datos ap-monto')).toHaveLength(2)
  })

  it('aceptado · «Todos» pide los seis estados explícitos (sin estados el contrato devuelve solo EN_REVISION)', async () => {
    const http = configurar(['PUBLICIDAD_APROBAR_CAMPANA'])
    const f = await montar(PantallaDeCampanas)
    http.expectOne(URL).flush(pagina([campana()]))
    await esperar(f)
    await elegir(f, 'Estado', '')
    http.expectOne(TODOS).flush(pagina([campana(), campana({ campanaId: 'c-2', nombre: 'Activa de verano', estado: 'ACTIVA' })]))
    await esperar(f)
    expect(texto(f)).toContain('Activa de verano')
    await buscar(f, 'verano')
    expect(texto(f)).toContain('1 de 2 campañas')
  })

  it('aceptado · «Revisar» va a la aprobación con la campaña en el estado de la navegación; solo en revisión', async () => {
    const http = configurar(['PUBLICIDAD_APROBAR_CAMPANA'])
    const f = await montar(PantallaDeCampanas)
    await elegir(f, 'Estado', '')
    http.match(() => true).forEach((r) => r.flush(pagina([campana(), campana({ campanaId: 'c-2', nombre: 'Activa', estado: 'ACTIVA' })])))
    await esperar(f)
    const navegar = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true)
    expect([...f.nativeElement.querySelectorAll('button')].filter((b: Element) => b.textContent?.includes('Revisar'))).toHaveLength(1)
    boton(f.nativeElement, 'Revisar Lanzamiento')!.click()
    expect(navegar).toHaveBeenCalledWith(['/publicidad/campanas', 'c-1', 'aprobacion'], { state: { campana: campana() } })
  })

  it('aceptado · «Crear campaña» lleva al editor en palabras: ya no hay un formulario que pida identificadores', async () => {
    const http = configurar(['PUBLICIDAD_ANUNCIANTES'])
    const f = await montar(PantallaDeCampanas)
    http.expectOne(URL).flush(pagina([]))
    await esperar(f)
    const navegar = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true)
    boton(f.nativeElement, 'Crear campaña')!.click()
    expect(navegar).toHaveBeenCalledWith(['/publicidad/anuncios/nuevo'])
    expect(document.body.textContent).not.toContain('8-4-4-4-12')
  })

  it('límite · quien crea sin poder aprobar ve sus campañas y no ve «Revisar»', async () => {
    const http = configurar(['PUBLICIDAD_ANUNCIANTES'])
    const f = await montar(PantallaDeCampanas)
    http.expectOne(URL).flush(pagina([campana()]))
    await esperar(f)
    expect(texto(f)).toContain('Lanzamiento')
    expect(boton(f.nativeElement, 'Crear campaña')).toBeTruthy()
    expect([...f.nativeElement.querySelectorAll('button')].some((b: Element) => b.textContent?.includes('Revisar'))).toBe(false)
  })

  it('límite · el administrador (PUBLICIDAD_ADMINISTRAR) crea y sigue campañas, sin «Revisar»', async () => {
    const http = configurar(['PUBLICIDAD_ADMINISTRAR'])
    const f = await montar(PantallaDeCampanas)
    http.expectOne(URL).flush(pagina([campana()]))
    await esperar(f)
    expect(boton(f.nativeElement, 'Crear campaña')).toBeTruthy()
    expect([...f.nativeElement.querySelectorAll('button')].some((b: Element) => b.textContent?.includes('Revisar'))).toBe(false)
  })

  it('inválido · sin ninguno de los dos permisos no pide la lista (sería un 403 seguro) y dice por qué', async () => {
    const http = configurar(['PUBLICIDAD_MODERAR'])
    const f = await montar(PantallaDeCampanas)
    expect(http.match(() => true)).toHaveLength(0)
    expect(texto(f)).toContain('No tenés permiso para ver las campañas')
  })

  it('límite · cola en revisión vacía ofrece «Quitar filtros» (→ todos los estados)', async () => {
    const http = configurar(['PUBLICIDAD_ANUNCIANTES', 'PUBLICIDAD_APROBAR_CAMPANA'])
    const f = await montar(PantallaDeCampanas)
    http.expectOne(URL).flush(pagina([]))
    await esperar(f)
    boton(f.nativeElement, 'Quitar filtros')!.click()
    await esperar(f)
    http.expectOne(TODOS).flush(pagina([]))
    await esperar(f)
    expect(texto(f)).toContain('No hay campañas registradas todavía.')
  })

  it('error · 422 AP-CU111-04 con el texto del dominio; 403 traducido', async () => {
    const http = configurar(['PUBLICIDAD_APROBAR_CAMPANA'])
    const f = await montar(PantallaDeCampanas)
    http.expectOne(URL).flush({ codigo: 'AP-CU111-04', mensaje: 'x', trazaId: 'tz' }, { status: 422, statusText: 'x' })
    await esperar(f)
    expect(f.nativeElement.querySelector('[role="alert"]')?.textContent).toContain('El filtro de la lista no es válido')
    boton(f.nativeElement, /Volver a intentar|Reintentar/)!.click()
    await esperar(f)
    http.expectOne(URL).flush({ mensaje: 'interno' }, { status: 403, statusText: 'x' })
    await esperar(f)
    expect(f.nativeElement.querySelector('[role="alert"]')?.textContent).toContain('No tenés acceso a esto.')
  })

  it('aceptado · las que no guardaron autor se piden al servidor, se marcan y se duplican en vez de revisarse', async () => {
    const http = configurar(['PUBLICIDAD_ANUNCIANTES', 'PUBLICIDAD_APROBAR_CAMPANA'])
    const f = await montar(PantallaDeCampanas)
    http.expectOne(URL).flush(pagina([campana()]))
    await esperar(f)
    await elegir(f, 'Autor', 'SIN_AUTOR')
    http.expectOne(`${URL}&sinAutor=true`).flush(pagina([campana({ nombre: 'De antes', sinAutor: true })]))
    await esperar(f)
    expect(f.nativeElement.querySelector('ap-tabla-de-datos')?.textContent).toContain('Sin autor registrado')
    expect(boton(f.nativeElement, 'Revisar De antes')).toBeUndefined()
    const navegar = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true)
    boton(f.nativeElement, 'Duplicar De antes')!.click()
    expect(navegar).toHaveBeenCalledWith(['/publicidad/anuncios/nuevo'], { queryParams: { copiar: 'c-1' } })
  })
})
