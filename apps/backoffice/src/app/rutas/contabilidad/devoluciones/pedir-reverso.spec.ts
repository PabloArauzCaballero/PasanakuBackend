import { describe, expect, it } from 'vitest'
import { abrir, boton, enlaces, id, LECTOR, movimiento } from '../listado/libro.apoyo'

const URL = `/contabilidad/operaciones/RETIRO/${id(1)}`
const PEDIR = 'http://gw/api/v1/billetera/reversos'
const MOTIVO = 'El proveedor cobró dos veces la misma orden'

async function operacion(permisos: string[], reverso: object | null = { transaccionOriginalId: id(1) }) {
  const p = await abrir(URL, permisos)
  p.http.expectOne((r) => r.url.includes('/operaciones/')).flush({ clase: 'RETIRO', operacionId: id(1), situacion: 'ASENTADA', movimientos: [movimiento(1)], reverso })
  await p.asentar()
  return p
}

async function completar(p: Awaited<ReturnType<typeof operacion>>, motivo = MOTIVO): Promise<void> {
  boton(p.el(), 'Pedir un reverso')!.click()
  await p.asentar()
  const tipo = p.el().querySelector('dialog select') as HTMLSelectElement
  tipo.value = 'ERROR_OPERATIVO'
  tipo.dispatchEvent(new Event('change'))
  const area = p.el().querySelector('dialog textarea') as HTMLTextAreaElement
  area.value = motivo
  area.dispatchEvent(new Event('input'))
  await p.asentar()
  boton(p.el(), 'Pedir el reverso')!.click()
  await p.asentar()
}

describe('Pedir un reverso desde la operación · [UI contra HTTP simulado] CU-14', () => {
  it('con REVERSO_SOLICITAR se pide, y queda dicho que falta otra persona', async () => {
    const p = await operacion([...LECTOR, 'REVERSO_SOLICITAR'])
    await completar(p)
    const pedido = p.http.expectOne(PEDIR)
    expect(pedido.request.body).toEqual({ transaccionOriginalId: id(1), tipo: 'ERROR_OPERATIVO', motivo: MOTIVO })
    pedido.flush({ solicitudId: id(9), estado: 'SOLICITADA' })
    await p.asentar()
    expect(p.el().querySelector('.listo')?.textContent).toContain('Falta que otra persona lo autorice.')
    expect(enlaces(p.el())).toContain('/contabilidad/devoluciones')
    expect(boton(p.el(), 'Pedir un reverso')).toBeUndefined()
  })

  it.each([[LECTOR], [[...LECTOR, 'REVERSO_AUTORIZAR']]])('con %s no se ofrece: quien solo lee, o solo autoriza, no pide', async (permisos) => {
    expect(boton((await operacion(permisos)).el(), 'Pedir un reverso')).toBeUndefined()
  })

  it('una operación sin nada que reversar no lo ofrece', async () => {
    expect(boton((await operacion([...LECTOR, 'REVERSO_SOLICITAR'], null)).el(), 'Pedir un reverso')).toBeUndefined()
  })

  it.each([
    ['CUOTA_CON_QR', 'una cuota pagada con QR'],
    ['COMPRA_ENTREGADA', 'compra ya entregada'],
    ['YA_PEDIDO', 'espera autorización'],
    ['YA_DEVUELTA', 'ya se devolvió'],
  ])('%s ⇒ sin botón y con el porqué', async (impedimento, texto) => {
    const p = await operacion([...LECTOR, 'REVERSO_SOLICITAR'], { transaccionOriginalId: id(1), impedimento })
    expect(boton(p.el(), 'Pedir un reverso')).toBeUndefined()
    expect(p.el().textContent).toContain(texto)
  })

  it('con el motivo corto no sale ningún pedido y el campo dice qué falta', async () => {
    const p = await operacion([...LECTOR, 'REVERSO_SOLICITAR'])
    await completar(p, 'muy corto')
    p.http.expectNone(PEDIR)
    expect(p.el().textContent).toContain('Contá qué pasó, con al menos 20 letras.')
  })

  it('si falla dice por qué, no pierde lo escrito y el reintento lleva lo mismo', async () => {
    const p = await operacion([...LECTOR, 'REVERSO_SOLICITAR'])
    await completar(p)
    p.http.expectOne(PEDIR).flush({ codigo: 'AP-CU14-08', mensaje: 'crudo', trazaId: 't' }, { status: 422, statusText: 'x' })
    await p.asentar()
    expect(p.el().querySelector('dialog')?.textContent).toContain('Tenés parte en esta operación')
    expect((p.el().querySelector('dialog textarea') as HTMLTextAreaElement).value).toBe(MOTIVO)
    boton(p.el(), 'Pedir el reverso')!.click()
    await p.asentar()
    expect(p.http.expectOne(PEDIR).request.body.motivo).toBe(MOTIVO)
  })
})
