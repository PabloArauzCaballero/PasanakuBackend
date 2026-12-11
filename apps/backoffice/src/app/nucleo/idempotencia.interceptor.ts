import { HttpContext, HttpContextToken, HttpErrorResponse, HttpInterceptorFn, HttpResponse } from '@angular/common/http'
import { tap } from 'rxjs'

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
 * ante una respuesta definitiva (2xx o 4xx) o al cerrar la sesión (otro operador no hereda claves ajenas).
 */

/** Exclusión explícita: la escritura NO lleva clave (p. ej. un endpoint que el contrato no declara idempotente). */
export const SIN_CLAVE_DE_IDEMPOTENCIA = new HttpContextToken<boolean>(() => false)

const ESCRITURAS = new Set(['POST', 'PUT', 'PATCH', 'DELETE'])

type Intento = { clave: string }
const intentos = new Map<string, Intento>()

/** Olvida todo lo recordado: al cerrar la sesión y en las pruebas. */
export function olvidarIntentos(): void {
  intentos.clear()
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

/** ¿La respuesta cierra el intento? Un rechazo del servidor (4xx) es definitivo; no saber qué pasó (0, 5xx, 408, 425, 429) no lo es. */
function esDefinitiva(estado: number): boolean {
  return estado >= 400 && estado < 500 && ![408, 425, 429].includes(estado)
}

export const idempotenciaInterceptor: HttpInterceptorFn = (req, next) => {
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
    return next(req.clone({ setHeaders: { 'Idempotency-Key': intento.clave } })).pipe(
      tap({
        next: (evento) => {
          if (evento instanceof HttpResponse) intentos.delete(huella)
        },
        error: (error: unknown) => {
          // El interceptor de errores corre más adentro y entrega el error ya traducido (`estado`); sin él, el HttpErrorResponse crudo.
          const estado = error instanceof HttpErrorResponse ? error.status : ((error as { estado?: number } | null)?.estado ?? 0)
          if (esDefinitiva(estado)) intentos.delete(huella)
        },
      }),
    )
  }
  return next(explicita ? req.clone({ setHeaders: { 'Idempotency-Key': explicita } }) : req)
}
