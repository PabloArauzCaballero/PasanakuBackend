import { describe, expect, it, vi } from 'vitest'
import { boton, configurar, esperar, GW, texto } from '../publicidad.apoyo'
import { DocumentosParaCumplimiento } from './documentos-para-cumplimiento'
import { SOCIO, montarCon } from './socios.apoyo'

const URL = `${GW}/socios/expedientes/${SOCIO}/documentos`
const doc = { documentoId: 'd-1', tipo: 'NIT', tipoContenido: 'application/pdf', tamanoBytes: 2048, huellaSha256: 'a'.repeat(64), estado: 'VIGENTE', creadoEn: '2026-12-01T12:00:00Z', reservado: false }

/** CU-143 · Cumplimiento abre los documentos del alta, siempre con motivo. */
describe('Documentos del alta para Cumplimiento', () => {
  it('reservado · Cumplimiento lo abre con motivo, una sola vez; sin motivo no sale nada y un fallo lo conserva', async () => {
    const http = configurar(['DOCUMENTO_IDENTIDAD_VER'])
    const f = await montarCon(DocumentosParaCumplimiento, { socioId: SOCIO, documentos: [{ ...doc, documentoId: 'd-2', tipo: 'PODER_REPRESENTANTE', reservado: true }] })
    vi.stubGlobal('URL', Object.assign(globalThis.URL, { createObjectURL: vi.fn(() => 'blob:x'), revokeObjectURL: vi.fn() }))
    boton(f.nativeElement, 'Abrir Poder del representante')!.click()
    await esperar(f)
    boton(f.nativeElement, 'Abrir documento')!.click()
    await esperar(f)
    http.expectNone(`${URL}/d-2/apertura`)
    expect(texto(f)).toContain('Escribí para qué lo abrís')
    const area = (f.nativeElement as HTMLElement).querySelector('textarea')!
    for (const vacio of ['            ', '.          .', 'a b c d e f g h i']) {
      area.value = vacio
      area.dispatchEvent(new Event('input'))
      await esperar(f)
      boton(f.nativeElement, 'Abrir documento')!.click()
      http.expectNone(`${URL}/d-2/apertura`)
    }
    area.value = ' Comparar la cédula '
    area.dispatchEvent(new Event('input'))
    await esperar(f)
    boton(f.nativeElement, 'Abrir documento')!.click()
    boton(f.nativeElement, 'Abrir documento')!.click()
    const p = http.expectOne(`${URL}/d-2/apertura`)
    expect(p.request.body).toEqual({ motivo: 'Comparar la cédula' })
    p.flush(new Blob(), { status: 503, statusText: 'x' })
    await esperar(f)
    expect(texto(f)).toContain('No pudimos descargar Poder del representante. Probá de nuevo.')
    expect(area.value).toBe(' Comparar la cédula ')
    boton(f.nativeElement, 'Abrir documento')!.click()
    http.expectOne(`${URL}/d-2/apertura`).flush(new Blob(['%PDF']))
    await esperar(f)
    expect((f.nativeElement as HTMLElement).querySelector('dialog[open]')).toBeNull()
    vi.unstubAllGlobals()
  })

  it('límite · dos del mismo tipo se distinguen por cuándo se subieron, y el diálogo no llama reservado al NIT', async () => {
    configurar(['DOCUMENTO_IDENTIDAD_VER'])
    const otro = { ...doc, tipo: 'OTRO', reservado: true }
    const f = await montarCon(DocumentosParaCumplimiento, { socioId: SOCIO, documentos: [doc, { ...otro, documentoId: 'd-3' }, { ...otro, documentoId: 'd-4', creadoEn: '2026-12-02T12:00:00Z' }] })
    const nombres = [...(f.nativeElement as HTMLElement).querySelectorAll('.lista button')].map((b) => b.textContent?.trim())
    expect(new Set(nombres).size).toBe(3)
    expect(nombres.join()).toContain('del 1 dic 2026')
    expect(nombres).toContain('Abrir NIT')
    boton(f.nativeElement, 'Abrir NIT')!.click()
    await esperar(f)
    const dialogo = (f.nativeElement as HTMLElement).querySelector('dialog')!
    expect(dialogo.textContent).toContain('Abrir un documento')
    expect(dialogo.textContent).not.toMatch(/reservado|cédula de una persona/)
  })
})
