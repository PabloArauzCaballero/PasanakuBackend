import { signal } from '@angular/core'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { crearAprobarVersionDeParametro, crearRechazarVersionDeParametro, type VersionDeParametro } from '../dominio/cu132-parametros'
import { motivoValido } from './flujo-de-cuatro-ojos'
import type { TextosCuatroOjos } from './textos-cuatro-ojos'

type Textos = TextosCuatroOjos & { aprobada: string }

/**
 * L10 · El segundo acto del cuatro ojos: aprobar o rechazar con motivo. Quien propuso no ve un botón que el servidor
 * le va a negar: se le explica antes de llamar. Igual el servidor decide (AP-CU132-03), y ese error se traduce al
 * mismo mensaje claro. Se crea en un contexto de inyección (lo usa el constructor de la pantalla).
 */
export function crearRevisionDePropuestas(t: Textos, yo: () => string | null, alResolver: (aviso: string, v: VersionDeParametro) => void) {
  const aprobarVersion = crearAprobarVersionDeParametro()
  const rechazarVersion = crearRechazarVersionDeParametro()
  const enviando = signal(false)
  const enAprobacion = signal<VersionDeParametro | null>(null)
  const confirmandoAprobacion = signal(false)
  const enRechazo = signal<VersionDeParametro | null>(null)
  const dialogoDeRechazo = signal(false)
  const errorDeMotivo = signal('')
  const errorDeRechazo = signal('')
  // Por código de parámetro: el error queda junto a la propuesta que lo causó.
  const errores = signal<Record<string, string | undefined>>({})

  const esMia = (v: VersionDeParametro): boolean => yo() !== null && v.propuestoPor === yo()
  const mensajeDe = (e: ErrorTraducido): string => (e.codigo === 'AP-CU132-03' ? t.mismaPersona : e.mensaje)
  const fijarError = (codigo: string, mensaje: string | undefined) => errores.update((actual) => ({ ...actual, [codigo]: mensaje }))

  function bloquearSiEsMia(v: VersionDeParametro): boolean {
    if (!esMia(v)) return false
    fijarError(v.codigo, t.mismaPersona)
    return true
  }

  return {
    enviando, enAprobacion, confirmandoAprobacion, enRechazo, dialogoDeRechazo, errorDeMotivo, errorDeRechazo, errores, esMia,

    pedirAprobacion(v: VersionDeParametro): void {
      if (bloquearSiEsMia(v)) return
      fijarError(v.codigo, undefined)
      enAprobacion.set(v)
      confirmandoAprobacion.set(true)
    },

    pedirRechazo(v: VersionDeParametro): void {
      if (bloquearSiEsMia(v)) return
      fijarError(v.codigo, undefined)
      errorDeMotivo.set('')
      errorDeRechazo.set('')
      enRechazo.set(v)
      dialogoDeRechazo.set(true)
    },

    cancelar(): void {
      enAprobacion.set(null)
      enRechazo.set(null)
    },

    aprobar(v: VersionDeParametro): void {
      if (enviando()) return
      enviando.set(true)
      aprobarVersion(v.id).subscribe({
        next: () => {
          enviando.set(false)
          confirmandoAprobacion.set(false)
          enAprobacion.set(null)
          alResolver(t.aprobada, v)
        },
        error: (e: ErrorTraducido) => {
          enviando.set(false)
          confirmandoAprobacion.set(false)
          enAprobacion.set(null)
          fijarError(v.codigo, mensajeDe(e))
        },
      })
    },

    rechazar(v: VersionDeParametro, motivo: string): void {
      if (enviando()) return
      errorDeRechazo.set('')
      if (!motivoValido(motivo)) {
        errorDeMotivo.set(t.rechazoDialogo.corto)
        return
      }
      errorDeMotivo.set('')
      enviando.set(true)
      rechazarVersion(v.id, motivo.trim()).subscribe({
        next: () => {
          enviando.set(false)
          dialogoDeRechazo.set(false)
          enRechazo.set(null)
          alResolver(t.rechazoDialogo.hecho, v)
        },
        error: (e: ErrorTraducido) => {
          enviando.set(false)
          // El motivo mal formado se marca en su campo; la red caída deja el diálogo abierto con lo escrito.
          if (e.codigo === 'AP-CU132-07' || e.estado === 400) errorDeMotivo.set(t.rechazoDialogo.corto)
          else if (e.sinConexion || e.tiempoAgotado || !e.codigo) errorDeRechazo.set(t.rechazoDialogo.fallo)
          else {
            dialogoDeRechazo.set(false)
            enRechazo.set(null)
            fijarError(v.codigo, mensajeDe(e))
          }
        },
      })
    },
  }
}

export type RevisionDePropuestas = ReturnType<typeof crearRevisionDePropuestas>
