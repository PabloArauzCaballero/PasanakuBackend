import { createHash } from 'node:crypto'
import { describe, expect, it } from 'vitest'
import { sha256 } from './sha256'

describe('sha256', () => {
  it('correcto y límite: da lo mismo que Node en cada largo que cambia el relleno, con acentos y con el texto vacío', () => {
    for (const texto of [...Array.from({ length: 200 }, (_, n) => 'a'.repeat(n)), 'ñandú · 🙂']) {
      expect(Buffer.from(sha256(texto)).toString('hex')).toBe(createHash('sha256').update(texto).digest('hex'))
    }
  })
})
