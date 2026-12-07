import { expect, type Page } from '@playwright/test'

/**
 * Vigila consola y red (regla 80.3.9) contra el backend REAL: un error de consola, una excepción de la página o un
 * 4xx/5xx que la prueba no declaró la hace fallar. Los 5xx NUNCA se permiten: un 5xx del backend es un defecto, no
 * una respuesta esperada. Un 4xx solo se tolera dentro de `permitiendo(...)`, es decir, mientras la prueba lo provoca
 * a propósito (un rechazo del servidor que el formulario debe pintar junto a su campo).
 * Los mensajes llevan método y ruta, nunca cuerpos, cabeceras ni tokens.
 */
export class Vigia {
  readonly problemas: string[] = []
  private permitidos = new Set<number>()

  constructor(page: Page) {
    page.on('console', (m) => {
      if (m.type() !== 'error') return
      const t = m.text()
      const fallo = /Failed to load resource: the server responded with a status of (\d+)/.exec(t)
      if (fallo && Number(fallo[1]) < 500 && this.permitidos.has(Number(fallo[1]))) return
      this.problemas.push(`consola: ${t}`)
    })
    page.on('pageerror', (e) => this.problemas.push(`excepción: ${e.message}`))
    page.on('response', (r) => {
      const ruta = new URL(r.url()).pathname
      if (!ruta.startsWith('/api/v1/') || r.status() < 400) return
      if (r.status() < 500 && this.permitidos.has(r.status())) return
      this.problemas.push(`red: ${r.status()} ${r.request().method()} ${ruta}`)
    })
  }

  /** Tolera estos 4xx mientras corre `accion` (la que provoca el rechazo y espera a verlo pintado). */
  async permitiendo(estados: readonly number[], accion: () => Promise<void>): Promise<void> {
    this.permitidos = new Set(estados)
    try {
      await accion()
    } finally {
      this.permitidos = new Set()
    }
  }

  /** Falla si hubo algo inesperado y lo deja en blanco para la prueba siguiente. */
  cerrar(): void {
    const vistos = this.problemas.splice(0)
    expect(vistos, vistos.join('\n')).toEqual([])
  }
}
