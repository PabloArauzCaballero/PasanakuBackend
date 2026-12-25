import { TestBed } from '@angular/core/testing'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { configurar, estabilizar, fallar, pedido, socioFijo } from '../../../../pruebas/entorno'
import { error, PUB_1, SOCIO_A } from '../../../../pruebas/doble/comunes'
import { fotos, productos } from '../../../../pruebas/doble/publicidad'
import { FotosDeProducto } from './fotos-de-producto'

const RUTA = `/socios/${SOCIO_A}/productos/${PUB_1}/fotos`

async function montar(lista: object = fotos.ok) {
  const ctrl = configurar({ providers: [socioFijo('VENTAS')] })
  const f = TestBed.createComponent(FotosDeProducto)
  f.componentRef.setInput('producto', productos.ok.items[0])
  f.componentRef.setInput('abierto', true)
  await estabilizar()
  pedido(ctrl, 'GET', RUTA).flush(lista)
  await estabilizar()
  return { ctrl, f, el: f.nativeElement as HTMLElement }
}
const boton = (el: Element, texto: string) => [...el.querySelectorAll('button')].find((b) => b.textContent?.replace(/\s+/g, ' ').trim().startsWith(texto))!
const foto = (tipo = 'image/png') => new File([new Uint8Array([1])], 'foto.png', { type: tipo })
async function elegir(el: HTMLElement, archivo: File) {
  const campo = el.querySelector<HTMLInputElement>('input[type=file]')!
  Object.defineProperty(campo, 'files', { value: [archivo], configurable: true })
  campo.dispatchEvent(new Event('change'))
  await estabilizar()
}

describe('Fotos de un producto (CU-147)', () => {
  beforeEach(() => {
    vi.stubGlobal('URL', Object.assign(URL, { createObjectURL: vi.fn(() => 'blob:sintetica'), revokeObjectURL: vi.fn() }))
  })
  afterEach(() => vi.unstubAllGlobals())

  it('muestra cada foto con su estado; los bytes van con la sesión y la URL de objeto se libera', async () => {
    const { ctrl, f, el } = await montar()
    expect([...el.querySelectorAll('ap-chip-estado')].map((c) => c.textContent?.trim())).toEqual(['Aprobado', 'Aprobado', 'En revisión', 'Rechazado'])
    expect(el.textContent).toContain('Motivo: La foto tiene un teléfono.')
    const bytes = pedido(ctrl, 'GET', `${RUTA}/${fotos.ok.items[1]!.fotoId}/contenido`)
    expect(bytes.request.headers.get('Authorization')).toContain('Bearer')
    bytes.flush(new Blob(['x']))
    fallar(pedido(ctrl, 'GET', `${RUTA}/${fotos.ok.items[2]!.fotoId}/contenido`), 404, new Blob(['{}']))
    await estabilizar()
    expect(el.querySelector('img')!.alt).toBe('De costado')
    expect(el.querySelector('[aria-label*="no se pudo cargar"]')).not.toBeNull()
    f.destroy()
    expect(URL.revokeObjectURL).toHaveBeenCalledWith('blob:sintetica')
  })

  it('subir: exige una foto válida, manda el texto y la clave, y aclara que el producto sigue a la venta', async () => {
    const { ctrl, el } = await montar()
    boton(el, 'Subir foto').click()
    await estabilizar()
    expect(el.textContent).toContain('Elegí la foto que querés sumar')
    await elegir(el, foto('application/pdf'))
    boton(el, 'Subir foto').click()
    ctrl.expectNone((r) => r.method === 'POST')
    await elegir(el, foto())
    boton(el, 'Subir foto').click()
    await estabilizar()
    const req = pedido(ctrl, 'POST', RUTA)
    expect(req.request.headers.get('Idempotency-Key')).toBeTruthy()
    expect((req.request.body as FormData).get('archivo')).toBeInstanceOf(File)
    req.flush(fotos.ok, { status: 201, statusText: 'Created' })
    await estabilizar()
    expect(el.textContent).toContain('el producto sigue a la venta')
    pedido(ctrl, 'GET', RUTA).flush(fotos.ok)
  })

  it('ordenar con botones manda la lista completa; si cambió (409) lo dice y recarga', async () => {
    const { ctrl, el } = await montar()
    const [, a, b, c] = fotos.ok.items.map((f) => f.fotoId)
    expect(boton(el, 'Subir Foto 2').disabled).toBe(true)
    expect(boton(el, 'Bajar Foto 4').disabled).toBe(true)
    boton(el, 'Bajar Foto 2').click()
    await estabilizar()
    const req = pedido(ctrl, 'PUT', `${RUTA}/orden`)
    expect(req.request.body).toEqual({ fotos: [b, a, c] })
    fallar(req, 409, error('AP-CU147-07'))
    await estabilizar()
    expect(el.textContent).toContain('Las fotos cambiaron mientras tanto')
    pedido(ctrl, 'GET', RUTA).flush(fotos.ok)
  })

  it('con diez no ofrece subir otra; quitar llama a la foto elegida', async () => {
    const { ctrl, el } = await montar(fotos.llena)
    expect(el.querySelector('input[type=file]')).toBeNull()
    expect(el.textContent).toContain('máximo de 10 fotos')
    boton(el, 'Quitar Foto 3').click()
    await estabilizar()
    pedido(ctrl, 'DELETE', `${RUTA}/${fotos.llena.items[2]!.fotoId}`).flush(null, { status: 204, statusText: 'No Content' })
    await estabilizar()
    expect(el.textContent).toContain('Quitamos la foto.')
    pedido(ctrl, 'GET', RUTA).flush(fotos.ok)
  })
})
