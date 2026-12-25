import { computed, effect, inject, signal, type WritableSignal } from '@angular/core'
import { ServicioBorrador } from '../../../nucleo/borrador'
import { Sesion } from '../../../nucleo/sesion'

type Valores = Record<string, string>

/**
 * Lo escrito en un formulario sobrevive a cerrarlo o a perder la sesión, en este navegador. La clave lleva a la persona: otra
 * que entre en la misma computadora no lo recupera. Si el navegador no deja guardar, el formulario sigue y avisa al cerrar.
 */
export function crearBorrador(tema: () => string, campos: Record<string, WritableSignal<string>>) {
  const servicio = inject(ServicioBorrador)
  const persona = inject(Sesion).sujeto
  const clave = (): string | null => (persona() ? `contabilidad:${tema()}:${persona()}` : null)
  const listo = signal(false)
  const recuperado = signal(false)
  /** Lo último que quedó escrito en el navegador. */
  const guardado = signal('')
  const valores = computed<Valores>(() => Object.fromEntries(Object.entries(campos).map(([k, s]) => [k, s()])))
  const vacio = (v: Valores) => Object.values(v).every((x) => x.trim() === '')
  /** De a una y en orden: borrar al terminar no puede llegar antes que un guardado previo. */
  let cola: Promise<void> = Promise.resolve()
  const despues = (accion: () => Promise<void>): Promise<void> => (cola = cola.then(accion).catch(() => undefined))

  const borrar = (): Promise<void> => {
    const k = clave()
    return despues(async () => {
      if (k) await servicio.borrar(k)
      guardado.set('')
    })
  }

  effect(() => {
    const v = valores()
    const k = clave()
    if (!listo() || !k) return
    if (vacio(v)) {
      recuperado.set(false)
      void borrar()
    } else {
      void despues(async () => {
        await servicio.guardar(k, v)
        guardado.set(JSON.stringify(v))
      })
    }
  })

  return {
    recuperado: recuperado.asReadonly(),
    /** Cierto cuando lo que se ve ya está guardado: cerrar no pierde nada. */
    aSalvo: computed(() => guardado() === JSON.stringify(valores())),
    async recuperar(): Promise<void> {
      const k = clave()
      const previo = k ? await servicio.leer<Valores>(k).catch(() => undefined) : undefined
      // Lo que se alcanzó a escribir mientras se leía manda sobre lo viejo.
      if (previo && vacio(valores())) {
        for (const [nombre, campo] of Object.entries(campos)) campo.set(typeof previo[nombre] === 'string' ? previo[nombre] : '')
        recuperado.set(true)
      }
      listo.set(true)
    },
    vaciar(): void {
      for (const campo of Object.values(campos)) campo.set('')
    },
    /** El servidor ya lo tiene. */
    async terminar(): Promise<void> {
      listo.set(false)
      await borrar()
    },
  }
}
