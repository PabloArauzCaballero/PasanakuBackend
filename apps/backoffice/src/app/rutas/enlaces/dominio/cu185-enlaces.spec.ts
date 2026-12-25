import { describe, expect, it } from 'vitest'
import { dibujarQr } from '../cortos/dibujo-del-qr'
import { textosEnlaces } from '../textos'
import { finDelDia, repartirRechazo, ultimoDia } from './cu185-enlaces'

describe('CU-185 · vencimiento por día de La Paz', () => {
  it('el día elegido funciona entero: vence cuando termina en La Paz', () => {
    expect(finDelDia('2026-12-31')).toBe('2027-01-01T04:00:00.000Z')
    expect(finDelDia('')).toBeNull()
  })
  it('ida y vuelta: se muestra el mismo día que se eligió', () => {
    for (const dia of ['2026-12-31', '2028-02-29', '2027-01-01']) expect(ultimoDia(finDelDia(dia))).toBe(dia)
    expect(ultimoDia(null)).toBe('')
  })
})

describe('CU-185 · cada rechazo va a su campo', () => {
  it('el destino dice por qué no sirve', () => {
    expect(repartirRechazo({ mensaje: 'x', codigo: 'AP-CU185-01', razon: 'NO_ES_HTTPS' })).toEqual({ destino: textosEnlaces.razones['NO_ES_HTTPS'] })
    expect(repartirRechazo({ mensaje: 'general', codigo: 'AP-CU185-01', razon: 'OTRA' })).toEqual({ destino: 'general' })
  })
  it('vencimiento y motivo a los suyos; un conflicto, arriba', () => {
    expect(repartirRechazo({ mensaje: 'x', codigo: 'AP-CU185-07' }).vence).toBeTruthy()
    expect(repartirRechazo({ mensaje: 'x', codigo: 'AP-CU185-05' }).motivo).toBeTruthy()
    expect(repartirRechazo({ mensaje: 'cambió', codigo: 'AP-CU185-02' }).general?.mensaje).toBe('cambió')
  })
})

describe('CU-185 · el QR para imprimir no parece uno de cobro', () => {
  const colores = { tinta: 'black', papel: 'white', marca: 'green' }
  it('lleva la leyenda, la dirección y cuatro módulos en blanco alrededor', () => {
    const svg = dibujarQr('https://ir.example/q/abc', '', colores)
    expect(svg).toContain(textosEnlaces.qr.noPaga)
    expect(svg).toContain(textosEnlaces.qr.abre)
    expect(svg).toContain('ir.example/q/abc')
    expect(svg).toMatch(/<path d="M4 4h1v1h-1z/)
  })
  it('el texto del cartel no puede inyectar nada en el archivo', () => {
    const svg = dibujarQr('https://ir.example/q/abc', '"><script>alert(1)</script>', colores)
    expect(svg).not.toContain('<script')
    expect(new DOMParser().parseFromString(svg, 'image/svg+xml').querySelector('parsererror')).toBeNull()
  })
})
