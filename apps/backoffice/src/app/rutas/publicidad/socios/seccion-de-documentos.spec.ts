import { describe, expect, it, vi } from 'vitest'
import { boton, configurar, esperar, GW, texto } from '../publicidad.apoyo'
import { SeccionDeDocumentos } from './seccion-de-documentos'
import { SOCIO, elegirArchivo, errorApi, montarCon } from './socios.apoyo'

const URL = `${GW}/socios/expedientes/${SOCIO}/documentos`
const pdf = (bytes = 2048) => new File([new Uint8Array(bytes)], 'nit.pdf', { type: 'application/pdf' })
const doc = { documentoId: 'd-1', tipo: 'NIT', tipoContenido: 'application/pdf', tamanoBytes: 2048, huellaSha256: 'a'.repeat(64), estado: 'VIGENTE', creadoEn: '2026-12-01T12:00:00Z', reservado: false }

/** CU-143 · Los documentos: tipo real en la lista, tope de 10 MB antes de subir, multipart con clave fija, error al campo. */
describe('SeccionDeDocumentos · CU-143', () => {
  it('aceptado · lista con el tipo real y estado escrito; vacío orienta', async () => {
    configurar(['PUBLICIDAD_ANUNCIANTES'])
    const f = await montarCon(SeccionDeDocumentos, { socioId: SOCIO, documentos: [doc, { ...doc, documentoId: 'd-0', estado: 'REEMPLAZADO', tipoContenido: 'image/png' }] })
    expect(texto(f)).toContain('PDF · 2 KB')
    expect(texto(f)).toContain('PNG')
    expect(texto(f)).toContain('Reemplazado')
    const vacio = await montarCon(SeccionDeDocumentos, { socioId: SOCIO, documentos: [] })
    expect(texto(vacio)).toContain('Todavía no se subió ningún documento.')
  })

  it('aceptado · quien revisa abre el documento, también de solo lectura; si falla lo dice y deja reintentar', async () => {
    const http = configurar(['DOCUMENTO_IDENTIDAD_VER'])
    const f = await montarCon(SeccionDeDocumentos, { socioId: SOCIO, documentos: [doc], editable: false })
    const url = vi.fn(() => 'blob:x')
    vi.stubGlobal('URL', Object.assign(globalThis.URL, { createObjectURL: url, revokeObjectURL: vi.fn() }))
    boton(f.nativeElement, 'Descargar NIT')!.click()
    boton(f.nativeElement, 'Descargar NIT')!.click()
    http.expectOne(`${URL}/d-1/contenido`).flush(new Blob(), { status: 500, statusText: 'x' })
    await esperar(f)
    expect(texto(f)).toContain('No pudimos descargar ese documento')
    boton(f.nativeElement, 'Descargar NIT')!.click()
    http.expectOne(`${URL}/d-1/contenido`).flush(new Blob(['%PDF']))
    await esperar(f)
    expect(url).toHaveBeenCalledTimes(1)
    expect(texto(f)).not.toContain('No pudimos descargar')
    vi.unstubAllGlobals()
  })

  it('reservado · el operador ve que está presentado y no lo puede bajar; el NIT sí', async () => {
    configurar(['PUBLICIDAD_ANUNCIANTES'])
    const f = await montarCon(SeccionDeDocumentos, { socioId: SOCIO, documentos: [doc, { ...doc, documentoId: 'd-2', tipo: 'PODER_REPRESENTANTE', reservado: true }] })
    expect(texto(f)).toContain('Poder del representante')
    expect(texto(f)).toContain('Lo abre Cumplimiento')
    expect(boton(f.nativeElement, 'Descargar NIT')).toBeTruthy()
    expect(boton(f.nativeElement, 'Poder del representante')).toBeFalsy()
  })

  it('reservado · Cumplimiento lo abre con motivo, una sola vez; sin motivo no sale nada y un fallo lo conserva', async () => {
    const http = configurar(['DOCUMENTO_IDENTIDAD_VER'])
    const f = await montarCon(SeccionDeDocumentos, { socioId: SOCIO, documentos: [{ ...doc, documentoId: 'd-2', tipo: 'PODER_REPRESENTANTE', reservado: true }], editable: false, abreReservados: true })
    vi.stubGlobal('URL', Object.assign(globalThis.URL, { createObjectURL: vi.fn(() => 'blob:x'), revokeObjectURL: vi.fn() }))
    boton(f.nativeElement, 'Abrir Poder del representante')!.click()
    await esperar(f)
    boton(f.nativeElement, 'Abrir documento')!.click()
    await esperar(f)
    http.expectNone(`${URL}/d-2/apertura`)
    expect(texto(f)).toContain('Escribí para qué lo abrís')
    const area = (f.nativeElement as HTMLElement).querySelector('textarea')!
    area.value = ' Comparar la cédula '
    area.dispatchEvent(new Event('input'))
    await esperar(f)
    boton(f.nativeElement, 'Abrir documento')!.click()
    boton(f.nativeElement, 'Abrir documento')!.click()
    const p = http.expectOne(`${URL}/d-2/apertura`)
    expect(p.request.body).toEqual({ motivo: 'Comparar la cédula' })
    p.flush(new Blob(), { status: 503, statusText: 'x' })
    await esperar(f)
    expect(texto(f)).toContain('No pudimos descargar ese documento')
    expect(area.value).toBe(' Comparar la cédula ')
    boton(f.nativeElement, 'Abrir documento')!.click()
    http.expectOne(`${URL}/d-2/apertura`).flush(new Blob(['%PDF']))
    await esperar(f)
    expect((f.nativeElement as HTMLElement).querySelector('dialog[open]')).toBeNull()
    vi.unstubAllGlobals()
  })

  it('inválido · sin archivo o con más de 10 MB no sube y lo dice junto al campo', async () => {
    const http = configurar(['PUBLICIDAD_ANUNCIANTES'])
    const f = await montarCon(SeccionDeDocumentos, { socioId: SOCIO, documentos: [] })
    boton(f.nativeElement, 'Subir documento')!.click()
    await esperar(f)
    expect(texto(f)).toContain('Elegí un archivo')
    await elegirArchivo(f, 'input[type=file]', pdf(10 * 1024 * 1024 + 1))
    boton(f.nativeElement, 'Subir documento')!.click()
    await esperar(f)
    http.expectNone(URL)
    expect(texto(f)).toContain('más de 10 MB')
    expect((f.nativeElement as HTMLElement).querySelector('input[type=file]')!.getAttribute('aria-invalid')).toBe('true')
  })

  it('aceptado · sube multipart con tipo y archivo, con Idempotency-Key, y avisa', async () => {
    const http = configurar(['PUBLICIDAD_ANUNCIANTES'])
    const f = await montarCon(SeccionDeDocumentos, { socioId: SOCIO, documentos: [] })
    const subido = vi.fn()
    f.componentInstance.subido.subscribe(subido)
    await elegirArchivo(f, 'input[type=file]', pdf())
    boton(f.nativeElement, 'Subir documento')!.click()
    boton(f.nativeElement, 'Subir documento')!.click()
    await esperar(f)
    const pedidos = http.match(URL)
    expect(pedidos.length).toBe(1)
    const cuerpo = pedidos[0]!.request.body as FormData
    expect(cuerpo.get('tipo')).toBe('NIT')
    expect((cuerpo.get('archivo') as File).name).toBe('nit.pdf')
    expect(pedidos[0]!.request.headers.get('Idempotency-Key')).toBeTruthy()
    pedidos[0]!.flush(doc)
    await esperar(f)
    expect(subido).toHaveBeenCalledWith(doc)
  })

  it('límite · reintentar el MISMO archivo reusa la clave; 422 AP-CU143-03 va junto al archivo', async () => {
    const http = configurar(['PUBLICIDAD_ANUNCIANTES'])
    const f = await montarCon(SeccionDeDocumentos, { socioId: SOCIO, documentos: [] })
    await elegirArchivo(f, 'input[type=file]', pdf())
    boton(f.nativeElement, 'Subir documento')!.click()
    await esperar(f)
    const primero = http.expectOne(URL)
    const clave = primero.request.headers.get('Idempotency-Key')
    primero.error(new ProgressEvent('error'))
    await esperar(f)
    boton(f.nativeElement, 'Subir documento')!.click()
    await esperar(f)
    const segundo = http.expectOne(URL)
    expect(segundo.request.headers.get('Idempotency-Key')).toBe(clave)
    segundo.flush(errorApi('AP-CU143-03'), { status: 422, statusText: 'x' })
    await esperar(f)
    expect(texto(f)).toContain('no es un PDF, JPG ni PNG de verdad')
    expect((f.nativeElement as HTMLElement).querySelector('[role=alert]')!.id).toContain('-error')
  })
})
