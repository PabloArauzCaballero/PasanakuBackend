import { describe, expect, it } from 'vitest'
import { abrir, boton, enlaces, id } from '../listado/libro.apoyo'
import { acto, CONTABILIDAD, conLista, restitucion, TESORERIA, URL_LISTA, YO } from './restituciones.apoyo'

const ESPERA = { estado: 'SOLICITADO', resueltoPor: null, resueltoEn: null, asientoId: null }

/** El botón de la tarjeta, no el del diálogo que se llama igual. */
const accion = (el: HTMLElement, texto: string) => [...el.querySelectorAll<HTMLButtonElement>('button')].find((b) => !b.closest('dialog') && b.textContent?.trim() === texto)

async function escribir(p: Awaited<ReturnType<typeof conLista>>, texto: string): Promise<void> {
  const area = [...p.el().querySelectorAll('dialog[open] textarea')].at(-1) as HTMLTextAreaElement
  area.value = texto
  area.dispatchEvent(new Event('input'))
  await p.asentar()
}

describe('Restituciones · [UI contra HTTP simulado] CU-245', () => {
  it('aceptado: cuánto falta, de cuánto, por qué y cada paso con su asiento; arranca por las que faltan cerrar', async () => {
    const p = await abrir('/contabilidad/restituciones', TESORERIA)
    const pedido = p.http.expectOne((r) => r.url === URL_LISTA)
    expect(pedido.request.params.get('cerradas')).toBe('false')
    pedido.flush({ items: [restitucion(1, { falta: { monto: '60.00', moneda: 'BOB' }, actos: [acto(5)] })] })
    await p.asentar()
    const texto = p.el().textContent!.replace(/\s+/g, ' ')
    for (const t of ['60,00', '100,00', 'Se cobró dos veces la orden 1', 'Se recuperó una parte', 'recibo 5', '10/12/2026', 'Falta cerrar']) expect(texto).toContain(t)
    expect(enlaces(p.el())).toEqual(expect.arrayContaining([`/contabilidad/asientos/${id(805)}`, `/contabilidad/operaciones/MOVIMIENTO/${id(101)}`]))
  })

  it('Tesorería no autoriza ni rechaza lo que pidió otra persona', async () => {
    const p = await conLista([restitucion(1, { actos: [acto(5, ESPERA)] })])
    expect(p.el().textContent).toContain('Espera autorización')
    expect(accion(p.el(), 'Registrar un paso'), 'con uno esperando no se pide otro').toBeUndefined()
    for (const b of ['Autorizar', 'Rechazar']) expect(accion(p.el(), b), b).toBeUndefined()
  })

  it('Contabilidad autoriza lo que pidió Tesorería; al salir bien se dice y la lista se vuelve a leer', async () => {
    const p = await conLista([restitucion(1, { actos: [acto(5, ESPERA)] })], CONTABILIDAD)
    accion(p.el(), 'Autorizar')!.click()
    await p.asentar()
    expect(p.el().querySelector('dialog[open]')?.textContent).toContain('no se puede deshacer')
    ;[...p.el().querySelectorAll<HTMLButtonElement>('dialog[open] button')].find((b) => b.textContent?.trim() === 'Autorizar')!.click()
    await p.asentar()
    p.http.expectOne(`${URL_LISTA}/actos/${id(5)}/autorizacion`).flush(acto(5))
    await p.asentar()
    p.http.expectOne((r) => r.url === URL_LISTA).flush({ items: [] })
    await p.asentar()
    expect(p.el().querySelector('.aviso')?.textContent).toContain('Autorizado.')
    expect(p.el().textContent).toContain('No falta cerrar ninguna.')
  })

  it('lo que registré yo no lo autorizo: solo puedo retirarlo, y sin motivo no sale nada', async () => {
    const p = await conLista([restitucion(1, { actos: [acto(5, { ...ESPERA, solicitadoPor: YO })] })])
    expect(accion(p.el(), 'Autorizar')).toBeUndefined()
    expect(p.el().textContent).toContain('Lo tiene que autorizar otra persona.')
    boton(p.el(), 'Retirar lo que registré')!.click()
    await p.asentar()
    boton(p.el(), 'Retirar')!.click()
    await p.asentar()
    p.http.expectNone(`${URL_LISTA}/actos/${id(5)}/rechazo`)
    await escribir(p, 'Cargué el número de otro recibo por error')
    boton(p.el(), 'Retirar')!.click()
    await p.asentar()
    const pedido = p.http.expectOne(`${URL_LISTA}/actos/${id(5)}/rechazo`)
    expect(pedido.request.body).toEqual({ motivo: 'Cargué el número de otro recibo por error' })
    pedido.flush({ codigo: 'AP-CU245-02', mensaje: 'crudo', trazaId: 't' }, { status: 422, statusText: 'x' })
    await p.asentar()
    expect(p.el().querySelector('dialog[open]')?.textContent).toContain('ya se resolvió')
    expect(p.el().textContent).not.toContain('crudo')
  })

  it('sin las cuentas de Contabilidad no se ofrece registrar y se dice por qué', async () => {
    const p = await conLista([restitucion(1, { sePuedeCobrar: false, sePuedeAsumir: false })])
    expect(accion(p.el(), 'Registrar un paso')).toBeUndefined()
    expect(p.el().textContent).toContain('Contabilidad tiene que definir con qué cuentas se registra.')
  })

  it('quien solo lee el libro mira y no tiene ninguna acción', async () => {
    const p = await conLista([restitucion(1, { actos: [acto(5, ESPERA)] }), restitucion(2, { actos: [acto(6)] })], ['CONTABILIDAD_LIBRO_LEER', 'CONTABILIDAD_ERP_COBRAR'])
    for (const b of ['Autorizar', 'Rechazar', 'Corregir', 'Registrar un paso']) expect(accion(p.el(), b), b).toBeUndefined()
  })

  it('un paso corregido no se corrige otra vez, y una corrección tampoco', async () => {
    const p = await conLista([restitucion(1, { actos: [acto(5), acto(6, { tipo: 'CORRECCION', corrigeId: id(5) })] })])
    expect(accion(p.el(), 'Corregir')).toBeUndefined()
  })

  it('límite: vacío; error: 403 sin lista y 500 con reintento, sin el mensaje crudo', async () => {
    expect((await conLista([])).el().textContent).toContain('No falta cerrar ninguna.')
  })

  it('error: 500 se puede reintentar; 403 dice quién las ve', async () => {
    const p = await abrir('/contabilidad/restituciones', TESORERIA)
    p.http.expectOne((r) => r.url === URL_LISTA).flush({ codigo: 'AP-X', mensaje: 'crudo', trazaId: 't' }, { status: 500, statusText: 'x' })
    await p.asentar()
    expect(p.el().textContent).toContain('No pudimos cargar las restituciones.')
    expect(p.el().textContent).not.toContain('crudo')
    boton(p.el(), 'Volver a intentar')!.click()
    p.http.expectOne((r) => r.url === URL_LISTA).flush({ codigo: 'AP-GW-403', mensaje: 'x', trazaId: 't' }, { status: 403, statusText: 'x' })
    await p.asentar()
    expect(p.el().textContent).toContain('Las restituciones las ve quien trabaja en')
  })
})
