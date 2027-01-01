import type { HttpTestingController } from '@angular/common/http/testing'
import type { ComponentFixture } from '@angular/core/testing'
import { TestBed } from '@angular/core/testing'
import { ejemploDe } from '@aportaya/simulado'
import { axe } from 'vitest-axe'
import { beforeEach, describe, expect, it } from 'vitest'
import { Sesion } from '../../../nucleo/sesion'
import { asentar, configurar, GW, responder, texto } from '../comun/bandeja.apoyo'
import { BandejaDeDesembolsos } from './bandeja-de-desembolsos'
import type { DesembolsoEnLista } from './dominio/cu28-desembolsos'
import { textosDesembolsos } from './textos'

/** R-DES-11 · **[UI contra HTTP simulado: contrato de entregas 7.6.0]**. Datos sintéticos. */
const T = textosDesembolsos.reenvio
const YO = 'aaaaaaaa-0000-4000-8000-000000000001'
const OTRA = 'aaaaaaaa-0000-4000-8000-000000000002'
const OK = ejemploDe('entregas', 'listarDesembolsos', 'ok').cuerpo as { items: DesembolsoEnLista[] }
const FILA = { ...OK.items[0]!, estado: 'RECHAZADA', reenvio: undefined } as unknown as DesembolsoEnLista
const URL = `${GW}/desembolsos/${FILA.ordenId}/reenvio`
const CUENTA = { cuentaId: 'cccccccc-0000-4000-8000-000000000001', banco: 'Banco de Prueba', numeroEnmascarado: '****7766', yaRechazoUnEnvio: false }
const ESTADO = { cuentaDestino: CUENTA, ordenId: FILA.ordenId, entregaId: FILA.entregaId, monto: { monto: '5982.00', moneda: 'BOB' }, ordenesPorDocumentar: [{ ordenId: FILA.ordenId, creadaEn: '2026-12-30T10:00:00Z' }] }
const PEDIDO = {
  ...ESTADO,
  ordenesPorDocumentar: [{ ...ESTADO.ordenesPorDocumentar[0], referencia: 'CONSTANCIA-1', fecha: '2026-12-31' }],
  pedido: { pedidoId: 'eeeeeeee-0000-4000-8000-000000000001', pedidoPor: OTRA, pedidoEn: '2026-12-31T10:00:00Z' },
}

describe('BandejaDeDesembolsos · volver a enviar', () => {
  let http: HttpTestingController
  beforeEach(() => (http = configurar()))

  async function con(permisos: string[]): Promise<ComponentFixture<BandejaDeDesembolsos>> {
    TestBed.inject(Sesion).abrir('t', permisos, 'r', YO)
    const f = TestBed.createComponent(BandejaDeDesembolsos)
    f.detectChanges()
    await f.whenStable()
    await responder(f, http.expectOne((r) => r.url === `${GW}/desembolsos`), { items: [FILA], proximoAntesDe: null, proximoAntesDeId: null })
    return f
  }
  const raiz = (f: ComponentFixture<unknown>) => f.nativeElement as HTMLElement
  const enFila = (f: ComponentFixture<unknown>) => raiz(f).querySelector<HTMLButtonElement>(`button[aria-label^="${T.accion}, orden"]`)
  const enDialogo = (f: ComponentFixture<unknown>, nombre: string) => [...raiz(f).querySelectorAll<HTMLButtonElement>('ap-dialogo button')].find((b) => b.textContent?.trim() === nombre)
  async function abrir(f: ComponentFixture<unknown>, estado: object, codigo = 200) {
    enFila(f)!.click()
    f.detectChanges()
    await responder(f, http.expectOne(URL), estado, codigo)
  }
  function escribir(f: ComponentFixture<unknown>, tipo: 'text' | 'date', valor: string) {
    const i = raiz(f).querySelector<HTMLInputElement>(`ap-dialogo input[type="${tipo}"]`)!
    i.value = valor
    i.dispatchEvent(new Event('input'))
    f.detectChanges()
  }

  it('sin los permisos de entregas no hay botón (auditoría solo mira la bandeja)', async () => {
    const f = await con(['AUDITORIA_LEER'])
    expect(enFila(f)).toBeNull()
  })

  it('correcto: pide con la constancia, una sola vez aunque se pulse dos, y la bandeja se vuelve a leer', async () => {
    const f = await con(['ENTREGA_EJECUTAR'])
    await abrir(f, ESTADO)
    escribir(f, 'text', 'CONSTANCIA-1')
    escribir(f, 'date', '2026-12-31')
    enDialogo(f, T.pedir)!.click()
    enDialogo(f, T.pedir)?.click()
    const p = http.expectOne((r) => r.method === 'POST' && r.url === URL)
    expect(p.request.body).toEqual({ constancias: [{ ordenId: FILA.ordenId, referencia: 'CONSTANCIA-1', fecha: '2026-12-31' }] })
    await responder(f, p, PEDIDO)
    await asentar(f)
    expect(texto(f)).toContain(T.pedido)
    http.expectOne((r) => r.url === `${GW}/desembolsos`)
  })

  it('límite: sin constancia no viaja nada; un rechazo del servidor deja lo escrito', async () => {
    const f = await con(['ENTREGA_EJECUTAR'])
    await abrir(f, ESTADO)
    enDialogo(f, T.pedir)!.click()
    f.detectChanges()
    expect(texto(f)).toContain(T.faltaReferencia)
    expect(texto(f)).toContain(T.faltaFecha)
    http.expectNone((r) => r.method === 'POST')
    escribir(f, 'text', 'CONSTANCIA-1')
    escribir(f, 'date', '2026-12-31')
    enDialogo(f, T.pedir)!.click()
    await responder(f, http.expectOne((r) => r.method === 'POST'), { codigo: 'AP-CU28-31', mensaje: 'crudo' }, 422)
    expect(texto(f)).toContain('Falta la constancia del banco')
    expect(texto(f)).not.toContain('crudo')
    expect(raiz(f).querySelector<HTMLInputElement>('ap-dialogo input[type="text"]')!.value).toBe('CONSTANCIA-1')
  })

  it('apagado: dice por qué y no deja pedir', async () => {
    const f = await con(['ENTREGA_EJECUTAR'])
    await abrir(f, { ...ESTADO, impedimento: 'REENVIO_APAGADO' })
    expect(texto(f)).toContain(T.impedimentos.REENVIO_APAGADO)
    expect(enDialogo(f, T.pedir)).toBeUndefined()
    expect(raiz(f).querySelector('ap-dialogo input')).toBeNull()
  })

  it('dos personas: quien pidió espera; quien autoriza ve la constancia y el segundo factor, y sin código no viaja nada', async () => {
    const f = await con(['ENTREGA_EJECUTAR', 'ENTREGA_AUTORIZAR'])
    await abrir(f, { ...PEDIDO, pedido: { ...PEDIDO.pedido, pedidoPor: YO } })
    expect(texto(f)).toContain(T.esperaOtra)
    expect(enDialogo(f, T.aprobar)).toBeUndefined()
    enDialogo(f, T.listo)!.click()
    f.detectChanges()
    await abrir(f, PEDIDO)
    expect(texto(f)).toContain('CONSTANCIA-1')
    expect(raiz(f).querySelector('ap-campo-de-firma')).not.toBeNull()
    enDialogo(f, T.aprobar)!.click()
    f.detectChanges()
    expect(texto(f)).toContain(T.faltaCodigo)
    http.expectNone((r) => r.method === 'POST')
  })

  it('la cuenta de destino: se ve enmascarada, avisa si ya rechazó un envío y viaja la que se miró', async () => {
    const f = await con(['ENTREGA_AUTORIZAR'])
    await abrir(f, { ...PEDIDO, cuentaDestino: { ...CUENTA, yaRechazoUnEnvio: true } })
    expect(texto(f)).toContain('Banco de Prueba · •••• 7766')
    expect(texto(f)).toContain(T.mismaCuenta)
    enDialogo(f, T.cerrar)!.click()
    f.detectChanges()
    await abrir(f, { ...PEDIDO, cuentaDestino: undefined })
    expect(texto(f)).toContain(T.sinCuenta)
    enDialogo(f, T.aprobar)!.click()
    f.detectChanges()
    http.expectNone((r) => r.method === 'POST')
  })

  it('con un aviso del banco sin conciliar no ofrece pedir', async () => {
    const f = await con(['ENTREGA_EJECUTAR'])
    await abrir(f, { ...ESTADO, impedimento: 'AVISO_SIN_CONCILIAR' })
    expect(texto(f)).toContain(T.impedimentos.AVISO_SIN_CONCILIAR)
    expect(enDialogo(f, T.pedir)).toBeUndefined()
  })

  it('error y sin permiso: 500 se reintenta; 403 no ofrece reintento', async () => {
    const f = await con(['ENTREGA_EJECUTAR'])
    await abrir(f, { codigo: 'AP-GW-500', mensaje: 'crudo' }, 500)
    expect(texto(f)).toContain(T.noCargo)
    expect(texto(f)).not.toContain('crudo')
    enDialogo(f, 'Volver a intentar')!.click()
    await responder(f, http.expectOne(URL), { codigo: 'AP-GW-403', mensaje: 'x' }, 403)
    expect(texto(f)).toContain('No tenés acceso')
    expect(enDialogo(f, 'Volver a intentar')).toBeUndefined()
  })

  it('el diálogo no tiene violaciones de axe', async () => {
    const f = await con(['ENTREGA_EJECUTAR'])
    await abrir(f, ESTADO)
    const r = await axe(raiz(f).querySelector('dialog')!, { rules: { 'color-contrast': { enabled: false } } })
    expect(r.violations).toEqual([])
  })
})
