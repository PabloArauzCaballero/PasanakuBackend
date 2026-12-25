import { axe } from 'vitest-axe'
import { describe, expect, it } from 'vitest'
import { asentar, boton, botonConfirmar, filasDe, GW, montar, rechazar, textoDe } from '../compartido/pruebas.apoyo'
import { diasSinAviso } from './dominio/sin-aviso'
import { ExpedientesSinAviso } from './expedientes-sin-aviso'
import { textosSinAviso as T } from './textos-sin-aviso'

const URL = `${GW}/incumplimientos/sin-aviso`
const ID = 'e4000000-0000-4000-8000-000000000001'
const AVISO = `${GW}/incumplimientos/${ID}/aviso`
const FILA = { expedienteId: ID, codigoExpediente: 'EXP-SINT-0001', avisoQueFalta: 'DESCARGO_HABILITADO', desde: '2026-12-01T10:00:00Z', habriaVencidoEl: '2026-12-06T10:00:00Z', restringida: true, frenadoDesde: null as string | null, frenadoPor: null as string | null, vecesFrenado: 0 }

async function conUna() {
  const m = montar(ExpedientesSinAviso, ['INCUMPLIMIENTO_RESOLVER'])
  m.http.expectOne((r) => r.url === URL).flush({ items: [FILA], pagina: 1, limite: 25, total: 1 })
  await asentar(m.fixture)
  return m
}

/** R-GAR-21 · expedientes sin aviso **[UI contra HTTP simulado: contrato real de garantía 5.1.0]**. */
describe('ExpedientesSinAviso · listarExpedientesSinAviso y avisarDeNuevo', () => {
  it('correcto: dice qué aviso falta y si hay restricción; confirma antes de pedirlo y pide una sola vez', async () => {
    const { fixture, http } = await conUna()
    expect(textoDe(fixture)).toContain(T.avisos['DESCARGO_HABILITADO'])
    expect(textoDe(fixture)).toContain(T.restringida)
    boton(fixture, T.avisar)!.click()
    fixture.detectChanges()
    expect(textoDe(fixture)).toContain('empieza a correr un plazo entero')
    http.expectNone(AVISO)
    botonConfirmar(fixture).click()
    fixture.detectChanges()
    botonConfirmar(fixture).click()
    http.expectOne((r) => r.url === AVISO && r.method === 'POST').flush({ expedienteId: ID, pedido: true })
    await asentar(fixture)
    expect(textoDe(fixture)).toContain(T.pedido('EXP-SINT-0001'))
    http.verify()
  })

  it('límite: pedirlo otra vez el mismo día lo dice, no aparenta que salió otro', async () => {
    const { fixture, http } = await conUna()
    boton(fixture, T.avisar)!.click()
    fixture.detectChanges()
    botonConfirmar(fixture).click()
    http.expectOne(AVISO).flush({ expedienteId: ID, pedido: false })
    await asentar(fixture)
    expect(textoDe(fixture)).toContain(T.yaPedido('EXP-SINT-0001'))
  })

  it.each([
    [422, 'AP-CU25-05', T.errores.imputado],
    [403, 'AP-SEG-01', T.errores.sinPermiso],
    [500, undefined, T.errores.generico],
  ])('inválido: un %i %s se explica sin el texto del servidor', async (estado, codigo, mensaje) => {
    const { fixture, http } = await conUna()
    boton(fixture, T.avisar)!.click()
    fixture.detectChanges()
    botonConfirmar(fixture).click()
    rechazar(http.expectOne(AVISO), estado, codigo)
    await asentar(fixture)
    expect(textoDe(fixture)).toContain(mensaje)
    expect(textoDe(fixture)).not.toContain('texto del servidor')
    expect(filasDe(fixture)).toHaveLength(1)
  })

  it('inválido: si ya no le falta el aviso, lo dice y vuelve a leer la lista', async () => {
    const { fixture, http } = await conUna()
    boton(fixture, T.avisar)!.click()
    fixture.detectChanges()
    botonConfirmar(fixture).click()
    rechazar(http.expectOne(AVISO), 422, 'AP-CU25-14')
    await asentar(fixture)
    http.expectOne((r) => r.url === URL).flush({ items: [], pagina: 1, limite: 25, total: 0 })
    await asentar(fixture)
    expect(textoDe(fixture)).toContain(T.errores.yaNoFalta)
    expect(textoDe(fixture)).toContain(T.vacio)
  })

  it.each([
    [1, 'SIN_ACCESO', 'No puede entrar a su cuenta', false],
    [3, 'VENCIO_SUSPENDIDA', 'venció con la cuenta suspendida', true],
    [2, 'SUSPENDIDA', 'suspendida y no puede pagar', true],
    [1, 'UNO_NUEVO', 'Desde el 10 dic 2026', false],
  ])('límite: frenado %i vez por %s, dice por qué y no ofrece avisar', async (veces, frenadoPor, dice, loCuenta) => {
    const { fixture, http } = montar(ExpedientesSinAviso, ['INCUMPLIMIENTO_RESOLVER'])
    http.expectOne((r) => r.url === URL).flush({ items: [{ ...FILA, frenadoDesde: '2026-12-10T15:00:00Z', frenadoPor, vecesFrenado: veces }], pagina: 1, limite: 25, total: 1 })
    await asentar(fixture)
    expect(textoDe(fixture)).toContain(T.frenado)
    expect(textoDe(fixture)).toContain(T.seAvisaAlVolver)
    expect(textoDe(fixture).includes(`Es la vez ${veces}`)).toBe(loCuenta)
    expect(textoDe(fixture)).toContain(dice)
    expect((fixture.nativeElement as HTMLElement).querySelector(`button[aria-label^="${T.avisar}"]`)).toBeNull()
    expect(await axe(fixture.nativeElement)).toHaveNoViolations()
  })

  it('inválido: si la cuenta se bloqueó mientras tanto, lo explica y vuelve a leer la lista', async () => {
    const { fixture, http } = await conUna()
    boton(fixture, T.avisar)!.click()
    fixture.detectChanges()
    botonConfirmar(fixture).click()
    rechazar(http.expectOne(AVISO), 422, 'AP-CU25-15')
    await asentar(fixture)
    http.expectOne((r) => r.url === URL).flush({ items: [{ ...FILA, frenadoDesde: '2026-12-10T15:00:00Z', frenadoPor: 'SIN_ACCESO', vecesFrenado: 1 }], pagina: 1, limite: 25, total: 1 })
    await asentar(fixture)
    expect(textoDe(fixture)).toContain(T.errores.frenado)
  })

  it('estados: cargando, vacío que orienta, error con reintento y sin permiso', async () => {
    const { fixture, http } = montar(ExpedientesSinAviso, ['INCUMPLIMIENTO_RESOLVER'])
    expect((fixture.nativeElement as HTMLElement).querySelector('ap-esqueleto')).toBeTruthy()
    rechazar(http.expectOne((r) => r.url === URL), 500)
    await asentar(fixture)
    boton(fixture, 'Volver a intentar')!.click()
    http.expectOne((r) => r.url === URL).flush({ items: [], pagina: 1, limite: 25, total: 0 })
    await asentar(fixture)
    expect(textoDe(fixture)).toContain(T.explicacionVacio)
  })

  it.each([
    ['2026-12-25T03:59:00Z', '2026-12-25T04:01:00Z', 1, 'hace 1 día'],
    ['2026-12-25T10:00:00Z', '2026-12-25T23:00:00Z', 0, 'hoy'],
    ['2026-12-01T10:00:00Z', '2026-12-25T10:00:00Z', 24, 'hace 24 días'],
    ['2026-12-26T10:00:00Z', '2026-12-25T10:00:00Z', 0, 'hoy'],
  ])('límite: la antigüedad de %s a %s se cuenta en días de La Paz', (desde, ahora, dias, texto) => {
    expect(diasSinAviso(desde, new Date(ahora).getTime())).toBe(dias)
    expect(T.antiguedad(dias)).toBe(texto)
  })

  it('sin permiso: un 403 no se muestra como lista vacía', async () => {
    const { fixture, http } = montar(ExpedientesSinAviso, [])
    rechazar(http.expectOne((r) => r.url === URL), 403)
    await asentar(fixture)
    expect(textoDe(fixture)).toContain('No tenés acceso')
  })

  it('accesibilidad: con datos y con el diálogo abierto, sin violaciones', async () => {
    const { fixture } = await conUna()
    expect(await axe(fixture.nativeElement)).toHaveNoViolations()
    boton(fixture, T.avisar)!.click()
    fixture.detectChanges()
    expect(await axe(fixture.nativeElement)).toHaveNoViolations()
  })
})
