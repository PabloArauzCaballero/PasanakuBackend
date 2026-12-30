import { signal, type WritableSignal } from '@angular/core'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { crearDeclaracion } from './dominio/cu149-liberar-retiros'
import { textosRetiros } from './textos'

const T = textosRetiros.liberacion.sinRelacion

/** La declaración que pide una firma sin documento comparable (CU-145): se hace desde el mismo diálogo. */
export function declaracionDeSinRelacion(error: WritableSignal<string>) {
  const enviarAlServidor = crearDeclaracion()
  const falta = signal(false)
  const enviando = signal(false)
  const hecho = signal('')
  let socioId: string | undefined

  return {
    falta,
    enviando,
    hecho,
    negocio: (id: string | undefined) => (socioId = id),
    olvidarAviso: () => hecho.set(''),
    olvidar(): void {
      socioId = undefined
      falta.set(false)
      hecho.set('')
    },
    declarar(): void {
      const negocio = socioId
      if (!negocio || enviando()) return
      enviando.set(true)
      enviarAlServidor(negocio).subscribe({
        next: () => {
          enviando.set(false)
          if (socioId !== negocio) return
          falta.set(false)
          error.set('')
          hecho.set(T.hecha)
        },
        error: (e: unknown) => {
          enviando.set(false)
          if (socioId === negocio) error.set((e as ErrorTraducido).codigo === 'AP-CU145-17' ? T.parte : T.fallo)
        },
      })
    },
  }
}
