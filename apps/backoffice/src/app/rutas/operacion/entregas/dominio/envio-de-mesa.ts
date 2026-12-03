import { computed, signal } from '@angular/core'
import type { Observable } from 'rxjs'
import type { ErrorTraducido } from '../../../../nucleo/errores'
import type { FirmaAtada } from '../../../sistemas/dominio/firma-atada'
import { AtaduraInvalida, type AtaduraDeDinero } from '../../../sistemas/dominio/paso-de-seguridad-v2'
import { textosEntregas } from '../textos'

export type EstadoDeEnvio = 'inactivo' | 'confirmando' | 'enviando' | 'confirmado' | 'sinConfirmar' | 'rechazado'

/**
 * A qué campo pertenece cada rechazo del contrato. Lo que no tiene campo va como aviso general de la tarjeta, siempre
 * traducido: el mensaje crudo del servidor no llega nunca a la pantalla (regla 95.2.3).
 */
const CAMPO_DE: Readonly<Record<string, string>> = {
  'AP-CU22-03': 'entregaId',
  'AP-CU22-07': 'periodoId',
  'AP-CU28-01': 'entregaId',
  'AP-CU28-02': 'cuentaDestinoId',
  'AP-CU28-04': 'saldoRetenido',
  'AP-CU28-05': 'entregaId',
  'AP-CU28-08': 'cuentaDestinoId',
  'AP-CU22-16': 'entregaId',
  // B-59 · rechazos del segundo factor (step-up v2): al campo del código, que vive en `FirmaAtada`
  'AP-CU22-13': 'codigo',
  'AP-CU22-14': 'codigo',
  'AP-CU28-10': 'codigo',
  'AP-CU28-11': 'codigo',
  'AP-CU04-04': 'codigo',
  'AP-CU04-06': 'codigo',
  'AP-CU04-08': 'codigo',
  // AP-CU04-12 (B3 de REV-15) NO va al código: la culpa es de los datos atados (acto, entrega, neto), no del código.
}

/** El texto que ve la persona para un rechazo: el del catálogo de entregas, o el genérico del estado HTTP ya traducido. */
export function textoDeRechazo(e: ErrorTraducido): string {
  const T = textosEntregas
  if (e.codigo && T.errores[e.codigo]) return T.errores[e.codigo]!
  if (e.estado === 403) return T.comun.sinAcceso
  return e.mensaje
}

/**
 * El ciclo de un envío con efecto, el mismo de la aprobación de retiros: revisar → confirmar → enviando (botón
 * bloqueado) → confirmado | rechazado (con el error en su campo) | sinConfirmar (sin respuesta NO es «no pasó»: se
 * conserva lo escrito y se reintenta con la MISMA clave de idempotencia, que la gobierna el contenido).
 */
export class EnvioDeMesa<R> {
  readonly estado = signal<EstadoDeEnvio>('inactivo')
  readonly resultado = signal<R | null>(null)
  readonly aviso = signal('')
  readonly erroresDelServidor = signal<Readonly<Record<string, string>>>({})
  readonly bloqueado = computed(() => this.estado() === 'enviando')
  readonly dialogoAbierto = computed(() => this.estado() === 'confirmando' || this.estado() === 'enviando')

  /** Pasa a confirmar; el diálogo dice exactamente qué va a pasar. */
  pedirConfirmacion(): void {
    if (!this.bloqueado()) this.estado.set('confirmando')
  }

  cancelar(): void {
    if (!this.bloqueado()) this.estado.set('inactivo')
  }

  /** Doble envío imposible: mientras hay uno en curso, no sale otro. */
  enviar(llamada: () => { subscribe: (o: { next: (r: R) => void; error: (e: ErrorTraducido) => void }) => unknown }, firma?: FirmaAtada): void {
    if (this.bloqueado()) return
    this.estado.set('enviando')
    this.aviso.set('')
    this.erroresDelServidor.set({})
    llamada().subscribe({
      next: (r) => {
        firma?.confirmada()
        this.resultado.set(r)
        this.estado.set('confirmado')
      },
      error: (e) => (firma ? this.alFallarFirmado(e, firma) : this.alFallar(e)),
    })
  }

  /**
   * B-59 · `enviar`, firmando antes con step-up v2 (evidencia atada al acto, la entrega y su neto). Sin respuesta, la
   * evidencia se conserva para reintentar lo mismo; un rechazo la descarta y su error del segundo factor va al código.
   */
  enviarFirmado(firma: FirmaAtada, atadura: AtaduraDeDinero, operacion: (evidenciaMfa: string) => Observable<R>, ataduraLocal: string, alRechazar?: () => void): void {
    this.ataduraLocal = ataduraLocal
    this.alRechazar = alRechazar
    this.enviar(() => firma.firmar(atadura, operacion), firma)
  }

  private ataduraLocal = ''
  /** M1 (REV-15) · lo que hay que releer tras un rechazo del servidor (la entrega y su neto), antes de pedir otra firma. */
  private alRechazar?: () => void

  private alFallarFirmado(e: unknown, firma: FirmaAtada): void {
    if (e instanceof AtaduraInvalida) {
      this.estado.set('rechazado')
      this.aviso.set(this.ataduraLocal)
      return
    }
    this.alFallar(e as ErrorTraducido)
    if (this.estado() === 'sinConfirmar') return firma.sinRespuesta()
    const { codigo, ...resto } = this.erroresDelServidor()
    this.erroresDelServidor.set(resto)
    firma.rechazada(codigo)
    this.alRechazar?.()
  }

  private alFallar(e: ErrorTraducido): void {
    const estado = e.estado ?? 0
    if (e.sinConexion || e.tiempoAgotado || estado === 0 || estado >= 500) {
      this.estado.set('sinConfirmar')
      return
    }
    this.estado.set('rechazado')
    const texto = textoDeRechazo(e)
    const campo = e.codigo ? CAMPO_DE[e.codigo] : undefined
    if (campo) this.erroresDelServidor.set({ [campo]: texto })
    else this.aviso.set(texto)
  }

  /** Al corregir un campo, su error del servidor ya no describe lo escrito. */
  olvidarError(campo: string): void {
    const actuales = this.erroresDelServidor()
    if (!actuales[campo]) return
    this.erroresDelServidor.set(Object.fromEntries(Object.entries(actuales).filter(([clave]) => clave !== campo)))
  }

  reiniciar(): void {
    this.estado.set('inactivo')
    this.resultado.set(null)
    this.aviso.set('')
    this.erroresDelServidor.set({})
  }
}
