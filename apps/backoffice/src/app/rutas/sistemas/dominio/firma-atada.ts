import { computed, signal } from '@angular/core'
import { of, switchMap, tap, type Observable } from 'rxjs'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { CodigoRecienEnviado, desafioEnCurso, esFactorDeMensaje, origenDelCodigo, type FactorDelDesafio } from './desafio-en-curso'
import { esCodigoValido, LARGO_DEL_CODIGO } from './paso-de-seguridad'
import { AtaduraInvalida, type Atadura } from './paso-de-seguridad-v2'

/** Un rechazo traducido por la pantalla: va al campo del código o arriba del formulario. */
export type RechazoDeFirma = { mensaje: string; campo?: 'codigo' }
/** Qué hace la pantalla con un fallo: `sinConfirmar` (no se sabe si se registró) o `rechazado`, con su aviso general si lo hay. */
export type DesenlaceDelFallo = { tipo: 'sinConfirmar' | 'rechazado'; aviso?: string }

/** Field copy while no challenge is open yet: the server picks the factor when the code is requested. */
export const SIN_PEDIR = {
  etiqueta: `Código de ${LARGO_DEL_CODIGO} dígitos de tu segundo factor`,
  ayuda: 'Si el código te llega por correo o por mensaje, pedilo primero. Si usás una aplicación de autenticación, escribí el que muestra.',
} as const
export const AVISOS_DE_FIRMA = {
  codigoNuevo: 'Te enviamos un código nuevo. Escribilo y confirmá de nuevo.',
  reenviado: 'Ese código no sirve o ya venció. Te enviamos uno nuevo.',
  noSePidio: 'No pudimos pedir el código. Probá de nuevo en un momento.',
} as const

/**
 * The state of a step-up v2 signature on a money screen (B-59): the second-factor code, its field error, and the
 * evidence of a submission left without an answer. Two steps (`DesafioEnCurso`): the challenge opens first (`pedir`,
 * or silently on confirm with TOTP) and the code typed AFTER that is verified with the factor identity picked, so an
 * operator whose code arrives by e-mail (D39) can request it and then verify it.
 *
 * - no answer from the server does NOT mean it was not recorded: the evidence is kept and the retry sends exactly the
 *   same (same content-based idempotency key), without opening another challenge;
 * - a server rejection spends or voids the evidence: it is dropped and the code cleared; with a message factor a new
 *   code is sent right away (the old one died with its challenge);
 * - the code never leaves this signal and is never logged.
 *
 * Build it in an injection context (a component field).
 */
export class FirmaAtada {
  readonly codigo = signal('')
  /** The error shown next to the code field (rule 95.3). */
  readonly error = signal('')
  /** There is evidence from an unanswered submission: no code is asked (the evidence is reused). */
  readonly conEvidencia = signal(false)
  /** The code is being requested (a challenge is opening). */
  readonly pidiendo = signal(false)
  /** Factor of the challenge of this operation; `null` until the code is requested or a confirm reveals it. */
  readonly factor = signal<FactorDelDesafio | null>(null)
  /** Where the code comes from, said in the field before the person types it. */
  readonly origen = computed(() => (this.factor() ? origenDelCodigo(this.factor(), LARGO_DEL_CODIGO) : SIN_PEDIR))
  /** The code arrives as a message: it can be requested again. */
  readonly reenviable = computed(() => esFactorDeMensaje(this.factor()))
  private pendiente: string | null = null
  private ultima: Atadura | null = null
  private readonly desafio = desafioEnCurso()

  escribir(valor: string): void {
    this.codigo.set(valor)
    this.error.set('')
  }

  /** Opens the challenge bound to `atadura`; with a message factor identity sends the code now. `aviso` lands in the field. */
  pedir(atadura: Atadura, aviso = ''): void {
    if (this.pidiendo() || this.pendiente) return
    this.ultima = atadura
    this.codigo.set('')
    // A rejection message stays visible until the new code is on its way.
    if (!aviso) this.error.set('')
    this.pidiendo.set(true)
    this.desafio.abrir(atadura).subscribe({
      next: (f) => {
        this.pidiendo.set(false)
        this.factor.set(f)
        this.error.set(aviso)
      },
      error: () => {
        this.pidiendo.set(false)
        this.error.set(AVISOS_DE_FIRMA.noSePidio)
      },
    })
  }

  /** `true` if it can sign: pending evidence or a 6-digit code. Otherwise leaves `requerido` on the field. */
  validar(requerido: string): boolean {
    this.error.set(this.pendiente || esCodigoValido(this.codigo()) ? '' : requerido)
    return !this.error()
  }

  /** Gets the bound evidence (or reuses the pending one) and runs the operation with it. */
  firmar<T>(atadura: Atadura, operacion: (evidenciaMfa: string) => Observable<T>): Observable<T> {
    this.ultima = atadura
    const evidencia$ = this.pendiente ? of(this.pendiente) : this.desafio.evidencia(atadura, this.codigo())
    return evidencia$.pipe(
      tap((e) => (this.pendiente = e)),
      switchMap(operacion),
    )
  }

  /** The operation was recorded: the evidence is spent. */
  confirmada(): void {
    this.descartar()
  }

  /** No answer: keep the evidence (if it was obtained) to retry the same. */
  sinRespuesta(): void {
    this.conEvidencia.set(this.pendiente !== null)
  }

  /** The server rejected: evidence and code dropped; `mensajeDelCodigo` if the rejection is about the second factor. */
  rechazada(mensajeDelCodigo?: string): void {
    this.descartar()
    this.codigo.set('')
    this.error.set(mensajeDelCodigo ?? '')
  }

  /**
   * Classifies a failed submission. No answer (network, timeout, 5xx) is NOT «did not happen»: the evidence is kept. A
   * server rejection drops evidence and code; if it is about the second factor its message goes to the field and, with
   * a message factor, a new code is sent. A code typed before the message existed was never verified: the new code is
   * on its way. A binding outside the contract (rejected before the network) is a rejection with `ataduraLocal`.
   */
  fallo(e: unknown, traducir: (e: ErrorTraducido) => RechazoDeFirma, ataduraLocal: string): DesenlaceDelFallo {
    if (e instanceof CodigoRecienEnviado) {
      this.factor.set(e.factor)
      this.rechazada(AVISOS_DE_FIRMA.codigoNuevo)
      return { tipo: 'rechazado' }
    }
    if (e instanceof AtaduraInvalida) return { tipo: 'rechazado', aviso: ataduraLocal }
    this.factor.set(this.desafio.factor())
    const t = e as ErrorTraducido
    const estado = t.estado ?? 0
    if (t.sinConexion || t.tiempoAgotado || estado === 0 || estado >= 500) {
      this.sinRespuesta()
      return { tipo: 'sinConfirmar' }
    }
    const r = traducir(t)
    this.rechazada(r.campo === 'codigo' ? r.mensaje : undefined)
    if (r.campo === 'codigo' && this.reenviable() && this.ultima) this.pedir(this.ultima, AVISOS_DE_FIRMA.reenviado)
    return r.campo === 'codigo' ? { tipo: 'rechazado' } : { tipo: 'rechazado', aviso: r.mensaje }
  }

  /** Start over (another operation): forget the challenge too. */
  limpiar(): void {
    this.rechazada()
    this.desafio.descartar()
    this.factor.set(null)
    this.ultima = null
  }

  private descartar(): void {
    this.pendiente = null
    this.conEvidencia.set(false)
  }
}
