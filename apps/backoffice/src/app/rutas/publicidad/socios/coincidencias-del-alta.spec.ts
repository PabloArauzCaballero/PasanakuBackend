import { describe, expect, it } from 'vitest'
import type { CoincidenciaDelExpediente } from './dominio/tipos'
import { configurar, texto } from '../publicidad.apoyo'
import { PasoDeDecision } from './paso-de-decision'
import { SeccionDeCribado } from './seccion-de-cribado'
import { expediente, montarCon } from './socios.apoyo'
import { textosSocios } from './textos'

const T = textosSocios.coincidencias
const coincidencia = (p: Partial<CoincidenciaDelExpediente> = {}): CoincidenciaDelExpediente => ({
  cribadoId: 'c-1', sobre: 'BENEFICIARIO', nombre: 'Dueña Anterior Sintética', estado: 'CONFIRMADA', vigente: false, hechaEn: '2026-12-01T12:00:00Z', resueltaEn: '2026-12-02T12:00:00Z', liberadaEn: null, ...p,
})

/** CU-143 · R-PUB-35 **[UI contra datos simulados del contrato de publicidad 5.0.0]**. */
describe('Coincidencias del alta · CU-143', () => {
  for (const [nombre, pantalla] of [['control en listas', SeccionDeCribado], ['decisión', PasoDeDecision]] as const) {
    it(`correcto · en ${nombre}, una confirmada de una dueña anterior avisa que el negocio está frenado`, async () => {
      configurar(['PUBLICIDAD_ANUNCIANTES'])
      const f = await montarCon<unknown>(pantalla, { expediente: expediente({ coincidencias: [coincidencia()], faltantes: ['COINCIDENCIA_CONFIRMADA'] }) })
      for (const t of [T.frenado, 'Dueña Anterior Sintética', T.anterior, T.estados.CONFIRMADA]) expect(texto(f)).toContain(t)
    })
  }

  it('límite · liberada: quien aprueba la sigue viendo, sin el aviso de freno', async () => {
    configurar(['PUBLICIDAD_ANUNCIANTES'])
    const f = await montarCon(PasoDeDecision, { expediente: expediente({ faltantes: [], coincidencias: [coincidencia({ estado: 'LIBERADA', liberadaEn: '2026-12-03T12:00:00Z' })] }) })
    expect(texto(f)).toContain(T.estados.LIBERADA)
    expect(texto(f)).not.toContain(T.frenado)
  })

  it('sin hallazgos no agrega nada', async () => {
    configurar(['PUBLICIDAD_ANUNCIANTES'])
    const f = await montarCon(PasoDeDecision, { expediente: expediente({ coincidencias: [] }) })
    expect(texto(f)).not.toContain(T.titulo)
  })
})
