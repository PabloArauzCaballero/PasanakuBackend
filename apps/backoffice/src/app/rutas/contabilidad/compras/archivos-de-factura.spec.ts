import { TestBed } from '@angular/core/testing'
import { axe } from 'vitest-axe'
import { afterEach, describe, expect, it, vi } from 'vitest'
import type { FacturaDeProveedor } from '../dominio/cu103-facturas'
import { motivoParaNoSubir, nombreDeDescarga, tamano, TOPE_DE_ARCHIVO, type ArchivoDeFactura } from '../dominio/cu212-archivos'
import { configurarListado, esperar, GW, textoDe } from '../listado/listado.apoyo'
import { ArchivosDeFactura } from './archivos-de-factura'

/** CU-212 · los archivos de una factura, contra `HttpTestingController` (doble declarado, regla 65). */
const URL_ = `${GW}/erp/facturas-de-proveedor/f-1/archivos`
const CONTABILIDAD = 'CONTABILIDAD_ERP_CUENTAS_POR_PAGAR'
const archivo = (n: number): ArchivoDeFactura => ({ archivoId: `a-${n}`, tipoContenido: 'application/pdf', tamanoBytes: 3_565_158, subidoEn: '2026-12-20T14:00:00Z' })
const boton = (texto: string) => Array.from(document.querySelectorAll('button')).find((b) => b.textContent?.trim() === texto) as HTMLButtonElement | undefined
const papel = (bytes: number, nombre = 'factura.pdf') => {
  const f = new File(['%PDF'], nombre, { type: 'application/pdf' })
  Object.defineProperty(f, 'size', { value: bytes })
  return f
}

async function abrir(permiso: string, items: ArchivoDeFactura[], extra: Partial<FacturaDeProveedor> = {}) {
  const http = configurarListado([permiso])
  const f = TestBed.createComponent(ArchivosDeFactura)
  f.componentRef.setInput('factura', { facturaProveedorId: 'f-1', numeroFactura: 'F-0001', estado: 'APROBADA', ...extra })
  document.body.append(f.nativeElement)
  f.detectChanges()
  http.expectOne(URL_).flush({ items })
  await esperar(f)
  const elegir = async (a: File) => {
    const campo = document.querySelector('input[type=file]') as HTMLInputElement
    Object.defineProperty(campo, 'files', { value: [a], configurable: true })
    campo.dispatchEvent(new Event('change'))
    await esperar(f)
  }
  return { http, f, elegir }
}

afterEach(() => {
  vi.restoreAllMocks()
  vi.unstubAllGlobals()
})

describe('cu212 · dominio', () => {
  it('límite · ocho megas entra, un byte más no, y vacío tampoco', () => {
    expect(motivoParaNoSubir(papel(TOPE_DE_ARCHIVO))).toBeNull()
    expect(motivoParaNoSubir(papel(TOPE_DE_ARCHIVO + 1))).toContain('8 MB')
    expect(motivoParaNoSubir(papel(0))).toContain('vacío')
    expect(motivoParaNoSubir(null)).toContain('Elegí')
  })
  it('el nombre de la descarga sale de la factura, sin barras', () => {
    expect(nombreDeDescarga('A/12 B', 2, archivo(1))).toBe('factura-A-12-B-2.pdf')
    expect(tamano(archivo(1).tamanoBytes)).toBe('3,4 MB')
    expect(tamano(10)).toBe('1 KB')
  })
})

describe('ArchivosDeFactura', () => {
  it('aceptado · sube con su clave; si falla conserva lo elegido y reintenta con la misma', async () => {
    const { http, f, elegir } = await abrir(CONTABILIDAD, [])
    expect(textoDe(f)).toContain('Todavía no tiene archivos')
    expect(textoDe(f)).toContain('no se cambia ni se borra')
    boton('Subir el archivo')!.click()
    await esperar(f)
    expect(textoDe(f)).toContain('Elegí el archivo de la factura')
    await elegir(papel(1200))
    boton('Subir el archivo')!.click()
    const primero = http.expectOne((r) => r.method === 'POST' && r.url === URL_)
    expect((primero.request.body as FormData).get('archivo')).toBeInstanceOf(File)
    primero.flush({ codigo: 'AP-CU212-05', mensaje: 'interno', trazaId: 't' }, { status: 503, statusText: 'x' })
    await esperar(f)
    expect(textoDe(f)).toContain('no contesta')
    expect(textoDe(f)).toContain('factura.pdf')
    boton('Subir el archivo')!.click()
    const segundo = http.expectOne((r) => r.method === 'POST' && r.url === URL_)
    expect(segundo.request.headers.get('Idempotency-Key')).toBe(primero.request.headers.get('Idempotency-Key'))
    segundo.flush({ items: [archivo(1)] }, { status: 201, statusText: 'x' })
    await esperar(f)
    http.expectOne(URL_).flush({ items: [archivo(1)] })
    await esperar(f)
    expect(textoDe(f)).toContain('El archivo quedó guardado')
    expect(textoDe(f)).toContain('PDF · 3,4 MB')
    expect(await axe(f.nativeElement)).toHaveNoViolations()
  })

  it('límite · el que pesa de más no se manda, y con cinco no se ofrece subir', async () => {
    const { http, f, elegir } = await abrir(CONTABILIDAD, [archivo(1)])
    await elegir(papel(TOPE_DE_ARCHIVO + 1))
    expect(textoDe(f)).toContain('Pesa más de 8 MB')
    boton('Subir el archivo')!.click()
    http.expectNone((r) => r.method === 'POST')
    TestBed.resetTestingModule()
    const lleno = await abrir(CONTABILIDAD, [1, 2, 3, 4, 5].map(archivo))
    expect(textoDe(lleno.f)).toContain('es el máximo')
    expect(document.querySelector('input[type=file]')).toBeNull()
  })

  it('Tesorería descarga y no sube; una anulada no recibe más', async () => {
    let nombre = ''
    vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(function (this: HTMLAnchorElement) { nombre = this.download })
    vi.stubGlobal('URL', Object.assign(URL, { createObjectURL: () => 'blob:x', revokeObjectURL: () => undefined }))
    const { http, f } = await abrir('CONTABILIDAD_ERP_PAGAR', [archivo(1)])
    expect(boton('Subir el archivo')).toBeUndefined()
    boton('Descargar el archivo 1')!.click()
    http.expectOne(`${URL_}/a-1`).flush(new Blob(['%PDF']))
    await esperar(f)
    expect(nombre).toBe('factura-F-0001-1.pdf')
    expect(textoDe(f)).toContain('Archivo descargado')
    TestBed.resetTestingModule()
    const anulada = await abrir(CONTABILIDAD, [archivo(1)], { estado: 'ANULADA' })
    expect(textoDe(anulada.f)).toContain('no recibe archivos nuevos')
    expect(document.querySelector('input[type=file]')).toBeNull()
  })
})
