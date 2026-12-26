import type { OperacionDeProveedor } from 'clientes/angular/notificaciones/model/operacionDeProveedor'
import { describe, expect, it } from 'vitest'
import { accionesDe, adaptadorDe, centavos, comoResponde, costoDe, efectoDe, enlaceSeguro, enviosDe, errorDe, estadoDe, latenciaDe, porQueNoSeCambia, saludDe, SIN_MEDICION, type ProveedorConOperacion } from './operacion-de-proveedor'

/** Datos sintéticos con la forma del contrato (notificaciones 1.3.0). */
const op = (o: Record<string, unknown> = {}) =>
  ({ proveedorId: 'm', adaptador: 'GMAIL_API', adaptadorReal: true, encendido: true, encendidoPor: 'OPERADORES', sePuedeEncender: true, envios: 10, fallidos: 0, costos: [], ...o }) as unknown as OperacionDeProveedor
const prov = (o?: OperacionDeProveedor, extra: Partial<ProveedorConOperacion> = {}): ProveedorConOperacion => ({
  id: 'm', nombre: 'SMS (SMS)', categoria: 'Mensajería · SMS', costoRealUltimoPeriodo: '', moneda: '', activo: 'Activo', prioridad: 9,
  mensajeria: { codigo: 'SMS', canales: ['SMS'], salud: '97.50' }, operacion: o, ...extra,
})

describe('operación de un proveedor en palabras', () => {
  it('correcto: salud, latencia, error, envíos y costo se leen con su unidad', () => {
    const p = prov(op({ latenciaP95Ms: 1240, errorPorcentaje: '12.50', envios: 12, fallidos: 1, costos: [{ monto: '5.0450', moneda: 'BOB' }, { monto: '1.0000', moneda: 'USD' }] }))
    expect([saludDe(p), latenciaDe(p), errorDe(p), enviosDe(p)]).toEqual(['97,5 %', '1,2 s', '12,5 %', '12 (1 no salió)'])
    expect(costoDe(p)).toMatch(/5,05.* y .*1,00.*\(estimado\)/)
    expect(errorDe(prov(op({ errorPorcentaje: '0.00' })))).toBe('0 %')
  })

  it('límite: lo que nadie midió dice «Sin medición», nunca cero; con el simulador o sin envíos la salud no se muestra', () => {
    expect(comoResponde(prov(undefined)).map((f) => f.valor)).toEqual(Array(5).fill(SIN_MEDICION))
    expect(latenciaDe(prov(op({ latenciaP95Ms: null })))).toBe(SIN_MEDICION)
    expect(saludDe(prov(op({ envios: 0 })))).toBe(SIN_MEDICION)
    expect(saludDe(prov(op({ adaptador: 'SIMULADO', adaptadorReal: false })))).toBe(SIN_MEDICION)
    expect(costoDe(prov(op({ adaptadorReal: false, costos: [{ monto: '10.5000', moneda: 'BOB' }] })))).toContain('no se cobró')
    // Cero es el valor de fábrica del precio, no un proveedor gratis.
    expect(costoDe(prov(op({ costos: [{ monto: '0.0000', moneda: 'BOB' }] })))).toBe(SIN_MEDICION)
    expect(enviosDe(prov(op({ envios: 1250, fallidos: 1000 })))).toBe('1.250 (1.000 no salieron)')
    expect(enviosDe(prov(op({ envios: 0 })))).toBe('Ninguno')
  })

  it('límite: el estado es el que enruta y no la columna de la base', () => {
    expect(estadoDe(prov(op({ encendido: true, encendidoPor: 'ENTORNO' }), { activo: 'Inactivo' }))).toBe('Encendido')
    expect(adaptadorDe(prov(op()))).toBe('Gmail')
  })

  it('inválido: dinero, bandeja y encendido por el servidor no ofrecen lo que no se puede, y dicen por qué', () => {
    const dinero = prov(undefined, { mensajeria: undefined })
    expect(accionesDe(dinero)).toEqual([])
    expect(porQueNoSeCambia(dinero)).toContain('solo lectura')
    expect(accionesDe(prov(op({ encendidoPor: 'FIJO' })))).toEqual([])
    expect(accionesDe(prov(op({ encendidoPor: 'ENTORNO' })))).toEqual(['PRIORIDAD'])
    expect(accionesDe(prov(undefined))).toEqual([])
    expect(accionesDe(prov(op({ encendido: false })))).toEqual(['ENCENDER', 'PRIORIDAD'])
    const sinConexion = prov(op({ encendido: false, sePuedeEncender: false }))
    expect(accionesDe(sinConexion)).toEqual(['PRIORIDAD'])
    expect(porQueNoSeCambia(sinConexion)).toContain('no tiene una conexión real')
  })

  it('el efecto avisa si un canal se queda sin nadie y si lo que se enciende es un simulador', () => {
    const p = prov(op())
    expect(efectoDe('APAGAR', p, [p])).toContain('Nadie más lleva SMS')
    expect(efectoDe('APAGAR', p, [p, { ...p, id: 'otro' }])).toContain('otro proveedor')
    expect(efectoDe('ENCENDER', prov(op({ adaptadorReal: false })), [])).toContain('sin que nadie los reciba')
  })

  it('el dinero se redondea sobre el texto, sin pasar por un número con coma flotante', () => {
    expect([centavos('0.4250'), centavos('0.4249'), centavos('1.9950'), centavos('0.0000'), centavos('99999999999999.9950')]).toEqual(['0.43', '0.42', '2.00', '0.00', '100000000000000.00'])
  })

  it('el enlace a los tableros solo abre https o la propia máquina', () => {
    expect(enlaceSeguro('https://tableros.ejemplo.invalid')).toBeTruthy()
    expect(enlaceSeguro('http://localhost:3310')).toBeTruthy()
    for (const malo of ['javascript:alert(1)', 'http://ajeno.invalid', 'http://localhost.ajeno.invalid', '', null, undefined]) expect(enlaceSeguro(malo)).toBeNull()
  })
})
