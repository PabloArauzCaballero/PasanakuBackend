import { TestBed } from '@angular/core/testing'
import { describe, expect, it } from 'vitest'
import { configurar, estabilizar, fallar, pedido, socioFijo } from '../../../../pruebas/entorno'
import { error, SOCIO_A } from '../../../../pruebas/doble/comunes'
import { categorias, productos } from '../../../../pruebas/doble/publicidad'
import { VistaDeProductos } from './vista-de-productos'

const RUTA = `/socios/${SOCIO_A}/productos`

async function montar(lista: unknown = productos.ok) {
  const ctrl = configurar({ providers: [socioFijo('VENTAS')] })
  const f = TestBed.createComponent(VistaDeProductos)
  await estabilizar()
  pedido(ctrl, 'GET', '/publicidad/categorias').flush(categorias.ok)
  if (lista) pedido(ctrl, 'GET', RUTA).flush(lista as object)
  await estabilizar()
  return { ctrl, el: f.nativeElement as HTMLElement }
}
const botones = (el: Element, texto: string) => [...el.querySelectorAll('button')].filter((b) => b.textContent?.trim().startsWith(texto))
async function escribir(el: HTMLElement, etiqueta: string, valor: string) {
  const id = [...el.querySelectorAll('label')].find((l) => l.textContent?.trim().startsWith(etiqueta))!.getAttribute('for')!
  const campo = el.querySelector<HTMLInputElement | HTMLSelectElement>(`#${id}`)!
  campo.value = valor
  campo.dispatchEvent(new Event(campo instanceof HTMLSelectElement ? 'change' : 'input'))
  await estabilizar()
}

describe('El tope del paquete al cargar un producto (CU-147 con CU-175)', () => {
  it('sin lugar en el paquete: dice qué hacer, el foco va al aviso y lo escrito se conserva', async () => {
    const { ctrl, el } = await montar()
    document.body.append(el)
    botones(el, 'Nuevo producto')[0]!.click()
    await estabilizar()
    botones(el, 'Crear producto')[0]!.click()
    await estabilizar()
    expect(document.activeElement?.getAttribute('aria-invalid')).toBe('true')
    await escribir(el, 'Título', 'Sartén')
    await escribir(el, 'Precio', '10,00')
    await escribir(el, 'Categoría', 'HOGAR')
    await escribir(el, 'Entrega en días', '1')
    botones(el, 'Crear producto')[0]!.click()
    await estabilizar()
    fallar(pedido(ctrl, 'POST', RUTA), 409, { ...error('AP-CU175-05'), detalle: { tope: 'PRODUCTOS', maximo: 5, usados: 5 } })
    await estabilizar()
    expect(document.activeElement?.textContent).toContain('Tu paquete admite hasta 5 productos y ya tenés 5. Retirá uno')
    expect(botones(el, 'Crear producto')[0]!.disabled).toBe(false)
    el.remove()
  })
})
