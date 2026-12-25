import { TestBed } from '@angular/core/testing'
import { describe, expect, it } from 'vitest'
import { configurar, estabilizar, fallar, pedido, socioFijo } from '../../../../pruebas/entorno'
import { CURSOR_2, paginado, verMas } from '../../../../pruebas/cursor'
import { error, NO_IMPLEMENTADO, PUB_1, PUB_2, SOCIO_A } from '../../../../pruebas/doble/comunes'
import { categorias, productoCreado, productos } from '../../../../pruebas/doble/publicidad'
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
const fila = (el: HTMLElement, titulo: string) => [...el.querySelectorAll('tr')].find((t) => t.textContent?.includes(titulo))!
async function escribir(el: HTMLElement, etiqueta: string, valor: string) {
  const id = [...el.querySelectorAll('label')].find((l) => l.textContent?.trim().startsWith(etiqueta))!.getAttribute('for')!
  const campo = el.querySelector<HTMLInputElement | HTMLSelectElement>(`#${id}`)!
  campo.value = valor
  campo.dispatchEvent(new Event(campo instanceof HTMLSelectElement ? 'change' : 'input'))
  await estabilizar()
}

describe('Productos (CU-147)', () => {
  it('quien solo los mira no recibe crear, editar ni publicar', async () => {
    const ctrl = configurar({ providers: [socioFijo('ATENCION', true, { permisos: ['PRODUCTOS_VER'] })] })
    const el = TestBed.createComponent(VistaDeProductos).nativeElement as HTMLElement
    await estabilizar()
    pedido(ctrl, 'GET', '/publicidad/categorias').flush(categorias.ok)
    pedido(ctrl, 'GET', RUTA).flush(productos.ok)
    await estabilizar()
    expect(el.textContent).toContain('Licuadora de 600 W')
    for (const texto of ['Nuevo producto', 'Editar', 'Fotos', 'Publicar', 'Pausar']) expect(botones(el, texto)).toHaveLength(0)
  })

  it('cargando → esqueleto', async () => {
    const { el } = await montar(null)
    expect(el.querySelector('ap-esqueleto')).not.toBeNull()
  })

  it('datos: estado y moderación con texto (no solo color), precio con el componente de dinero y motivo de rechazo', async () => {
    const { el } = await montar()
    expect(fila(el, 'Juego de ollas').textContent).toContain('Publicado')
    expect(fila(el, 'Juego de ollas').querySelector('ap-monto')).not.toBeNull()
    expect(fila(el, 'Set de cuchillos').textContent).toContain('Rechazado')
    expect(fila(el, 'Set de cuchillos').textContent).toContain('La foto no muestra el producto.')
    expect(fila(el, 'Juego de ollas').textContent).toContain('Hogar')
  })

  it('las acciones salen del estado: PUBLICADA pausa, PAUSADA reanuda, y Publicar se bloquea con su motivo si moderación no aprobó', async () => {
    const { ctrl, el } = await montar({ items: [productos.ok.items[0], { ...productoCreado }, productos.ok.items[2]], proximoCursor: null })
    expect(botones(fila(el, 'Juego de ollas'), 'Pausar')).toHaveLength(1)
    expect(botones(fila(el, 'Set de cuchillos'), 'Reanudar')).toHaveLength(1)
    const publicar = botones(fila(el, 'Licuadora'), 'Publicar')[0]!
    expect(publicar.disabled).toBe(true)
    expect(fila(el, 'Licuadora').textContent).toContain('Moderación todavía lo está revisando.')
    publicar.click()
    await estabilizar()
    ctrl.expectNone((r) => r.method === 'POST')
  })

  it('publicar manda la acción con Idempotency-Key y bloquea todas las acciones mientras viaja (sin doble envío)', async () => {
    const { ctrl, el } = await montar()
    botones(fila(el, 'Licuadora'), 'Publicar')[0]!.click()
    await estabilizar()
    const req = pedido(ctrl, 'POST', `${RUTA}/${PUB_2}/estado`)
    expect(req.request.body).toEqual({ accion: 'PUBLICAR' })
    expect(req.request.headers.get('Idempotency-Key')).toBeTruthy()
    expect(botones(fila(el, 'Juego de ollas'), 'Pausar')[0]!.disabled).toBe(true)
    botones(fila(el, 'Licuadora'), 'Publicar')[0]!.click()
    await estabilizar()
    ctrl.expectNone((r) => r.method === 'POST' && r !== req.request)
    req.flush({ ...productos.ok.items[1], estado: 'PUBLICADA' })
    await estabilizar()
    expect(el.textContent).toContain('ya está a la venta')
    pedido(ctrl, 'GET', RUTA).flush(productos.ok)
  })

  it('retirar pide confirmación antes de enviar; un 409 explica que cambió y recarga la lista', async () => {
    const { ctrl, el } = await montar()
    botones(fila(el, 'Juego de ollas'), 'Retirar')[0]!.click()
    await estabilizar()
    ctrl.expectNone((r) => r.method === 'POST')
    expect(el.textContent).toContain('no se puede volver a publicar')
    botones(el, 'Retirar producto')[0]!.click()
    await estabilizar()
    const req = pedido(ctrl, 'POST', `${RUTA}/${PUB_1}/estado`)
    expect(req.request.body).toEqual({ accion: 'RETIRAR' })
    fallar(req, 409, error('AP-CU147-01'))
    await estabilizar()
    expect(el.textContent).toContain('El producto cambió de estado mientras tanto')
    expect(el.textContent).not.toContain('texto del servidor')
    pedido(ctrl, 'GET', RUTA).flush(productos.ok)
  })

  it('vacío orienta con la acción de crear; error 501 → «todavía no disponible»', async () => {
    const { el } = await montar(productos.vacio)
    expect(el.textContent).toContain('Todavía no cargaste productos')
    expect(botones(el, 'Crear tu primer producto')).toHaveLength(1)
    const otro = await (async () => {
      TestBed.resetTestingModule()
      const ctrl = configurar({ providers: [socioFijo('ADMIN')] })
      const f = TestBed.createComponent(VistaDeProductos)
      await estabilizar()
      fallar(pedido(ctrl, 'GET', RUTA), 501, NO_IMPLEMENTADO)
      await estabilizar()
      return f.nativeElement as HTMLElement
    })()
    expect(otro.textContent).toContain('todavía no está disponible')
  })

  it('alta: faltas en su campo sin llamar al servidor; luego POST con precio como cadena decimal', async () => {
    const { ctrl, el } = await montar()
    botones(el, 'Nuevo producto')[0]!.click()
    await estabilizar()
    botones(el, 'Crear producto')[0]!.click()
    await estabilizar()
    ctrl.expectNone((r) => r.method === 'POST')
    expect(el.textContent).toContain('Escribí un título de al menos 3 letras')
    expect(el.textContent).toContain('Elegí la categoría')
    await escribir(el, 'Título', 'Licuadora de 600 W')
    await escribir(el, 'Precio', '389,90')
    await escribir(el, 'Categoría', 'HOGAR')
    botones(el, 'Crear producto')[0]!.click()
    await estabilizar()
    const req = pedido(ctrl, 'POST', RUTA)
    expect(req.request.body).toEqual({ titulo: 'Licuadora de 600 W', texto: null, precio: '389.90', stock: null, entregaEstimadaDias: 3, categoria: 'HOGAR' })
    expect(typeof req.request.body.precio).toBe('string')
    expect(botones(el, 'Guardando')[0]!.disabled).toBe(true)
    req.flush(productoCreado)
    await estabilizar()
    expect(el.textContent).toContain('Creamos «Licuadora de 600 W». Moderación lo revisa')
    pedido(ctrl, 'GET', RUTA).flush(productos.ok)
  })

  it('AP-CU147-03 vuelve al campo Categoría y lo escrito se conserva', async () => {
    const { ctrl, el } = await montar()
    botones(fila(el, 'Juego de ollas'), 'Editar')[0]!.click()
    await estabilizar()
    await escribir(el, 'Título', 'Juego de ollas premium')
    botones(el, 'Guardar cambios')[0]!.click()
    await estabilizar()
    const req = pedido(ctrl, 'PATCH', `${RUTA}/${PUB_1}`)
    expect(req.request.body).toEqual({ titulo: 'Juego de ollas premium' })
    fallar(req, 422, error('AP-CU147-03'))
    await estabilizar()
    const categoria = [...el.querySelectorAll('ap-lista-de-opciones')].find((c) => c.textContent?.includes('Categoría'))!
    expect(categoria.textContent).toContain('Esa categoría no existe o no está activa')
    const id = [...el.querySelectorAll('label')].find((l) => l.textContent?.trim().startsWith('Título'))!.getAttribute('for')!
    expect(el.querySelector<HTMLInputElement>(`#${id}`)!.value).toBe('Juego de ollas premium')
  })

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

  it('un 400 del esquema (AP-VAL, sin detalle.campo) en el alta vuelve al único campo fuera del contrato: entrega 31 días', async () => {
    const { ctrl, el } = await montar()
    botones(el, 'Nuevo producto')[0]!.click()
    await estabilizar()
    await escribir(el, 'Título', 'Licuadora de 600 W')
    await escribir(el, 'Precio', '389,90')
    await escribir(el, 'Categoría', 'HOGAR')
    await escribir(el, 'Entrega en días', '31')
    botones(el, 'Crear producto')[0]!.click()
    await estabilizar()
    const req = pedido(ctrl, 'POST', RUTA)
    expect(req.request.body.entregaEstimadaDias).toBe(31)
    fallar(req, 400, error('AP-VAL-01'))
    await estabilizar()
    const id = [...el.querySelectorAll('label')].find((l) => l.textContent?.trim().startsWith('Entrega en días'))!.getAttribute('for')!
    const entrega = el.querySelector<HTMLInputElement>(`#${id}`)!
    expect(entrega.getAttribute('aria-invalid')).toBe('true')
    expect(entrega.value).toBe('31')
    ctrl.expectNone((r) => r.method === 'POST')
  })

  it('con cursor (R0-637 H2): el producto 51 se alcanza con «Ver más productos»', async () => {
    const p = paginado(productos.ok, 'publicacionId', 'e0e00000-0000-4000-8000-000000000051')
    const { ctrl, el } = await montar(p.primera)
    verMas(el, 'Ver más productos')!.click()
    await estabilizar()
    const req = pedido(ctrl, 'GET', RUTA)
    expect(req.request.urlWithParams).toContain(`cursor=${CURSOR_2}`)
    req.flush(p.segunda)
    await estabilizar()
    expect(el.querySelectorAll('tbody tr')).toHaveLength(4)
  })
})
