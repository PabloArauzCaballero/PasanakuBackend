import { describe, expect, it } from 'vitest'
import { boton, configurar, esperar, GW, texto } from '../publicidad.apoyo'
import { PantallaDeImportacion } from './pantalla-de-importacion'
import { SOCIO, elegirArchivo, errorApi, importacion, montarCon } from './socios.apoyo'

const URL = `${GW}/socios/${SOCIO}/importaciones`
const csv = () => new File(['titulo,precio\nPan,12.50'], 'catalogo.csv', { type: 'text/csv' })

async function cargada(estado: Parameters<typeof importacion>[0]) {
  const http = configurar(['PUBLICIDAD_ANUNCIANTES'])
  const f = await montarCon(PantallaDeImportacion, { socioId: SOCIO })
  await elegirArchivo(f, '#planilla', csv())
  boton(f.nativeElement, 'Revisar planilla')!.click()
  await esperar(f)
  http.expectOne(URL).flush(importacion(estado))
  await esperar(f)
  return { http, f }
}

/** CU-144 · Importación con vista previa por celda: error con ícono y texto, confirmar solo sin errores, descartar. */
describe('PantallaDeImportacion · CU-144', () => {
  it('aceptado · la celda con error lleva ícono y el texto del error, no solo color; con errores no se ofrece confirmar', async () => {
    const { f } = await cargada({})
    expect(texto(f)).toContain('2 filas: 1 válida y 1 con error.')
    expect(texto(f)).toContain('Fila 2 · Precio:')
    const celda = (f.nativeElement as HTMLElement).querySelector('td.con-error')!
    expect(celda.querySelector('ap-icono')).not.toBeNull()
    expect(celda.textContent).toContain('Error: El precio va con punto y dos decimales')
    expect(texto(f)).toContain('Con error')
    expect(boton(f.nativeElement, 'Confirmar importación')).toBeUndefined()
    expect(texto(f)).toContain('no se puede confirmar con errores')
  })

  it('aceptado · LISTA: confirmar una sola vez aunque se pulse dos, y avisa lo creado', async () => {
    const { http, f } = await cargada({ estado: 'LISTA', filasConError: 0, filasValidas: 2, filas: importacion().filas.slice(0, 1) })
    boton(f.nativeElement, 'Confirmar importación')!.click()
    boton(f.nativeElement, 'Confirmar importación')!.click()
    await esperar(f)
    const pedidos = http.match(`${URL}/i-1/confirmacion`)
    expect(pedidos.length).toBe(1)
    pedidos[0]!.flush(importacion({ estado: 'CONFIRMADA', filasConError: 0 }))
    await esperar(f)
    expect(texto(f)).toContain('Importación confirmada')
  })

  it('límite · «Ver más filas» pide con el cursor y suma; descartar cierra sin crear nada', async () => {
    const { http, f } = await cargada({ proximoCursor: 'c==' })
    boton(f.nativeElement, 'Ver más filas')!.click()
    await esperar(f)
    http.expectOne(`${URL}/i-1?cursor=c==`).flush(importacion({ filas: [{ numeroFila: 3, estado: 'VALIDA', datos: { titulo: 'Galletas' }, errores: [] }], proximoCursor: null }))
    await esperar(f)
    expect(texto(f)).toContain('Galletas')
    expect(texto(f)).toContain('Pan integral')
    boton(f.nativeElement, 'Descartar')!.click()
    await esperar(f)
    http.expectOne(`${URL}/i-1/descarte`).flush(importacion({ estado: 'DESCARTADA' }))
    await esperar(f)
    expect(texto(f)).toContain('no se creó nada')
  })

  it('inválido · 422 AP-CU144-01 va junto a la planilla y lo elegido se conserva para reintentar', async () => {
    const http = configurar(['PUBLICIDAD_ANUNCIANTES'])
    const f = await montarCon(PantallaDeImportacion, { socioId: SOCIO })
    boton(f.nativeElement, 'Revisar planilla')!.click()
    await esperar(f)
    http.expectNone(URL)
    expect(texto(f)).toContain('Elegí un archivo')
    await elegirArchivo(f, '#planilla', csv())
    boton(f.nativeElement, 'Revisar planilla')!.click()
    await esperar(f)
    http.expectOne(URL).flush(errorApi('AP-CU144-01'), { status: 422, statusText: 'x' })
    await esperar(f)
    expect((f.nativeElement as HTMLElement).querySelector('#planilla-error')!.textContent).toContain('La planilla no se pudo leer')
    expect((f.nativeElement as HTMLElement).querySelector('#planilla')!.getAttribute('aria-invalid')).toBe('true')
    boton(f.nativeElement, 'Revisar planilla')!.click()
    await esperar(f)
    expect(http.expectOne(URL).request.body.get('planilla').name).toBe('catalogo.csv')
  })
})
