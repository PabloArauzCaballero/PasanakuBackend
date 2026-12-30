import { describe, expect, it } from 'vitest'
import { huellaDeArchivo } from './huella-de-archivo'

describe('huellaDeArchivo · R-UIF-15', () => {
  it('correcto: el SHA-256 en hexadecimal del contenido (vector del estándar)', async () => {
    expect(await huellaDeArchivo(new Blob(['abc']))).toBe('ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad')
  })

  it('límite: un archivo vacío tiene huella, y un byte distinto la cambia', async () => {
    expect(await huellaDeArchivo(new Blob([]))).toBe('e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855')
    expect(await huellaDeArchivo(new Blob(['abd']))).not.toBe(await huellaDeArchivo(new Blob(['abc'])))
  })
})
