import type { HttpTestingController } from '@angular/common/http/testing'
import { describe, expect, it } from 'vitest'
import { abrir, boton, id, LECTOR } from '../listado/libro.apoyo'
import { reembolso, reverso } from './devoluciones.apoyo'

const YO = id(700)
const PIDE = [...LECTOR, 'REVERSO_SOLICITAR']
const MOTIVO = 'Lo pedí sobre la operación equivocada.'
const RUTA_DE_RECHAZO = `http://gw/api/v1/billetera/reversos/${id(1)}/rechazo`
const lista = (http: HttpTestingController) => http.expectOne((r) => r.url === 'http://gw/api/v1/billetera/reversos')

async function montar(items: unknown[], permisos = PIDE) {
  const p = await abrir('/contabilidad/devoluciones', permisos, YO)
  lista(p.http).flush({ items })
  p.http.expectOne((r) => r.url === 'http://gw/api/v1/pagos/reembolsos').flush({ items: [reembolso(2, { estado: 'SOLICITADO', solicitadoPor: YO })] })
  await p.asentar()
  const abierto = () => p.el().querySelector<HTMLDialogElement>('dialog[open]')
  const escribir = (texto: string) => {
    const area = abierto()!.querySelector('textarea')!
    area.value = texto
    area.dispatchEvent(new Event('input'))
  }
  const confirmar = () => boton(abierto()!, 'Retirar')!.click()
  return { ...p, abierto, escribir, confirmar }
}

describe('Retirar el propio pedido de reverso · [UI contra HTTP simulado] CU-14', () => {
  it('correcto · lo propio pendiente se retira con motivo, un solo envío, y la lista se vuelve a pedir', async () => {
    const t = await montar([reverso(1)])
    boton(t.el(), 'Retirar mi pedido')!.click()
    await t.asentar()
    expect(t.abierto()!.textContent).toContain('Por qué lo retirás')
    t.escribir('no va')
    t.confirmar()
    await t.asentar()
    t.http.expectNone((r) => r.method === 'POST')
    expect(t.abierto()!.textContent).toContain('Contá por qué, con al menos 20 letras.')
    t.escribir(MOTIVO)
    t.confirmar()
    t.confirmar()
    await t.asentar()
    const envio = t.http.expectOne((r) => r.method === 'POST' && r.url === RUTA_DE_RECHAZO)
    expect(envio.request.body).toEqual({ motivo: MOTIVO })
    envio.flush(null, { status: 204, statusText: 'x' })
    await t.asentar()
    lista(t.http).flush({ items: [reverso(1, { estado: 'RECHAZADA' })] })
    await t.asentar()
    expect(t.abierto()).toBeNull()
    expect(t.el().textContent).toContain('Listo: retiraste tu pedido.')
    expect(boton(t.el(), 'Retirar mi pedido')).toBeUndefined()
  })

  it.each([
    ['ajeno', reverso(1, { solicitadaPor: id(999) }), PIDE],
    ['ya resuelto', reverso(1, { estado: 'EJECUTADA' }), PIDE],
    ['sin solicitante', reverso(1, { solicitadaPor: null }), PIDE],
    ['propio sin permiso', reverso(1), LECTOR],
  ])('límite · %s no ofrece retirar, ni tampoco un reembolso propio', async (_, fila, permisos) => {
    const t = await montar([fila], permisos)
    expect(boton(t.el(), 'Retirar mi pedido')).toBeUndefined()
  })

  it.each([
    [409, 'AP-CU14-05', 'Otra persona ya resolvió esta solicitud. Actualizá la lista.'],
    [403, 'SIN_PERMISO', 'No tenés acceso a esto.'],
  ])('rechaza: un %i se dice en el diálogo, con lo escrito, y al cerrarlo la lista se refresca', async (status, codigo, mensaje) => {
    const t = await montar([reverso(1)])
    boton(t.el(), 'Retirar mi pedido')!.click()
    await t.asentar()
    t.escribir(MOTIVO)
    t.confirmar()
    await t.asentar()
    t.http.expectOne((r) => r.url === RUTA_DE_RECHAZO).flush({ codigo, mensaje: 'interno' }, { status, statusText: 'x' })
    await t.asentar()
    expect(t.abierto()!.textContent).toContain(mensaje)
    expect(t.abierto()!.querySelector('textarea')!.value).toBe(MOTIVO)
    boton(t.abierto()!, 'Cancelar')!.click()
    await t.asentar()
    expect(t.abierto()).toBeNull()
    lista(t.http).flush({ items: [] })
  })

  it('límite · cerrado mientras envía: el error de ese intento no aparece en el pedido que se abre después', async () => {
    const t = await montar([reverso(1), reverso(3)])
    boton(t.el(), 'Retirar mi pedido')!.click()
    await t.asentar()
    t.escribir(MOTIVO)
    t.confirmar()
    await t.asentar()
    const envio = t.http.expectOne((r) => r.url === RUTA_DE_RECHAZO)
    t.abierto()!.dispatchEvent(new Event('cancel', { cancelable: true }))
    t.abierto()?.close()
    await t.asentar()
    expect(t.abierto()).toBeNull()
    envio.flush({ codigo: 'AP-CU14-05', mensaje: 'interno' }, { status: 409, statusText: 'x' })
    await t.asentar()
    lista(t.http).flush({ items: [reverso(3)] })
    await t.asentar()
    boton(t.el(), 'Retirar mi pedido')!.click()
    await t.asentar()
    expect(t.abierto()!.textContent).not.toContain('Otra persona ya resolvió')
  })
})
