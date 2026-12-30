import { describe, expect, it } from 'vitest'
import { sumaDe } from '../dominio/cu245-restituciones'
import { boton, id } from '../listado/libro.apoyo'
import { acto, conLista, restitucion, URL_LISTA } from './restituciones.apoyo'

const MOTIVO = 'La persona devolvió la plata por ventanilla'
const PEDIR = `${URL_LISTA}/${id(1)}/actos`
type P = Awaited<ReturnType<typeof conLista>>
const mas = (dias: number) => new Date(Date.now() + dias * 86_400_000).toISOString().slice(0, 10)

/** El campo de esa etiqueta en el diálogo abierto. */
function campo(p: P, etiqueta: string): HTMLInputElement {
  const l = [...p.el().querySelectorAll<HTMLLabelElement>('dialog[open] label')].find((x) => x.textContent?.trim().startsWith(etiqueta))
  return p.el().querySelector(`[id="${l!.htmlFor}"]`) as HTMLInputElement
}
async function poner(p: P, etiqueta: string, valor: string): Promise<void> {
  const c = campo(p, etiqueta)
  c.value = valor
  c.dispatchEvent(new Event(c.tagName === 'SELECT' ? 'change' : 'input'))
  await p.asentar()
}
async function abrirCon(tipo: string, cambios = {}): Promise<P> {
  const p = await conLista([restitucion(1, cambios)])
  boton(p.el(), 'Registrar un paso')!.click()
  await p.asentar()
  await poner(p, 'Qué pasó', tipo)
  return p
}
async function registrar(p: P): Promise<void> {
  boton(p.el(), 'Registrar')!.click()
  await p.asentar()
}
async function comunes(p: P): Promise<void> {
  await poner(p, 'Constancia', ' recibo 41 ')
  await poner(p, 'Qué pasó y por qué', MOTIVO)
}

describe('Registrar un paso de una restitución · [UI contra HTTP simulado] CU-245', () => {
  it('volvió todo: va por lo que falta, sin que nadie escriba el importe', async () => {
    const p = await abrirCon('RECUPERADA', { falta: { monto: '60.00', moneda: 'BOB' } })
    await poner(p, 'Fecha en que entró', '2026-12-20')
    await comunes(p)
    await registrar(p)
    const pedido = p.http.expectOne(PEDIR)
    expect(pedido.request.body).toEqual({ tipo: 'RECUPERADA', importe: { monto: '60.00', moneda: 'BOB' }, recibidoEn: '2026-12-20', comprobante: 'recibo 41', motivo: MOTIVO })
    pedido.flush(acto(9))
    await p.asentar()
    p.http.expectOne((r) => r.url === URL_LISTA).flush({ items: [] })
    await p.asentar()
    expect(p.el().querySelector('.aviso')?.textContent).toContain('Falta que otra persona lo autorice.')
  })

  it.each([['100,01'], ['0'], ['']])('volvió una parte: con «%s» no sale nada y dice por qué', async (monto) => {
    const p = await abrirCon('PAGO')
    await poner(p, 'Importe', monto)
    await poner(p, 'Fecha en que entró', '2026-12-20')
    await comunes(p)
    await registrar(p)
    p.http.expectNone(PEDIR)
    expect(p.el().textContent).toContain('Escribí un importe mayor que cero')
  })

  it('una fecha futura no se acepta', async () => {
    const p = await abrirCon('RECUPERADA')
    await poner(p, 'Fecha en que entró', mas(3))
    await comunes(p)
    await registrar(p)
    p.http.expectNone(PEDIR)
    expect(p.el().textContent).toContain('No puede ser futura.')
  })

  it('un acuerdo: los pagos tienen que sumar lo que falta, al centavo', async () => {
    const p = await abrirCon('ACUERDO')
    await comunes(p)
    await poner(p, 'Días de tolerancia', '5')
    await poner(p, 'Fecha del pago 1', mas(5))
    await poner(p, 'Importe del pago 1', '33,33')
    boton(p.el(), 'Agregar otro pago')!.click()
    await p.asentar()
    await poner(p, 'Fecha del pago 2', mas(35))
    await poner(p, 'Importe del pago 2', '66,66')
    await registrar(p)
    p.http.expectNone(PEDIR)
    expect(p.el().textContent!.replace(/\s/g, ' ')).toContain('Los pagos suman Bs 99,99 y tienen que sumar Bs 100,00.')
    await poner(p, 'Importe del pago 2', '66,67')
    await registrar(p)
    expect(p.http.expectOne(PEDIR).request.body).toEqual({
      tipo: 'ACUERDO', importe: { monto: '100.00', moneda: 'BOB' }, comprobante: 'recibo 41', motivo: MOTIVO, toleranciaDias: 5,
      cuotas: [{ venceEn: mas(5), monto: '33.33' }, { venceEn: mas(35), monto: '66.67' }],
    })
  })

  it('sin la cuenta de pérdida no se ofrece asumirla', async () => {
    const p = await abrirCon('RECUPERADA', { sePuedeAsumir: false })
    expect([...campo(p, 'Qué pasó').querySelectorAll('option')].map((o) => o.getAttribute('value'))).not.toContain('ASUMIDA')
    expect(p.el().textContent).toContain('Asumir la pérdida todavía no está habilitado.')
  })

  it('corregir va por el importe del paso, y si falla no se pierde lo escrito', async () => {
    const p = await conLista([restitucion(1, { falta: { monto: '60.00', moneda: 'BOB' }, actos: [acto(5)] })])
    boton(p.el(), 'Corregir')!.click()
    await p.asentar()
    await comunes(p)
    await registrar(p)
    const pedido = p.http.expectOne(PEDIR)
    expect(pedido.request.body).toEqual({ tipo: 'CORRECCION', corrigeId: id(5), importe: { monto: '40.00', moneda: 'BOB' }, comprobante: 'recibo 41', motivo: MOTIVO })
    pedido.flush({ codigo: 'AP-CU245-04', mensaje: 'crudo', trazaId: 't' }, { status: 422, statusText: 'x' })
    await p.asentar()
    expect(p.el().querySelector('dialog[open]')?.textContent).toContain('lo tiene que resolver otra persona')
    expect(campo(p, 'Qué pasó y por qué').value).toBe(MOTIVO)
  })

  it('la suma es exacta aunque los flotantes no', () => {
    expect(sumaDe(['0.10', '0.20'])).toBe('0.30')
    expect(sumaDe(Array.from({ length: 36 }, () => '277.77'))).toBe('9999.72')
    expect(sumaDe([])).toBe('0.00')
  })
})
