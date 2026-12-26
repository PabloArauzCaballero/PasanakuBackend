import { Injectable } from '@angular/core'
import { DefaultUrlSerializer, UrlTree } from '@angular/router'

/**
 * Un `%` suelto después del `#` (un QR mal leído, un enlace cortado) hace fallar al enrutador antes de llegar a la página,
 * y la persona termina en la portada. Lo que va después del `#` no decide la ruta: si está roto, se abre la página sin él.
 */
@Injectable()
export class DireccionesRotas extends DefaultUrlSerializer {
  override parse(url: string): UrlTree {
    try {
      return super.parse(url)
    } catch (error) {
      const corte = url.indexOf('#')
      if (corte === -1) throw error
      return super.parse(url.slice(0, corte))
    }
  }
}
