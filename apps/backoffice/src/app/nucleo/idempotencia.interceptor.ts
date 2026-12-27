import { HttpContext, HttpContextToken, HttpErrorResponse, HttpInterceptorFn, HttpResponse, type HttpEvent } from '@angular/common/http'
import { merge, mergeMap, retry, Subject, take, tap, throwError, timer, type Observable } from 'rxjs'
import { esRechazoDefinitivo, SIGUE_EN_PROCESO } from './rechazos-definitivos'

/**
 * La clave viaja por el contexto de la petición: la genera el formulario al abrirse
 * (`claveDeIdempotencia()`) y se reenvía igual en el reintento. Nunca se regenera acá.
 */
export const CLAVE_IDEMPOTENCIA = new HttpContextToken<string | null>(() => null)

/**
 * H12.S1.M3 · la clave la gobierna el CONTENIDO de la operación (método + URL + cuerpo), no cada llamada.
 *
 * Antes cada operación de dinero generaba una clave nueva por intento («nueva por intento»): si la respuesta se perdía
 * (timeout, corte, 5xx) y la persona volvía a pulsar, el reintento salía con OTRA clave y el servidor lo trataba como
 * una operación distinta —cobrar, pagar o cerrar dos veces—. Con esta marca el interceptor reutiliza la misma clave para
 * la misma operación hasta que haya una respuesta DEFINITIVA, y recién entonces la olvida.
 */
export const CLAVE_POR_CONTENIDO = new HttpContextToken<boolean>(() => false)

/**
 * F1.L6.M11 · el identificador del INTENTO DE NEGOCIO (`entregaId`, la fecha de un cierre): cuando la operación lo
 * tiene, la clave se ata a él y no a la huella método+URL+cuerpo. Dos pedidos del mismo intento comparten clave aunque el
 * cuerpo cambie un detalle (p. ej. la glosa o el JWT de step-up, que es de un solo uso y distinto en cada envío).
 */
export const INTENTO_DE_NEGOCIO = new HttpContextToken<string | null>(() => null)

/** Contexto para una operación con efecto cuya clave la gobierna su contenido, o su intento de negocio si se indica. */
export const contextoIdempotente = (intentoDeNegocio?: string): HttpContext =>
  new HttpContext().set(CLAVE_POR_CONTENIDO, true).set(INTENTO_DE_NEGOCIO, intentoDeNegocio ?? null)

/** Se llama UNA vez por formulario, al abrirlo. El contrato la exige con forma UUID. */
export function claveDeIdempotencia(): string {
  return crypto.randomUUID()
}

/**
 * F1.L6.M11 · la clave NO vence por reloj: un intento sin respuesta definitiva (5xx, timeout, corte) conserva su clave todo el
 * tiempo que viva la sesión, porque el servidor decide cuánto la conserva y repetir con otra clave es duplicar. Solo se olvida
 * ante un éxito, ante un rechazo de la lista cerrada (`rechazos-definitivos.ts`) o al cerrar la sesión (otro operador no hereda claves ajenas).
 */

/** Exclusión explícita: la escritura NO lleva clave (p. ej. un endpoint que el contrato no declara idempotente). */
export const SIN_CLAVE_DE_IDEMPOTENCIA = new HttpContextToken<boolean>(() => false)

const ESCRITURAS = new Set(['POST', 'PUT', 'PATCH', 'DELETE'])

type Intento = { clave: string }
const intentos = new Map<string, Intento>()
/**
 * Después de «Salir» no sale nada más a nombre de quien se fue. `olvidados` corta la espera que ya empezó; `epoca` alcanza a la
 * respuesta que llega más tarde: cada pedido anota la suya al empezar y, si cambió, ni reenvía ni toca las claves de quien entró.
 */
const olvidados = new Subject<void>()
let epoca = 0

/** Olvida todo lo recordado: al cerrar la sesión y en las pruebas. */
export function olvidarIntentos(): void {
  intentos.clear()
  epoca++
  olvidados.next()
}

function canonico(valor: unknown): string {
  if (valor === null || typeof valor !== 'object') return JSON.stringify(valor ?? null)
  if (Array.isArray(valor)) return `[${valor.map(canonico).join(',')}]`
  const objeto = valor as Record<string, unknown>
  return `{${Object.keys(objeto)
    .sort()
    .map((k) => `${JSON.stringify(k)}:${canonico(objeto[k])}`)
    .join(',')}}`
}

/** El estado y el código del rechazo, venga crudo de la red o ya traducido por el plazo. Sin respuesta, estado 0. */
function rechazoDe(error: unknown): { estado: number; codigo?: string } {
  if (error instanceof HttpErrorResponse) {
    const codigo = (error.error as { codigo?: unknown } | null)?.codigo
    return { estado: error.status, codigo: typeof codigo === 'string' ? codigo : undefined }
  }
  const traducido = error as { estado?: number; codigo?: string } | null
  return { estado: traducido?.estado ?? 0, codigo: traducido?.codigo }
}

/** Cuánto se espera antes de cada consulta a una operación que sigue en proceso. */
export const ESPERAS_DE_CONSULTA_MS: readonly number[] = [1_000, 2_000, 4_000]

/**
 * «Sigue en proceso» no es un rechazo: se vuelve a mandar lo mismo con la MISMA clave, que en el servidor es preguntar cómo
 * terminó (devuelve la respuesta guardada, no la ejecuta otra vez). Si no alcanza, sale el error y la clave se conserva.
 */
const consultandoSiSigue = (respuesta: Observable<HttpEvent<unknown>>, vigente: () => boolean): Observable<HttpEvent<unknown>> =>
  respuesta.pipe(
    retry({
      count: ESPERAS_DE_CONSULTA_MS.length,
      delay: (error: unknown, intento) => {
        const cortar = () => throwError(() => error)
        if (rechazoDe(error).codigo !== SIGUE_EN_PROCESO || !vigente()) return cortar()
        return merge(timer(ESPERAS_DE_CONSULTA_MS[intento - 1]!), olvidados.pipe(mergeMap(cortar))).pipe(take(1))
      },
    }),
  )

export const idempotenciaInterceptor: HttpInterceptorFn = (req, next) => {
  const mia = epoca
  const vigente = () => mia === epoca
  const explicita = req.context.get(CLAVE_IDEMPOTENCIA)
  // Por omisión TODA escritura de un operador autenticado lleva clave (salvo exclusión explícita o clave ya fijada por el formulario).
  const porOmision = ESCRITURAS.has(req.method) && req.headers.has('Authorization') && !req.context.get(SIN_CLAVE_DE_IDEMPOTENCIA) && !explicita
  if (req.context.get(CLAVE_POR_CONTENIDO) || porOmision) {
    const intentoDeNegocio = req.context.get(INTENTO_DE_NEGOCIO)
    const huella = intentoDeNegocio ? `${req.method} ${req.url} intento:${intentoDeNegocio}` : `${req.method} ${req.urlWithParams} ${canonico(req.body)}`
    let intento = intentos.get(huella)
    if (!intento) {
      intento = { clave: claveDeIdempotencia() }
      intentos.set(huella, intento)
    }
    return consultandoSiSigue(next(req.clone({ setHeaders: { 'Idempotency-Key': intento.clave } })), vigente).pipe(
      tap({
        next: (evento) => {
          if (evento instanceof HttpResponse && vigente()) intentos.delete(huella)
        },
        error: (error: unknown) => {
          const { estado, codigo } = rechazoDe(error)
          if (esRechazoDefinitivo(estado, codigo) && vigente()) intentos.delete(huella)
        },
      }),
    )
  }
  return explicita ? consultandoSiSigue(next(req.clone({ setHeaders: { 'Idempotency-Key': explicita } })), vigente) : next(req)
}
