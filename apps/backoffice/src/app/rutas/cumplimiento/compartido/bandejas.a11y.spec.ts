import { axe } from 'vitest-axe'
import { describe, expect, it } from 'vitest'
import { BandejaDeAlertas } from '../alertas/bandeja-de-alertas'
import { BandejaDeCasos } from '../casos/bandeja-de-casos'
import { PantallaDeContinuidad } from '../colas/pantalla-de-continuidad'
import { PantallaDeEventos } from '../colas/pantalla-de-eventos'
import { BandejaDeOperaciones } from '../uif/bandeja-de-operaciones'
import { BandejaDeReportes } from '../uif/bandeja-de-reportes'
import { BandejaDeDerechos } from '../derechos/bandeja-de-derechos'
import { PantallaDeDerecho } from '../derechos/pantalla-de-derecho'
import { ContenedorDeAlerta } from '../alertas/contenedor-de-alerta'
import { RegistrarRequerimiento } from '../uif/registrar-requerimiento'
import { asentar, GW, montar, rechazar } from './pruebas.apoyo'

/** WCAG 2.2 AA automático (axe) sobre las bandejas y formularios nuevos del lote L2, en sus estados distintos. */
describe('bandejas de cumplimiento · accesibilidad', () => {
  it('bandeja de alertas con datos y selección, sin violaciones', async () => {
    const { fixture, http } = montar(BandejaDeAlertas, ['CUMPLIMIENTO_ALERTAS', 'CUMPLIMIENTO_CASOS'])
    http.expectOne((r) => r.url === `${GW}/cumplimiento/alertas`).flush({ items: [{ alertaId: 'a-1', reglaCodigo: 'R-1', tipologia: 'T', severidad: 'ALTA', estado: 'ABIERTA', detectadaEn: '2026-10-10T14:00:00Z' }] })
    await asentar(fixture)
    expect(await axe(fixture.nativeElement)).toHaveNoViolations()
  })

  it('bandeja de casos en error (422) con el diálogo de decidir abierto, sin violaciones', async () => {
    const { fixture, http } = montar(BandejaDeCasos, ['CUMPLIMIENTO_CASOS'])
    rechazar(http.expectOne((r) => r.url === `${GW}/cumplimiento/casos`), 422, 'AP-CU44-05')
    await asentar(fixture)
    fixture.componentInstance['decidir']({ casoId: 'c-1', codigo: 'LFT-1' } as never)
    fixture.detectChanges()
    expect(await axe(fixture.nativeElement)).toHaveNoViolations()
  })

  it('cola de continuidad sin permiso (403), sin violaciones', async () => {
    const { fixture, http } = montar(PantallaDeContinuidad, ['AUDITORIA_LEER'])
    rechazar(http.expectOne((r) => r.url === `${GW}/cumplimiento/continuidad/pruebas`), 403)
    await asentar(fixture)
    expect(await axe(fixture.nativeElement)).toHaveNoViolations()
  })

  it('formulario de requerimiento con errores por campo, sin violaciones', async () => {
    const { fixture } = montar(RegistrarRequerimiento, ['AUDITORIA_LEER'], 'OFICIAL_CUMPLIMIENTO')
    fixture.componentInstance.abierto.set(true)
    await fixture.componentInstance.enviar()
    fixture.detectChanges()
    expect(await axe(fixture.nativeElement)).toHaveNoViolations()
  })

  it('indisponibilidad honesta (CU-97), sin violaciones', async () => {
    const { fixture } = montar(ContenedorDeAlerta, [], 'OPERADOR', { alertaId: 'x' })
    expect(await axe(fixture.nativeElement)).toHaveNoViolations()
  })

  it('reportes UIF con acción de fila «Aprobar y enviar», sin violaciones', async () => {
    const { fixture, http } = montar(BandejaDeReportes, ['CUMPLIMIENTO_REPORTAR'])
    http.expectOne((r) => r.url === `${GW}/uif/reportes`).flush({ items: [{ reporteId: 'r-1', catalogoReporteId: 'c', periodo: '2026-09', fechaCorte: '2026-09-30', fechaLimite: '2026-10-10', estado: 'GENERADO', cantidadRegistros: 3, reporteEnCero: false, montoTotal: '10.00' }] })
    await asentar(fixture)
    expect(await axe(fixture.nativeElement)).toHaveNoViolations()
  })

  it('formularios de operaciones con el control incompleto, sin violaciones', async () => {
    const { fixture, http } = montar(BandejaDeOperaciones, ['OPERACIONES_RELEVANTES_VER'])
    const usd = { monto: '1005.75', moneda: 'USD' }
    http.expectOne((r) => r.url === `${GW}/uif/operaciones/formularios`).flush({ items: [{ registroId: 'r-1', titularEnmascarado: '****beef', transaccionId: 't-1', formulario: 'PCC-01', inciso: 'i', concepto: 'CARGA_BILLETERA', baseNormativa: 'b', acumulada: true, monto: usd, montoUsd: usd, acumuladoUsd: usd, umbralUsd: usd, periodo: '2026-12', fechaOperacion: '2026-12-01T16:00:00Z', registradaEn: '2026-12-01T16:00:00Z', declaracion: 'PENDIENTE' }] })
    http.expectOne(`${GW}/uif/operaciones/control`).flush({ totalFueraDeReporte: 1, fueraDeReporte: [{ registroId: '41000000-0000-4000-8000-0000000000b3', formulario: 'PCC-01', periodo: '2026-11', registradaEn: '2026-12-10T12:00:00Z', reporteGeneradoEn: '2026-12-02T12:00:00Z' }], porVolverAMedir: 1, totalCorregidas: 1, corregidas: [{ transaccionId: 't-9', fechaOperacion: '2026-12-02', antesUsd: { monto: '1000.00', moneda: 'USD' }, ahoraUsd: { monto: '100.00', moneda: 'USD' }, cambioAntes: '0.700000', cambioAhora: '7.000000', medidaAntesEn: '2026-12-02T16:00:00Z', corregidaEn: '2026-12-03T16:00:00Z' }], totalFormulariosMedidosDeNuevo: 60, formulariosMedidosDeNuevo: [{ registroId: 'r-9', formulario: 'PCC-01', periodo: '2026-12', antesUsd: { monto: '1000.00', moneda: 'USD' }, ahoraUsd: { monto: '100.00', moneda: 'USD' }, umbralUsd: { monto: '1000.00', moneda: 'USD' }, alcanza: false, medidoEn: '2026-12-03T16:00:00Z' }], desde: '2026-11-20', hasta: '2026-12-25', vigenciaDesde: '2026-11-25', totalAnteriores: 3, totalSinFormulario: 1, totalSinMedir: 1, sinFormulario: [{ transaccionId: 't-2', formulario: 'ROG-03', fechaOperacion: '2026-12-02' }], sinMedir: [{ transaccionId: 't-3', motivo: 'PENDIENTE_UMBRAL', moneda: 'BOB', fechaOperacion: '2026-12-03', recibidaEn: '2026-12-03T12:00:00Z' }] })
    await asentar(fixture)
    expect(await axe(fixture.nativeElement)).toHaveNoViolations()
  })

  it('cola de eventos vacía (sin datos), sin violaciones', async () => {
    const { fixture, http } = montar(PantallaDeEventos, ['AUDITORIA_LEER'], 'RESPONSABLE_RIESGOS')
    http.expectOne((r) => r.url === `${GW}/cumplimiento/riesgos/eventos`).flush({ items: [] })
    await asentar(fixture)
    expect(await axe(fixture.nativeElement)).toHaveNoViolations()
  })

  it('derechos sobre datos: la cola, y un borrado que espera la segunda firma, sin violaciones', async () => {
    const cola = montar(BandejaDeDerechos, ['DERECHOS_DATOS_ATENDER'])
    cola.http.expectOne((r) => r.url === `${GW}/auditoria/derechos`).flush({ items: [{ solicitudId: 's-1', titularEnmascarado: '****beef', tipo: 'CANCELACION', estado: 'EN_PROCESO', recibidaEn: '2026-12-24T12:00:00Z', vence: '2999-01-15T23:59:59Z', esperaConfirmacion: true, borradoAprobado: false }] })
    await asentar(cola.fixture)
    expect(await axe(cola.fixture.nativeElement)).toHaveNoViolations()
  })

  it('un pedido sobre datos personales con su formulario, sin violaciones', async () => {
    const { fixture, http } = montar(PantallaDeDerecho, ['DERECHOS_DATOS_ATENDER'], 'OPERADOR', { solicitudId: 's-1' })
    http.expectOne(`${GW}/auditoria/derechos/s-1`).flush({ solicitudId: 's-1', titularId: 't-1', tipo: 'CANCELACION', descripcion: 'Quiero borrar mis datos', estado: 'RECIBIDA', recibidaEn: '2026-12-24T12:00:00Z', vence: '2999-01-15T23:59:59Z', esPropia: false, propuestoPorVos: false, borradoAprobado: false, esperaConfirmacion: false, respuestasPosibles: [{ respuesta: 'CUENTA_CON_PENDIENTES', resultado: 'RECHAZADA', texto: 'x' }], retenidoPorLey: [] })
    await asentar(fixture)
    expect(await axe(fixture.nativeElement)).toHaveNoViolations()
  })
})
