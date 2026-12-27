import { describe, expect, it } from 'vitest'
import { configurar, texto } from '../publicidad.apoyo'
import { PasoDeDecision } from './paso-de-decision'
import { SeccionDeCribado } from './seccion-de-cribado'
import { expediente, montarCon } from './socios.apoyo'

const CARTEL = 'Listas simuladas: no sirve como control real'
const controlado = { cribado: { cribadoId: 'c-1', resultado: 'SIN_COINCIDENCIA' as const } }

/** CU-143 · El cartel va donde se lee el resultado del control y donde se decide, también con el expediente ya aprobado. */
describe('AvisoDeListasSimuladas · CU-143', () => {
  for (const [nombre, pantalla] of [['control en listas', SeccionDeCribado], ['decisión', PasoDeDecision]] as const) {
    it(`correcto · ${nombre}: con listas simuladas se avisa, sin resolver y ya aprobado`, async () => {
      configurar(['PUBLICIDAD_ANUNCIANTES'])
      for (const estado of ['EN_REVISION', 'APROBADO'] as const) {
        const f = await montarCon<unknown>(pantalla, { expediente: expediente({ ...controlado, estado, listasSimuladas: true }) })
        expect(texto(f)).toContain(CARTEL)
      }
    })

    it(`límite · ${nombre}: con listas reales, o sin control todavía, no hay cartel`, async () => {
      configurar(['PUBLICIDAD_ANUNCIANTES'])
      for (const e of [expediente({ ...controlado, listasSimuladas: false }), expediente()]) {
        const f = await montarCon<unknown>(pantalla, { expediente: e })
        expect(texto(f)).not.toContain(CARTEL)
      }
    })
  }
})
