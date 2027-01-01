import { axe } from 'vitest-axe'
import { describe, expect, it } from 'vitest'
import { asentar, boton, botonConfirmar, filasDe, GW, montar, rechazar, textoDe } from '../../cumplimiento/compartido/pruebas.apoyo'
import { RestriccionesDeCobranza } from './restricciones-de-cobranza'
import { textosRestricciones as T } from './textos'

const URL = `${GW}/cobranza/restricciones`
const ID = 'b4000000-0000-4000-8000-000000000002'
const LEVANTAR = `${URL}/${ID}/levantamiento`
const FILA = { restriccionId: ID, usuarioId: 'b4000000-0000-4000-8000-000000000001', codigoExpediente: 'EXP-SINT-0001', nivel: 'LIMITADO', motivo: 'Cuota sin pagar', incluidoEn: '2026-12-01T10:00:00Z', vigenteHasta: null, deudaViva: [{ monto: '700.00', moneda: 'BOB' }], deudaCastigada: [], deudaSinConfirmar: false }
const pagina = (items: unknown[]) => ({ items, pagina: 1, limite: 25, total: items.length })

async function conUna() {
  const m = montar(RestriccionesDeCobranza, ['COBRANZA_GESTIONAR'])
  m.http.expectOne((r) => r.url === URL).flush(pagina([FILA]))
  await asentar(m.fixture)
  return m
}

type Montaje = Awaited<ReturnType<typeof conUna>>

function escribir({ fixture }: Montaje, texto: string): void {
  const area = (fixture.nativeElement as HTMLElement).querySelector('textarea')!
  area.value = texto
  area.dispatchEvent(new Event('input'))
  fixture.detectChanges()
}

async function conElDialogo(motivo = 'Pago verificado') {
  const m = await conUna()
  boton(m.fixture, T.levantar)!.click()
  m.fixture.detectChanges()
  escribir(m, motivo)
  return m
}

/** CU-27 **[UI contra HTTP simulado: contrato de garantía 7.7.0]**. */
describe('RestriccionesDeCobranza · listar y levantar', () => {
  it('correcto: muestra expediente, nivel y deuda; levanta con el motivo una sola vez y vuelve a leer', async () => {
    const m = await conElDialogo('  Pago verificado  ')
    const { fixture, http } = m
    expect(textoDe(fixture)).toContain('EXP-SINT-0001')
    expect(textoDe(fixture)).toContain('1 restricción en la página')
    expect(textoDe(fixture)).toContain(T.niveles['LIMITADO'])
    expect(textoDe(fixture)).toContain('700,00')
    expect(textoDe(fixture)).toContain(T.aunDebe)
    http.expectNone(LEVANTAR)
    botonConfirmar(fixture).click()
    fixture.detectChanges()
    botonConfirmar(fixture).click()
    const pedido = http.expectOne((r) => r.url === LEVANTAR && r.method === 'POST')
    expect(pedido.request.body).toEqual({ motivo: 'Pago verificado' })
    pedido.flush({ levantada: true })
    await asentar(fixture)
    http.expectOne((r) => r.url === URL).flush(pagina([]))
    await asentar(fixture)
    expect(textoDe(fixture)).toContain(T.hecho('EXP-SINT-0001'))
    expect(textoDe(fixture)).toContain(T.vacio)
    http.verify()
  })

  it.each([
    ['sin deuda', [], [], false, T.sinDeuda, null],
    ['dada por perdida', [], [{ monto: '510.00', moneda: 'BOB' }], false, T.dadaPorPerdida, T.debeDadaPorPerdida],
    ['sin confirmar', [], [], true, T.porConfirmar, T.montoSinConfirmar],
  ])('límite: deuda %s, en la lista y en el diálogo', async (_, deudaViva, deudaCastigada, deudaSinConfirmar, celda, alerta) => {
    const { fixture, http } = montar(RestriccionesDeCobranza, ['COBRANZA_GESTIONAR'])
    http.expectOne((r) => r.url === URL).flush(pagina([{ ...FILA, deudaViva, deudaCastigada, deudaSinConfirmar }]))
    await asentar(fixture)
    expect(textoDe(fixture)).toContain(celda)
    if (celda !== T.sinDeuda) expect(textoDe(fixture)).not.toContain(T.sinDeuda)
    boton(fixture, T.levantar)!.click()
    fixture.detectChanges()
    if (alerta) expect(textoDe(fixture)).toContain(alerta)
    else expect(textoDe(fixture)).not.toContain(T.aunDebe)
  })

  it('límite: una página que quedó vacía vuelve a la anterior, no dice que no hay restricciones', async () => {
    const { fixture, http } = montar(RestriccionesDeCobranza, ['COBRANZA_GESTIONAR'])
    const de = (n: string) => (r: { url: string; params: { get(k: string): string | null } }) => r.url === URL && r.params.get('pagina') === n
    http.expectOne(de('1')).flush({ items: [FILA], pagina: 1, limite: 25, total: 26 })
    await asentar(fixture)
    boton(fixture, 'Siguiente')!.click()
    http.expectOne(de('2')).flush({ items: [], pagina: 2, limite: 25, total: 25 })
    await asentar(fixture)
    http.expectOne(de('1')).flush(pagina([FILA]))
    await asentar(fixture)
    expect(textoDe(fixture)).not.toContain(T.vacio)
    expect(filasDe(fixture)).toHaveLength(1)
    http.verify()
  })

  it.each(['', '    '])('inválido: con el motivo «%s» no se puede confirmar ni se envía', async (motivo) => {
    const { fixture, http } = await conElDialogo(motivo)
    expect(botonConfirmar(fixture).disabled).toBe(true)
    botonConfirmar(fixture).click()
    http.expectNone(LEVANTAR)
  })

  it('límite: si ya no estaba para levantar, lo dice y no lo presenta como hecho', async () => {
    const { fixture, http } = await conElDialogo()
    botonConfirmar(fixture).click()
    http.expectOne(LEVANTAR).flush({ levantada: false })
    await asentar(fixture)
    http.expectOne((r) => r.url === URL).flush(pagina([]))
    await asentar(fixture)
    expect(textoDe(fixture)).toContain(T.yaNoEstaba('EXP-SINT-0001'))
    expect(textoDe(fixture)).not.toContain(T.hecho('EXP-SINT-0001'))
  })

  it.each([
    [403, T.errores.sinPermiso],
    [500, T.errores.generico],
  ])('inválido: un %i se explica sin el texto del servidor y conserva lo escrito', async (estado, mensaje) => {
    const { fixture, http } = await conElDialogo()
    botonConfirmar(fixture).click()
    rechazar(http.expectOne(LEVANTAR), estado)
    await asentar(fixture)
    expect(textoDe(fixture)).toContain(mensaje)
    expect(textoDe(fixture)).not.toContain('texto del servidor')
    expect((fixture.nativeElement as HTMLElement).querySelector('textarea')!.value).toBe('Pago verificado')
    expect(filasDe(fixture)).toHaveLength(1)
  })

  it('estados: cargando, error con reintento y vacío que orienta', async () => {
    const { fixture, http } = montar(RestriccionesDeCobranza, ['COBRANZA_GESTIONAR'])
    expect((fixture.nativeElement as HTMLElement).querySelector('ap-esqueleto')).toBeTruthy()
    rechazar(http.expectOne((r) => r.url === URL), 500)
    await asentar(fixture)
    boton(fixture, 'Volver a intentar')!.click()
    http.expectOne((r) => r.url === URL).flush(pagina([]))
    await asentar(fixture)
    expect(textoDe(fixture)).toContain(T.explicacionVacio)
  })

  it('sin permiso: un 403 no se muestra como lista vacía', async () => {
    const { fixture, http } = montar(RestriccionesDeCobranza, [])
    rechazar(http.expectOne((r) => r.url === URL), 403)
    await asentar(fixture)
    expect(textoDe(fixture)).toContain('No tenés acceso')
  })

  it('accesibilidad: con datos y con el diálogo abierto, sin violaciones', async () => {
    const m = await conUna()
    expect(await axe(m.fixture.nativeElement)).toHaveNoViolations()
    boton(m.fixture, T.levantar)!.click()
    m.fixture.detectChanges()
    expect(await axe(m.fixture.nativeElement)).toHaveNoViolations()
  })
})
