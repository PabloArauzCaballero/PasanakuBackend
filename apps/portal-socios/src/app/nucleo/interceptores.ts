import { HttpContext, HttpContextToken, HttpErrorResponse, type HttpInterceptorFn } from '@angular/common/http'
import { inject } from '@angular/core'
import { catchError, switchMap, tap, throwError, timeout, TimeoutError } from 'rxjs'
import { mensajeDeTiempoAgotado, traducir, type ErrorTraducido } from './errores'
import { RefrescoDeSesion } from './refresco-de-sesion'
import { Sesion } from './sesion'

/** Marca el reintento tras un refresco (y las operaciones públicas): un 401 ahí no dispara otro refresco. */
export const YA_REINTENTADA = new HttpContextToken<boolean>(() => false)
/** La clave de idempotencia la decide el formulario al abrirse y viaja igual en cada reintento. */
export const CLAVE_IDEMPOTENCIA = new HttpContextToken<string | null>(() => null)
export const conClave = (clave: string): { context: HttpContext } => ({ context: new HttpContext().set(CLAVE_IDEMPOTENCIA, clave) })
export const publica = (): { context: HttpContext } => ({ context: new HttpContext().set(YA_REINTENTADA, true) })

export const PLAZO_DE_LECTURA_MS = 15_000
export const PLAZO_DE_ESCRITURA_MS = 30_000

function nuevaTraza(): string {
  return crypto.randomUUID().replaceAll('-', '')
}

/** Toda petición lleva su identificador de correlación (regla 98.5): el mismo que muestra el error accionable. */
export const trazaInterceptor: HttpInterceptorFn = (req, next) =>
  next(req.headers.has('x-request-id') ? req : req.clone({ setHeaders: { 'x-request-id': nuevaTraza() } }))

/** Todo error sale traducido: la pantalla nunca ve el mensaje del backend. */
export const erroresInterceptor: HttpInterceptorFn = (req, next) =>
  next(req).pipe(
    catchError((error: unknown) => {
      if (!(error instanceof HttpErrorResponse)) return throwError(() => error)
      const cuerpo = (error.error ?? {}) as { codigo?: string; trazaId?: string; detalle?: Record<string, unknown> }
      const t = traducir(error.status, typeof cuerpo === 'object' ? cuerpo : undefined)
      if (!t.trazaId && error.status !== 0) t.trazaId = req.headers.get('x-request-id') ?? undefined
      return throwError(() => t)
    }),
  )

/** Bearer desde memoria; ante un 401, UN refresco compartido y UN reintento. Si el refresco falla, sesión cerrada. */
export const sesionInterceptor: HttpInterceptorFn = (req, next) => {
  const sesion = inject(Sesion)
  const refresco = inject(RefrescoDeSesion)
  const token = sesion.token()
  return next(token ? req.clone({ setHeaders: { Authorization: `Bearer ${token}` } }) : req).pipe(
    catchError((error: unknown) => {
      if (!(error instanceof HttpErrorResponse) || error.status !== 401 || req.context.get(YA_REINTENTADA)) return throwError(() => error)
      return refresco.refrescar().pipe(
        catchError(() => {
          sesion.terminar()
          return throwError(() => error)
        }),
        tap((nueva) => sesion.abrir(nueva.acceso)),
        switchMap((nueva) => next(req.clone({ setHeaders: { Authorization: `Bearer ${nueva.acceso}` }, context: req.context.set(YA_REINTENTADA, true) }))),
      )
    }),
  )
}

export const idempotenciaInterceptor: HttpInterceptorFn = (req, next) => {
  const clave = req.context.get(CLAVE_IDEMPOTENCIA)
  return next(clave ? req.clone({ setHeaders: { 'Idempotency-Key': clave } }) : req)
}

export const plazoInterceptor: HttpInterceptorFn = (req, next) => {
  const escritura = req.method !== 'GET' && req.method !== 'HEAD'
  return next(req).pipe(
    timeout(escritura ? PLAZO_DE_ESCRITURA_MS : PLAZO_DE_LECTURA_MS),
    catchError((error: unknown) => {
      if (!(error instanceof TimeoutError)) return throwError(() => error)
      const t: ErrorTraducido = { mensaje: mensajeDeTiempoAgotado(escritura), estado: 0, tiempoAgotado: true }
      return throwError(() => t)
    }),
  )
}

/** Orden hacia el servidor (la respuesta vuelve al revés). `errores` va por fuera de `sesion` para que el 401 llegue crudo al refresco. */
export const INTERCEPTORES: HttpInterceptorFn[] = [trazaInterceptor, erroresInterceptor, sesionInterceptor, idempotenciaInterceptor, plazoInterceptor]

