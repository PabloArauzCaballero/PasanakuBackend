import type { HttpTestingController } from '@angular/common/http/testing'
import type { ComponentFixture } from '@angular/core/testing'
import { beforeEach, describe, expect, it } from 'vitest'
import { asentar, boton, configurar, GW, montar, responder, texto } from '../../operacion/comun/bandeja.apoyo'
import { ReclamosDeLaRestitucion } from './reclamos-de-la-restitucion'

/** **UI contra HTTP simulado** de los reclamos de una restitución (CU-245). Datos sintéticos. */
const REVERSO = '24500000-0000-4000-8000-000000000001'
const AVISO = '24500000-0000-4000-8000-000000000002'
const LISTA = `${GW}/contabilidad/restituciones/${REVERSO}/reclamos`
const RESOLVER = `${GW}/contabilidad/restituciones/reclamos/${AVISO}/resolucion`
const ABIERTO = { avisoId: AVISO, reversoId: REVERSO, estado: 'ABIERTO', motivo: 'La compra no fue mía' }

describe('ReclamosDeLaRestitucion · [UI contra HTTP simulado] CU-245', () => {
  let http: HttpTestingController
  beforeEach(() => (http = configurar()))

  const pulsar = async (f: ComponentFixture<unknown>, nombre: string) => {
    boton(f, nombre)!.click()
    await asentar(f)
  }
  const abrir = async (avisos: object[]) => {
    const f = await montar(ReclamosDeLaRestitucion, ['RESTITUCION_AUTORIZAR'])
    f.componentRef.setInput('reversoId', REVERSO)
    await asentar(f)
    await pulsar(f, 'Ver reclamos')
    await responder(f, http.expectOne(LISTA), { avisos })
    return f
  }

  it('límite: un aviso sin reclamo se dice como que nadie reclamó', async () => {
    const f = await abrir([{ avisoId: AVISO, reversoId: REVERSO }])
    expect(texto(f)).toContain('Nadie reclamó.')
  })

  it('sin motivo suficiente no se manda nada', async () => {
    const f = await abrir([ABIERTO])
    await pulsar(f, 'Rechazar el reclamo')
    expect(texto(f)).toContain('al menos 20 letras')
    http.expectNone(RESOLVER)
  })

  it('aceptar manda la decisión con su motivo y vuelve a leer', async () => {
    const f = await abrir([ABIERTO])
    f.componentInstance['motivo'].set('El comprobante muestra que no fue esa persona')
    await asentar(f)
    await pulsar(f, 'Aceptar: no se cobra')
    const pedido = http.expectOne(RESOLVER)
    expect(pedido.request.body).toEqual({ aceptado: true, motivo: 'El comprobante muestra que no fue esa persona' })
    await responder(f, pedido, { ...ABIERTO, estado: 'ACEPTADO' })
    await responder(f, http.expectOne(LISTA), { avisos: [{ ...ABIERTO, estado: 'ACEPTADO' }] })
    expect(texto(f)).toContain('Reclamo aceptado')
  })
})
