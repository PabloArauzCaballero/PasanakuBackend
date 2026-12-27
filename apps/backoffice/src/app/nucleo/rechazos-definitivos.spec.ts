import { describe, expect, it } from 'vitest'
import { esRechazoDefinitivo } from './rechazos-definitivos'

describe('rechazos definitivos', () => {
  it('la clave cerrada (AP-CU00-06) suelta la clave; lo que sigue en proceso, no', () => {
    expect(esRechazoDefinitivo(409, 'AP-CU00-06')).toBe(true)
    expect(esRechazoDefinitivo(409, 'AP-CU00-02')).toBe(false)
  })
})
