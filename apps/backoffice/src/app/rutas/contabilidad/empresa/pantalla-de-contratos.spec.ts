import type { HttpTestingController } from '@angular/common/http/testing'
import { axe } from 'vitest-axe'
import { beforeEach, describe, expect, it } from 'vitest'
import { configurarListado, textoDe } from '../listado/listado.apoyo'
import { montarConsulta, responder } from './consulta.apoyo'
import { PantallaDeContratos, situacionDe, type Contrato } from './pantalla-de-contratos'

const contrato: Contrato = { contratoId: 'c-1', terceroId: 't-1', proveedor: 'Proveedor de ensayo', numero: 'N-1', objeto: 'Hosting', fechaInicio: '2026-01-01', fechaFin: '2026-12-30', situacion: 'POR_VENCER', diasParaVencer: 10 }

describe('PantallaDeContratos', () => {
  let http: HttpTestingController
  beforeEach(() => (http = configurarListado(['CONTABILIDAD_ERP_REPORTES'])))

  it('aceptado · avisa cuántos vencen y con qué plazo; quien solo lee no registra', async () => {
    const f = await montarConsulta(PantallaDeContratos)
    await responder(f, http, '/erp/contratos', { diasDeAviso: 30, items: [contrato], truncado: true })
    expect(textoDe(f)).toContain('1 contrato(s)')
    expect(textoDe(f)).toContain('Vence en 10 días')
    expect(textoDe(f)).toContain('solo los primeros')
    expect(textoDe(f)).not.toContain('Nuevo contrato')
    expect(await axe(f.nativeElement)).toHaveNoViolations()
  })

  it('límite e inválido · el día que vence, vencido, y el error se puede reintentar', async () => {
    expect(situacionDe({ ...contrato, diasParaVencer: 0 })).toBe('Vence hoy')
    expect(situacionDe({ ...contrato, situacion: 'VENCIDO', diasParaVencer: -3 })).toBe('Vencido hace 3 días')
    const f = await montarConsulta(PantallaDeContratos)
    await responder(f, http, '/erp/contratos', {}, 500)
    expect(textoDe(f)).toContain('Volver a intentar')
  })
})
