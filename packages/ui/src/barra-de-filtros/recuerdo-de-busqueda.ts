import { Injectable } from '@angular/core'

/**
 * Lo que quedó a medio buscar en una pantalla, solo en memoria. En el historial del navegador va una clave al azar, nunca el texto:
 * el historial lo lee cualquier script de la página, sobrevive a «Salir» y el navegador puede escribirlo en disco. Quien cierra la
 * sesión llama a {@link olvidar}, y hasta {@link permitir} no se guarda nada más: ir al ingreso también es salir de la pantalla.
 * Recargar la página también lo borra.
 */
@Injectable({ providedIn: 'root' })
export class RecuerdoDeBusqueda {
  private cerrado = false
  private readonly textos = new Map<string, string>()

  guardar(texto: string): string {
    const clave = crypto.randomUUID()
    if (!this.cerrado) this.textos.set(clave, texto)
    return clave
  }

  /** Lo devuelve una sola vez. */
  tomar(clave: string): string | undefined {
    const texto = this.textos.get(clave)
    this.textos.delete(clave)
    return texto
  }

  olvidar(): void {
    this.cerrado = true
    this.textos.clear()
  }

  permitir(): void {
    this.cerrado = false
  }

  cuantos(): number {
    return this.textos.size
  }
}
