import { TestBed } from '@angular/core/testing'
import { describe, expect, it } from 'vitest'
import { configurar, estabilizar, fallar, pedido, socioFijo } from '../../../../pruebas/entorno'
import { error, NO_IMPLEMENTADO, SOCIO_A } from '../../../../pruebas/doble/comunes'
import { importacion, importacionConfirmada } from '../../../../pruebas/doble/publicidad'
import { VistaDeImportacion } from './vista-de-importacion'

const RUTA = `/socios/${SOCIO_A}/importaciones`
const csv = (nombre = 'productos.csv', bytes = 64) => new File(['x'.repeat(bytes)], nombre, { type: 'text/csv' })

async function montar() {
  const ctrl = configurar({ providers: [socioFijo('VENTAS')] })
  const f = TestBed.createComponent(VistaDeImportacion)
  await estabilizar()
  return { ctrl, el: f.nativeElement as HTMLElement }
}
const boton = (el: HTMLElement, texto: string) => [...el.querySelectorAll('button')].find((b) => b.textContent?.trim().startsWith(texto))
async function elegir(el: HTMLElement, etiqueta: string, archivo: File) {
  const id = [...el.querySelectorAll('label')].find((l) => l.textContent?.trim().startsWith(etiqueta))!.getAttribute('for')!
  const input = el.querySelector<HTMLInputElement>(`#${id}`)!
  Object.defineProperty(input, 'files', { value: [archivo], configurable: true })
  input.dispatchEvent(new Event('change'))
  await estabilizar()
}
async function cargar(el: HTMLElement, ctrl: ReturnType<typeof configurar>, respuesta: object) {
  await elegir(el, 'Planilla de productos', csv())
  boton(el, 'Validar planilla')!.click()
  await estabilizar()
  const req = pedido(ctrl, 'POST', RUTA)
  req.flush(respuesta)
  await estabilizar()
  return req
}

describe('Importar catálogo (CU-144)', () => {
  it('paso 1 orienta: qué columnas lleva la planilla y sin planilla no se envía nada (error en su campo)', async () => {
    const { ctrl, el } = await montar()
    expect(el.textContent).toContain('Qué columnas lleva la planilla')
    boton(el, 'Validar planilla')!.click()
    await estabilizar()
    ctrl.expectNone((r) => r.method === 'POST')
    const campo = el.querySelector('ap-campo-de-archivo')!
    expect(campo.textContent).toContain('Elegí la planilla con tus productos.')
    expect(campo.querySelector('input')!.getAttribute('aria-invalid')).toBe('true')
  })

  it('una planilla que no es CSV ni XLSX se rechaza en el cliente', async () => {
    const { ctrl, el } = await montar()
    await elegir(el, 'Planilla de productos', new File(['x'], 'productos.pdf'))
    boton(el, 'Validar planilla')!.click()
    await estabilizar()
    expect(el.textContent).toContain('La planilla tiene que ser CSV o XLSX.')
    ctrl.expectNone((r) => r.method === 'POST')
  })

  it('carga multipart con Idempotency-Key, bloquea el botón al enviar y muestra cada celda con error explicada (sin el texto del servidor)', async () => {
    const { ctrl, el } = await montar()
    await elegir(el, 'Planilla de productos', csv())
    boton(el, 'Validar planilla')!.click()
    await estabilizar()
    const req = pedido(ctrl, 'POST', RUTA)
    expect(req.request.body instanceof FormData && (req.request.body as FormData).get('planilla')).toBeTruthy()
    expect(req.request.headers.get('Idempotency-Key')).toBeTruthy()
    expect(boton(el, 'Validando la planilla')!.disabled).toBe(true)
    req.flush(importacion.conErrores)
    await estabilizar()
    expect(el.textContent).toContain('Hay 1 fila con errores')
    expect(el.textContent).toContain('Escribilo con dos decimales, como 120.50.')
    expect(el.textContent).toContain('1 error')
    expect(boton(el.querySelector<HTMLElement>('.acciones')!, 'Crear')).toBeUndefined()
  })

  it('el interruptor deja ver solo las filas con errores', async () => {
    const { ctrl, el } = await montar()
    await cargar(el, ctrl, importacion.conErrores)
    expect(el.textContent).toContain('Taza de cerámica')
    el.querySelector<HTMLElement>('ap-interruptor button, ap-interruptor input')!.click()
    await estabilizar()
    expect(el.querySelector('ap-tabla-de-datos')!.textContent).not.toContain('Taza de cerámica')
    expect(el.textContent).toContain('Plato hondo')
  })

  it('LISTA → confirmar pide confirmación, envía una sola vez y termina en «creados como borradores»', async () => {
    const { ctrl, el } = await montar()
    await cargar(el, ctrl, importacion.lista)
    boton(el, 'Crear 2 productos')!.click()
    await estabilizar()
    ctrl.expectNone((r) => r.url.endsWith('/confirmacion'))
    const enDialogo = [...el.querySelectorAll('ap-dialogo-de-confirmacion button')].find((b) => b.textContent?.includes('Crear 2 productos')) as HTMLButtonElement
    enDialogo.click()
    await estabilizar()
    const req = pedido(ctrl, 'POST', `${RUTA}/${importacion.lista.importacionId}/confirmacion`)
    expect(req.request.headers.get('Idempotency-Key')).toBeTruthy()
    enDialogo.click()
    await estabilizar()
    ctrl.expectNone((r) => r.url.endsWith('/confirmacion') && r !== req.request)
    req.flush(importacionConfirmada)
    await estabilizar()
    expect(el.textContent).toContain('2 productos creados como borradores')
    expect(el.querySelector('a[href="/productos"]')).not.toBeNull()
  })

  it('descartar vuelve al paso 1 diciendo que no se creó nada', async () => {
    const { ctrl, el } = await montar()
    await cargar(el, ctrl, importacion.conErrores)
    boton(el, 'Descartar y cargar otra')!.click()
    await estabilizar()
    pedido(ctrl, 'POST', `${RUTA}/${importacion.conErrores.importacionId}/descarte`).flush({ ...importacion.conErrores, estado: 'DESCARTADA' })
    await estabilizar()
    expect(el.textContent).toContain('No se creó ningún producto')
    expect(boton(el, 'Validar planilla')).toBeDefined()
  })

  it('AP-CU144-01 vuelve al campo de la planilla; un 501 se explica como «todavía no disponible»', async () => {
    const { ctrl, el } = await montar()
    await elegir(el, 'Planilla de productos', csv())
    boton(el, 'Validar planilla')!.click()
    await estabilizar()
    fallar(pedido(ctrl, 'POST', RUTA), 422, error('AP-CU144-01'))
    await estabilizar()
    expect(el.querySelector('ap-campo-de-archivo')!.textContent).toContain('No pudimos leer la planilla')
    boton(el, 'Validar planilla')!.click()
    await estabilizar()
    fallar(pedido(ctrl, 'POST', RUTA), 501, NO_IMPLEMENTADO)
    await estabilizar()
    expect(el.textContent).toContain('todavía no está disponible')
    expect(el.textContent).not.toContain('texto del servidor')
  })
})
