import { describe, expect, it } from 'vitest'
import { aEntrada, centesimas, filaVacia, revisar, sinErrores } from './beneficiarios'
import { pasoParaRetomar, pasosDe } from './pasos'
import { resumenDePaquete } from './paquetes'
import { expediente, paquete } from '../socios.apoyo'

const persona = (documento: string, porcentaje: string) => ({ ...filaVacia(), nombre: 'Persona Sintética', documento, porcentaje })

describe('beneficiarios finales · D.S. 4904, art. 17', () => {
  it('aceptado · participaciones exactas que suman 100, con coma o punto, sin coma flotante', () => {
    const r = revisar([persona('1000001', '33,33'), persona('1000002', '33.33'), persona('1000003', '33.34')], '20')
    expect(sinErrores(r)).toBe(true)
    expect(aEntrada(persona('1000001', '33,3')).porcentaje).toBe('33.30')
    expect(centesimas('0.29')).toBe(29)
  })
  it('límite · justo el umbral pasa y un centésimo menos no; 100,01 en total no', () => {
    expect(sinErrores(revisar([persona('1000001', '20')], '20'))).toBe(true)
    expect(revisar([persona('1000001', '19.99')], '20').filas[0]?.porcentaje).toBe('porcentaje')
    expect(revisar([persona('1000001', '50'), persona('1000002', '50.01')], '20').suma).toBe(true)
  })
  it('inválido · documento repetido, vacío y alta gerencia acompañada', () => {
    const r = revisar([persona('abc-1000', '60'), persona('ABC-1000', '30'), { ...filaVacia('ALTA_GERENCIA'), nombre: '', documento: 'x' }], '20')
    expect(r.filas.map((f) => f.documento)).toEqual([undefined, 'repetido', 'documento'])
    expect(r.filas[2]?.nombre).toBe('obligatorio')
    expect(r.gerencia).toBe(true)
  })
})

describe('pasos del alta', () => {
  it('el servidor manda dónde retomar; terminado va a los accesos y rechazado a la decisión', () => {
    expect(pasoParaRetomar(expediente({ pasoActual: 'PERSONAS' }))).toBe('personas')
    expect(pasoParaRetomar(expediente({ estado: 'RECHAZADO', pasoActual: 'RECHAZADO' }))).toBe('decision')
    const listo = expediente({ estado: 'APROBADO', faltantes: [], pasoActual: 'LISTO', paquete: { paqueteId: 'p', nombre: 'General' }, usuariosActivos: 1 })
    expect(pasoParaRetomar(listo)).toBe('accesos')
    expect(pasosDe(listo).every((p) => p.estado === 'hecho')).toBe(true)
  })
  it('nada se opera antes de aprobar: paquete y accesos bloqueados', () => {
    const p = pasosDe(expediente({ faltantes: [] }))
    expect(p.filter((x) => x.estado === 'bloqueado').map((x) => x.paso)).toEqual(['paquete', 'accesos'])
    expect(pasosDe(expediente({ estado: 'RECHAZADO' })).find((x) => x.paso === 'decision')?.estado).toBe('detenido')
  })
})

it('resumen de un paquete · topes, categorías por nombre y lo que no incluye', () => {
  const nombres = new Map([['HOGAR', 'Hogar']])
  expect(resumenDePaquete(paquete(), nombres)).toEqual(['Productos sin tope · Hasta 1 sucursal · Hasta 3 usuarios', 'Categorías: Hogar', 'Incluye chat con clientes, carga por planilla'])
  expect(resumenDePaquete(paquete({ incluyeChat: false, incluyeImportacion: false, todasLasCategorias: true }), nombres).slice(1)).toEqual(['Todas las categorías', 'Sin chat, publicidad ni carga por planilla'])
})
