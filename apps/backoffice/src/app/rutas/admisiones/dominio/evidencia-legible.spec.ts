import { evidenciaLegible } from './evidencia-legible'

const evidencia = (extra: string, monto = '0.50', historial = '1') =>
  `{"puntaje": "0.6250", "entradas": {${extra}"reputacion": "87", "afinidadMonto": "${monto}", "afinidadHistorial": "${historial}"}}`

describe('evidenciaLegible', () => {
  it('correcto: con la marca, ninguna afinidad se muestra como medida y el puntaje queda igual', () => {
    const texto = evidenciaLegible(evidencia('"afinidadesSinMedir": "true", '))
    expect(texto).toContain('"afinidadMonto": "sin medir"')
    expect(texto).toContain('"afinidadHistorial": "sin medir"')
    expect(texto).toContain('"puntaje": "0.6250"')
    expect(texto).toContain('"reputacion": "87"')
  })

  it('límite: sin la marca (evidencia anterior) solo el punto medio es «sin medir»', () => {
    const texto = evidenciaLegible(evidencia('', '0.50', '1'))
    expect(texto).toContain('"afinidadMonto": "sin medir"')
    expect(texto).toContain('"afinidadHistorial": "1"')
  })

  it('inválido: un texto que no es la evidencia esperada se muestra tal cual', () => {
    expect(evidenciaLegible('heredada')).toBe('heredada')
    expect(evidenciaLegible('')).toBe('')
  })
})
