import { signal } from '@angular/core'
import { of, switchMap, tap, type Observable } from 'rxjs'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { esCodigoValido } from './paso-de-seguridad'
import { AtaduraInvalida, pasoDeSeguridadAtado, type AtaduraDeDinero } from './paso-de-seguridad-v2'

/** Un rechazo traducido por la pantalla: va al campo del código o arriba del formulario. */
export type RechazoDeFirma = { mensaje: string; campo?: 'codigo' }
/** Qué hace la pantalla con un fallo: `sinConfirmar` (no se sabe si se registró) o `rechazado`, con su aviso general si lo hay. */
export type DesenlaceDelFallo = { tipo: 'sinConfirmar' | 'rechazado'; aviso?: string }

/**
 * El estado de una firma con step-up v2 en una pantalla de dinero (B-59): el código del segundo factor, su error de
 * campo, y la evidencia de un envío que quedó sin respuesta. Lo que cada pantalla repetiría:
 *
 * - sin respuesta del servidor NO se sabe si se registró: la evidencia se conserva y el reintento manda exactamente lo
 *   mismo (misma clave de idempotencia por contenido), sin abrir otro desafío;
 * - un rechazo del servidor consume o invalida la evidencia: se descarta y se borra el código (hace falta uno nuevo);
 * - el código nunca se guarda fuera de esta señal ni se registra.
 *
 * Se construye en contexto de inyección (campo de un componente).
 */
export class FirmaAtada {
  readonly codigo = signal('')
  /** El error que va junto al campo del código (regla 95.3). */
  readonly error = signal('')
  /** Hay una evidencia de un envío sin respuesta: el código ya no se pide (se reusa la evidencia). */
  readonly conEvidencia = signal(false)
  private pendiente: string | null = null
  private readonly obtener = pasoDeSeguridadAtado()

  escribir(valor: string): void {
    this.codigo.set(valor)
    this.error.set('')
  }

  /** `true` si se puede firmar: hay evidencia pendiente o un código de 6 dígitos. Si no, deja `requerido` en el campo. */
  validar(requerido: string): boolean {
    this.error.set(this.pendiente || esCodigoValido(this.codigo()) ? '' : requerido)
    return !this.error()
  }

  /** Obtiene la evidencia atada (o reusa la pendiente) y con ella ejecuta la operación. */
  firmar<T>(atadura: AtaduraDeDinero, operacion: (evidenciaMfa: string) => Observable<T>): Observable<T> {
    const evidencia$ = this.pendiente ? of(this.pendiente) : this.obtener(atadura, this.codigo())
    return evidencia$.pipe(
      tap((e) => (this.pendiente = e)),
      switchMap(operacion),
    )
  }

  /** La operación quedó registrada: la evidencia se gastó. */
  confirmada(): void {
    this.descartar()
  }

  /** Sin respuesta: se conserva la evidencia (si se llegó a obtener) para reintentar lo mismo. */
  sinRespuesta(): void {
    this.conEvidencia.set(this.pendiente !== null)
  }

  /** El servidor rechazó: evidencia y código descartados; `mensajeDelCodigo`, si el rechazo es del segundo factor. */
  rechazada(mensajeDelCodigo?: string): void {
    this.descartar()
    this.codigo.set('')
    this.error.set(mensajeDelCodigo ?? '')
  }

  /**
   * Clasifica un fallo del envío. Sin respuesta (red, tiempo agotado, 5xx) NO es «no pasó»: se conserva la evidencia.
   * Un rechazo del servidor descarta evidencia y código; si es del segundo factor, su mensaje queda en el campo.
   * Una atadura fuera de contrato (rechazada antes de la red) es un rechazo con `ataduraLocal` como aviso.
   */
  fallo(e: unknown, traducir: (e: ErrorTraducido) => RechazoDeFirma, ataduraLocal: string): DesenlaceDelFallo {
    if (e instanceof AtaduraInvalida) return { tipo: 'rechazado', aviso: ataduraLocal }
    const t = e as ErrorTraducido
    const estado = t.estado ?? 0
    if (t.sinConexion || t.tiempoAgotado || estado === 0 || estado >= 500) {
      this.sinRespuesta()
      return { tipo: 'sinConfirmar' }
    }
    const r = traducir(t)
    this.rechazada(r.campo === 'codigo' ? r.mensaje : undefined)
    return r.campo === 'codigo' ? { tipo: 'rechazado' } : { tipo: 'rechazado', aviso: r.mensaje }
  }

  /** Empezar de cero (otra operación). */
  limpiar(): void {
    this.rechazada()
  }

  private descartar(): void {
    this.pendiente = null
    this.conEvidencia.set(false)
  }
}
