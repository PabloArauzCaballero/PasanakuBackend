import type { ErrorTraducido } from './errores'
import { desenlace } from './rechazos'

/**
 * La `Idempotency-Key` de cada operación con efecto (regla 91.1.4). Se reusa en cada reintento hasta que el servidor diga que
 * la hizo o que no la hizo (`RECHAZOS_DEFINITIVOS`); con cualquier otra respuesta (sin red, 5xx, «en proceso», un código que no
 * conocemos) se conserva. Una pantalla que opera sobre varias cosas nombra cada una: la duda sobre una no toca a las demás.
 */
export class ClaveDeOperacion {
  private readonly claves = new Map<string, string>()
  private ultima = ''

  valor(operacion = ''): string {
    this.ultima = operacion
    const clave = this.claves.get(operacion) ?? crypto.randomUUID()
    this.claves.set(operacion, clave)
    return clave
  }

  /** Llamar con el resultado del último envío: sin error (éxito) o con el error traducido. */
  cerrar(error?: ErrorTraducido): void {
    if (!error || desenlace(error) === 'rechazada') this.claves.delete(this.ultima)
  }
}
