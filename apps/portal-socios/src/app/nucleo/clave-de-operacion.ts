import { sinConfirmar, type ErrorTraducido } from './errores'

/**
 * La `Idempotency-Key` de UNA operación con efecto (regla 91.1.4): se genera al abrir el formulario y se reusa en cada
 * reintento mientras no sepamos si llegó (sin red, plazo, 5xx). Una respuesta definitiva (éxito o rechazo 4xx) la
 * renueva: el próximo envío es otra operación, y reusarla con otros datos sería `CLAVE_DE_OTRA_OPERACION`.
 */
export class ClaveDeOperacion {
  private actual = crypto.randomUUID()

  valor(): string {
    return this.actual
  }

  /** Llamar con el resultado del envío: sin error (éxito) o con el error traducido. */
  cerrar(error?: ErrorTraducido): void {
    if (!error || !sinConfirmar(error)) this.actual = crypto.randomUUID()
  }
}
