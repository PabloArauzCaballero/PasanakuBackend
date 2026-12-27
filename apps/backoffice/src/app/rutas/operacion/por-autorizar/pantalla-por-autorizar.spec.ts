import type { HttpTestingController } from '@angular/common/http/testing'
import { beforeEach, describe, expect, it } from 'vitest'
import { axe } from 'vitest-axe'
import { asentar, boton, configurar, GW, montar, texto } from '../comun/bandeja.apoyo'
import { PantallaPorAutorizar } from './pantalla-por-autorizar'
import { abrir, comision, enDialogo, enTarjeta, ID, pedido, reembolso, reverso } from './por-autorizar.apoyo'

describe('Devoluciones por autorizar · CU-14, CU-19 y CU-33', () => {
  let http: HttpTestingController
  beforeEach(() => (http = configurar()))

  it('correcto · muestra las tres clases con importe, motivo, asiento y lo que queda', async () => {
    const f = await abrir({ reversos: [reverso()], comisiones: [comision()], reembolsos: [reembolso()] })
    const t = texto(f)
    for (const x of ['Error operativo', 'Se cobró dos veces la misma cuota.', 'Reclamo a favor de la persona', 'Ya se devolvió', 'Pago duplicado', 'Queda del pago después de este', '2.1.01 · Saldo de grupos']) expect(t).toContain(x)
    expect(await axe(f.nativeElement)).toHaveNoViolations()
  })

  it('límite · vacío en las tres: cada una lo dice', async () => {
    const f = await abrir()
    for (const x of ['No hay reversos esperando.', 'No hay comisiones por devolver.', 'No hay reembolsos esperando.']) expect(texto(f)).toContain(x)
    expect(await axe(f.nativeElement)).toHaveNoViolations()
  })

  it('error · un servicio caído no esconde a los otros, y se puede reintentar', async () => {
    const f = await montar(PantallaPorAutorizar, ['REVERSO_AUTORIZAR'])
    pedido('comisiones').flush({}, { status: 503, statusText: 'x' })
    pedido('reversos').flush({ items: [reverso()] })
    pedido('reembolsos').flush({ items: [] })
    await asentar(f)
    expect(texto(f)).toContain('No pudimos cargar las comisiones.')
    expect(texto(f)).toContain('Se cobró dos veces la misma cuota.')
    boton(f, 'Volver a intentar')!.click()
    await asentar(f)
    pedido('comisiones').flush({ items: [comision()] })
    await asentar(f)
    expect(texto(f)).toContain('Reclamo aceptado')
  })

  it('correcto · autorizar pide confirmación, manda un solo pedido y lo saca de la lista', async () => {
    const f = await abrir({ reversos: [reverso()] })
    enTarjeta(f, 'Autorizar')!.click()
    await asentar(f)
    http.expectNone((r) => r.method === 'POST')
    expect(texto(f)).toContain('Vas a autorizar Bs 300,00.')
    const confirmar = enDialogo(f, 'Autorizar')
    confirmar.click()
    confirmar.click()
    await asentar(f)
    http.expectOne((r) => r.method === 'POST' && r.url === `${GW}/billetera/reversos/${ID(1)}/autorizacion`).flush({}, { status: 201, statusText: 'x' })
    await asentar(f)
    expect(texto(f)).toContain('Listo: quedó autorizado.')
    expect(texto(f)).toContain('No hay reversos esperando.')
  })

  it('invalido · el servidor lo rechaza: dice por qué en esa tarjeta y sigue en la lista', async () => {
    const f = await abrir({ reembolsos: [reembolso()] })
    enTarjeta(f, 'Autorizar')!.click()
    await asentar(f)
    enDialogo(f, 'Autorizar').click()
    await asentar(f)
    http.expectOne((r) => r.url === `${GW}/pagos/reembolsos/${ID(6)}/aprobacion`).flush({ codigo: 'AP-CU19-03', mensaje: 'interno' }, { status: 422, statusText: 'x' })
    await asentar(f)
    expect(texto(f)).toContain('Ese reembolso ya se resolvió. Actualizá la lista.')
    expect(texto(f)).not.toContain('interno')
    expect(enTarjeta(f, 'Autorizar')).toBeDefined()
  })

  it('límite · si la pidió uno mismo no se ofrece autorizar, se dice por qué y se puede retirar; con parte, ninguna de las dos', async () => {
    const f = await abrir({ reversos: [reverso({ impedimento: 'LA_PEDISTE' })] })
    expect(texto(f)).toContain('La pediste vos: la firma otra persona.')
    expect(enTarjeta(f, 'Autorizar')).toBeUndefined()
    expect(enTarjeta(f, 'Retirar mi pedido')).toBeDefined()
    expect(await axe(f.nativeElement)).toHaveNoViolations()
  })

  it('límite · un reverso ya devuelto por otro lado muestra cuánto, no se autoriza y se puede rechazar', async () => {
    const f = await abrir({ reversos: [reverso({ impedimento: 'YA_DEVUELTA', yaDevuelto: '120.00', queda: '180.00' })] })
    for (const x of ['Ya se devolvió', 'Bs 120,00', 'Queda por devolver', 'Bs 180,00', 'Ya se devolvió por otro lado']) expect(texto(f)).toContain(x)
    expect(enTarjeta(f, 'Autorizar')).toBeUndefined()
    expect(enTarjeta(f, 'Rechazar')).toBeDefined()
  })

  it('límite · un reembolso que no salió de la billetera se rechaza, pero no se autoriza', async () => {
    const f = await abrir({ reembolsos: [reembolso({ impedimento: 'CANAL_SIN_REEMBOLSO' })] })
    expect(texto(f)).toContain('Este pago no salió de la billetera')
    expect(enTarjeta(f, 'Autorizar')).toBeUndefined()
    expect(enTarjeta(f, 'Rechazar')).toBeDefined()
  })

  it('límite · con parte en la operación, ni autorizar ni rechazar', async () => {
    const f = await abrir({ reversos: [reverso({ impedimento: 'TENES_PARTE' })], comisiones: [comision({ impedimento: 'TENES_PARTE' })], reembolsos: [reembolso({ impedimento: 'TENES_PARTE' })] })
    expect(texto(f)).toContain('Tenés parte en esta operación')
    expect(enTarjeta(f, 'Autorizar')).toBeUndefined()
    expect(enTarjeta(f, 'Rechazar')).toBeUndefined()
  })

  it('límite · al resolver lo último de la página trae la siguiente: no dice que no hay más', async () => {
    const f = await montar(PantallaPorAutorizar, ['REVERSO_AUTORIZAR'])
    pedido('reversos').flush({ items: [reverso()], proximoDespuesDe: '2026-12-21T15:00:00Z', proximoDespuesDeId: ID(1) })
    pedido('comisiones').flush({ items: [] })
    pedido('reembolsos').flush({ items: [] })
    await asentar(f)
    enTarjeta(f, 'Autorizar')!.click()
    await asentar(f)
    enDialogo(f, 'Autorizar').click()
    await asentar(f)
    http.expectOne((r) => r.method === 'POST').flush({}, { status: 201, statusText: 'x' })
    await asentar(f)
    expect(texto(f)).not.toContain('No hay reversos esperando.')
    pedido('reversos').flush({ items: [reverso({ solicitudId: ID(8), motivo: 'El de la página dos.' })] })
    await asentar(f)
    expect(texto(f)).toContain('El de la página dos.')
    expect(texto(f)).toContain('Listo: quedó autorizado.')
  })

  it('correcto · «Actualizar» vuelve a pedir solo esa lista', async () => {
    const f = await abrir({ reversos: [reverso()] })
    boton(f, 'Actualizar reversos')!.click()
    await asentar(f)
    pedido('reversos').flush({ items: [] })
    await asentar(f)
    expect(texto(f)).toContain('No hay reversos esperando.')
  })

  it('ver más sigue desde el cursor y suma filas', async () => {
    const f = await montar(PantallaPorAutorizar, ['REVERSO_AUTORIZAR'])
    pedido('reversos').flush({ items: [reverso()], proximoDespuesDe: '2026-12-21T15:00:00Z', proximoDespuesDeId: ID(1) })
    pedido('comisiones').flush({ items: [] })
    pedido('reembolsos').flush({ items: [] })
    await asentar(f)
    boton(f, 'Ver más')!.click()
    await asentar(f)
    const p = pedido('reversos')
    expect(p.request.params.get('despuesDeId')).toBe(ID(1))
    p.flush({ items: [reverso({ solicitudId: ID(8), motivo: 'Otro motivo distinto.' })] })
    await asentar(f)
    expect(f.nativeElement.querySelectorAll('ap-tarjeta-de-pendiente')).toHaveLength(2)
    expect(boton(f, 'Ver más')).toBeUndefined()
  })
})

describe('Devoluciones por autorizar · la fecha límite del reclamo (CU-52)', () => {
  let http: HttpTestingController
  beforeEach(() => (http = configurar()))
  const limites = () => http.expectOne((r) => r.url === `${GW}/reclamos/limites`)

  async function conReclamo() {
    const f = await montar(PantallaPorAutorizar, ['REVERSO_AUTORIZAR'])
    pedido('comisiones').flush({ items: [comision({ reclamoId: ID(9) })] })
    pedido('reversos').flush({ items: [] })
    pedido('reembolsos').flush({ items: [] })
    await asentar(f)
    return f
  }

  it('correcto · lo que nació de un reclamo muestra hasta cuándo y avisa antes de vencer', async () => {
    const f = await conReclamo()
    const req = limites()
    expect(req.request.params.get('reclamos')).toBe(ID(9))
    req.flush([{ reclamoId: ID(9), limiteVigente: '2099-01-10T23:00:00Z', abierto: true, porVencer: true }])
    await asentar(f)
    expect(texto(f)).toContain('Hay que contestarlo antes del')
    expect(texto(f)).toContain('Por vencer')
    expect(await axe(f.nativeElement)).toHaveNoViolations()
  })

  it('límite · ya vencido lo dice; ya contestado no alarma', async () => {
    const f = await conReclamo()
    limites().flush([{ reclamoId: ID(9), limiteVigente: '2026-01-10T23:00:00Z', abierto: true, porVencer: true }])
    await asentar(f)
    expect(texto(f)).toContain('Plazo vencido')
    const g = await conReclamo()
    limites().flush([{ reclamoId: ID(9), limiteVigente: '2026-01-10T23:00:00Z', abierto: false, porVencer: false }])
    await asentar(g)
    expect(texto(g)).toContain('ya se contestó')
    expect(texto(g)).not.toContain('Plazo vencido')
  })

  it('error · si no se puede consultar, la solicitud se ve y se puede firmar igual', async () => {
    const f = await conReclamo()
    limites().flush({}, { status: 503, statusText: 'x' })
    await asentar(f)
    expect(texto(f)).toContain('no pudimos consultar su fecha límite')
    expect(boton(f, 'Autorizar')).toBeDefined()
  })
})
