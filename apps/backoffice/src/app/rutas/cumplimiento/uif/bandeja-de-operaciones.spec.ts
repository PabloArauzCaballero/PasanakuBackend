import { describe, expect, it } from 'vitest'
import type { FormularioDeOperacion } from 'clientes/angular/cumplimiento'
import type { Bandeja } from '../compartido/bandeja-por-cursor'
import { asentar, bandejaDe, boton, filasDe, GW, montar, rechazar, textoDe } from '../compartido/pruebas.apoyo'
import { ultimosPeriodos } from '../dominio/operaciones-uif'
import { BandejaDeOperaciones } from './bandeja-de-operaciones'

const LISTA = `${GW}/uif/operaciones/formularios`
const CONTROL = `${GW}/uif/operaciones/control`
const usd = (monto: string) => ({ monto, moneda: 'USD' })
const FORMULARIO = {
  registroId: '41000000-0000-4000-8000-000000000001',
  titularEnmascarado: '****beef',
  transaccionId: '41000000-0000-4000-8000-0000000000a1',
  formulario: 'PCC-01',
  inciso: 'i',
  concepto: 'CARGA_BILLETERA',
  baseNormativa: 'base',
  acumulada: true,
  monto: { monto: '7000.00', moneda: 'BOB' },
  montoUsd: usd('1005.75'),
  acumuladoUsd: usd('1005.75'),
  umbralUsd: usd('1000.00'),
  periodo: '2026-12',
  fechaOperacion: '2026-12-01T16:00:00Z',
  registradaEn: '2026-12-01T16:00:05Z',
  declaracion: 'PENDIENTE',
}
const AL_DIA = { totalFueraDeReporte: 0, fueraDeReporte: [], porVolverAMedir: 0, totalCorregidas: 0, corregidas: [], totalFormulariosMedidosDeNuevo: 0, formulariosMedidosDeNuevo: [], desde: '2026-11-20', hasta: '2026-12-25', vigenciaDesde: '2026-11-25', totalAnteriores: 3, totalSinFormulario: 0, totalSinMedir: 0, sinFormulario: [], sinMedir: [] }
const INCOMPLETO = {
  ...AL_DIA,
  totalSinFormulario: 1,
  totalSinMedir: 60,
  sinFormulario: [{ transaccionId: '41000000-0000-4000-8000-0000000000b1', formulario: 'ROG-03', fechaOperacion: '2026-12-02' }],
  sinMedir: [{ transaccionId: '41000000-0000-4000-8000-0000000000b2', motivo: 'PENDIENTE_TIPO_CAMBIO', moneda: 'BOB', fechaOperacion: '2026-12-03', recibidaEn: '2026-12-03T12:00:00Z' }],
  totalFueraDeReporte: 2,
  fueraDeReporte: [{ registroId: '41000000-0000-4000-8000-0000000000b3', formulario: 'PCC-01', periodo: '2026-11', registradaEn: new Date(Date.now() - 3 * 86_400_000).toISOString(), reporteGeneradoEn: '2026-12-02T12:00:00Z' }],
}
const abrir = () => montar(BandejaDeOperaciones, ['OPERACIONES_RELEVANTES_VER'], 'OFICIAL_CUMPLIMIENTO')

describe('BandejaDeOperaciones · CU-41 y CU-42', () => {
  it('correcto: muestra el formulario enmascarado con su moneda, el aviso de reserva y el control al día', async () => {
    const { fixture, http } = abrir()
    http.expectOne((r) => r.url === LISTA).flush({ items: [FORMULARIO] })
    http.expectOne(CONTROL).flush(AL_DIA)
    await asentar(fixture)
    expect(filasDe<FormularioDeOperacion>(fixture)).toHaveLength(1)
    const texto = textoDe(fixture)
    for (const esperado of ['****beef', 'Bs 7.000,00', 'Carga', 'Sumando la ventana', 'Pendiente', 'Información reservada', 'Al día.', 'Los umbrales rigen desde el', '3 operaciones anteriores quedaron sin medir']) expect(texto).toContain(esperado)
    http.verify()
  })

  it('los tres filtros viajan al servidor y vuelven a la primera página', async () => {
    const { fixture, http } = abrir()
    http.expectOne((r) => r.url === LISTA).flush({ items: [FORMULARIO], proximoAntesDe: FORMULARIO.registradaEn, proximoAntesDeId: FORMULARIO.registroId })
    http.expectOne(CONTROL).flush(AL_DIA)
    await asentar(fixture)
    const bandeja = bandejaDe<Bandeja<FormularioDeOperacion>>(fixture)
    for (const [filtro, valor] of [['formularios', 'ROG-03'], ['periodo', '2026-12'], ['soloSinDeclaracion', 'true']] as const) {
      bandeja.filtrar(filtro, valor)
      const pedido = http.expectOne((r) => r.url === LISTA)
      expect(pedido.request.params.get(filtro)).toBe(valor)
      expect(pedido.request.params.has('antesDe')).toBe(false)
      pedido.flush({ items: [] })
      await asentar(fixture)
    }
  })

  it('control incompleto: dice qué falta, por qué y cuántas más hay', async () => {
    const { fixture, http } = abrir()
    http.expectOne((r) => r.url === LISTA).flush({ items: [] })
    http.expectOne(CONTROL).flush(INCOMPLETO)
    await asentar(fixture)
    const texto = textoDe(fixture)
    for (const esperado of ['Falta 1 formulario', 'ROG-03', '60 operaciones sin medir', 'Falta la cotización del día', 'Se muestran las primeras 1 de 60.', '2 formularios quedaron fuera del reporte de su mes', 'PCC-01 · 2026-11', 'hace 3 días', 'Se muestran las primeras 1 de 2.', 'No hay formularios con estos filtros.']) expect(texto).toContain(esperado)
    expect(texto).not.toContain('Al día.')
  })

  it('un fallo del control no tapa la lista, y se puede reintentar', async () => {
    const { fixture, http } = abrir()
    http.expectOne((r) => r.url === LISTA).flush({ items: [FORMULARIO] })
    rechazar(http.expectOne(CONTROL), 500)
    await asentar(fixture)
    expect(textoDe(fixture)).toContain('No se pudo cargar el control de operaciones.')
    expect(textoDe(fixture)).toContain('****beef')
    boton(fixture, 'Volver a intentar')?.click()
    http.expectOne(CONTROL).flush(AL_DIA)
    await asentar(fixture)
    expect(textoDe(fixture)).toContain('Al día.')
  })

  it('inválido: 403 → sin acceso; 422 AP-CU41-05 → filtro inválido', async () => {
    const { fixture, http } = abrir()
    http.expectOne(CONTROL).flush(AL_DIA)
    rechazar(http.expectOne((r) => r.url === LISTA), 403)
    await asentar(fixture)
    expect(textoDe(fixture)).toContain('No tenés acceso a esta bandeja.')
    void bandejaDe<Bandeja<FormularioDeOperacion>>(fixture).recargar()
    rechazar(http.expectOne((r) => r.url === LISTA), 422, 'AP-CU41-05')
    await asentar(fixture)
    expect(textoDe(fixture)).toContain('El filtro de la lista no es válido')
  })

  it('no ofrece descargar, editar ni avisar a la persona', async () => {
    const { fixture, http } = abrir()
    http.expectOne((r) => r.url === LISTA).flush({ items: [FORMULARIO] })
    http.expectOne(CONTROL).flush(AL_DIA)
    await asentar(fixture)
    expect(fixture.nativeElement.querySelector('ap-exportar-listado')).toBeNull()
    expect(textoDe(fixture)).not.toMatch(/Editar|Eliminar|Notificar|Avisar/)
  })

  it('los meses de remisión se cuentan en La Paz y cruzan el año', () => {
    expect(ultimosPeriodos(new Date('2027-01-01T03:00:00Z'), 2)).toEqual(['2026-12', '2026-11'])
    expect(ultimosPeriodos(new Date('2027-01-01T05:00:00Z'), 2)).toEqual(['2027-01', '2026-12'])
  })

  it('vuelto a medir: muestra las dos medidas y qué formulario ya no alcanza, sin decir de quién', async () => {
    const { fixture, http } = abrir()
    http.expectOne((r) => r.url === `${GW}/uif/operaciones/formularios`).flush({ items: [] })
    http.expectOne(`${GW}/uif/operaciones/control`).flush({ ...AL_DIA, porVolverAMedir: 1, totalCorregidas: 1, corregidas: [{ transaccionId: 't-9', fechaOperacion: '2026-12-02', antesUsd: { monto: '1000.00', moneda: 'USD' }, ahoraUsd: { monto: '100.00', moneda: 'USD' }, cambioAntes: '0.700000', cambioAhora: '7.000000', medidaAntesEn: '2026-12-02T16:00:00Z', corregidaEn: '2026-12-03T16:00:00Z' }], totalFormulariosMedidosDeNuevo: 60, formulariosMedidosDeNuevo: [{ registroId: 'r-9', formulario: 'PCC-01', periodo: '2026-12', antesUsd: { monto: '1000.00', moneda: 'USD' }, ahoraUsd: { monto: '100.00', moneda: 'USD' }, umbralUsd: { monto: '1000.00', moneda: 'USD' }, alcanza: false, medidoEn: '2026-12-03T16:00:00Z' }] })
    await asentar(fixture)
    const texto = (fixture.nativeElement as HTMLElement).textContent!.replace(/\u00a0/g, ' ')
    for (const t of ['Vuelto a medir', '1 operación espera para volver a medirse', 'Ya no alcanza el umbral', '1.000,00', '100,00', 'a 0,70 bolivianos por dólar', 'a 7,00 bolivianos por dólar', 'Se muestran las primeras 1 de 60']) expect(texto).toContain(t)
    expect(texto).not.toContain('Al día.')
  })
})
