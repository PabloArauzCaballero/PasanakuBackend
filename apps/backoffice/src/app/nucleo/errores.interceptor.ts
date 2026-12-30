import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http'
import { catchError, from, switchMap, throwError } from 'rxjs'
import { mensajeDe, type ErrorTraducido } from './errores'

/**
 * Todo error sale de acá ya traducido: la pantalla nunca ve el mensaje del backend ni
 * el código crudo. Un error de red (estado 0) no llegó al backend y no lleva traza.
 *
 * Al bajar un archivo (`responseType: 'blob'`) el error también llega como `Blob`: se lee antes de traducirlo, o la
 * pantalla diría «algo salió mal» en vez de lo que pasó.
 */
export const erroresInterceptor: HttpInterceptorFn = (req, next) =>
  next(req).pipe(
    catchError((error: unknown) => {
      if (!(error instanceof HttpErrorResponse)) return throwError(() => error)
      const traducir = (cuerpo: Cuerpo): ErrorTraducido => ({
        mensaje: mensajeDe(cuerpo.codigo, error.status, cuerpo.detalle ?? undefined),
        codigo: cuerpo.codigo,
        ...(typeof cuerpo.detalle?.['razon'] === 'string' ? { razon: cuerpo.detalle['razon'] } : {}),
        ...(typeof cuerpo.detalle?.['posicion'] === 'number' ? { posicion: cuerpo.detalle['posicion'] } : {}),
        ...(typeof cuerpo.detalle?.['socioId'] === 'string' ? { socioId: cuerpo.detalle['socioId'] } : {}),
        estado: error.status,
        sinConexion: error.status === 0,
        trazaId: error.status === 0 ? undefined : cuerpo.trazaId ?? req.headers.get('x-request-id') ?? undefined,
      })
      if (error.error instanceof Blob) return from(leerCuerpo(error.error)).pipe(switchMap((c) => throwError(() => traducir(c))))
      return throwError(() => traducir((error.error ?? {}) as Cuerpo))
    }),
  )

type Cuerpo = Partial<{ codigo: string; trazaId: string; detalle: Record<string, unknown> | null }>

async function leerCuerpo(archivo: Blob): Promise<Cuerpo> {
  try {
    return ((JSON.parse(await archivo.text()) as Cuerpo | null) ?? {})
  } catch {
    return {}
  }
}
