import { computed, effect, inject, Injectable, signal, untracked, type WritableSignal } from '@angular/core'
import { Sesion } from '../../../nucleo/sesion'

type Valores = Readonly<Record<string, string>>

/**
 * Lo escrito y no enviado, sólo en la memoria de esta pestaña: nada del proveedor queda guardado en el navegador. Se pierde al
 * recargar o cerrar la pestaña, y se borra entero al cerrar la sesión o si entra otra persona.
 */
@Injectable({ providedIn: 'root' })
export class BorradoresEnMemoria {
  private persona: string | null = null
  private readonly borradores = new Map<string, Valores>()

  constructor() {
    const sujeto = inject(Sesion).sujeto
    effect(() => {
      if (sujeto() === null) this.borradores.clear()
    })
  }

  de(persona: string): Map<string, Valores> {
    if (persona !== this.persona) this.borradores.clear()
    this.persona = persona
    return this.borradores
  }
}

/** Lo escrito en un formulario sobrevive a cerrarlo. Se llama al crear el componente; `recuperar`, con sus entradas ya puestas. */
export function crearBorrador(tema: () => string, campos: Record<string, WritableSignal<string>>) {
  const memoria = inject(BorradoresEnMemoria)
  const persona = inject(Sesion).sujeto
  const activo = signal(false)
  const recuperado = signal(false)
  const valores = computed<Valores>(() => Object.fromEntries(Object.entries(campos).map(([k, s]) => [k, s()])))
  const vacio = (v: Valores) => Object.values(v).every((x) => x.trim() === '')

  effect(() => {
    const v = valores()
    const quien = persona()
    if (!activo() || !quien) return
    const clave = untracked(tema)
    if (vacio(v)) {
      recuperado.set(false)
      memoria.de(quien).delete(clave)
    } else memoria.de(quien).set(clave, v)
  })

  return {
    recuperado: recuperado.asReadonly(),
    /** Cierto si cerrar el formulario no pierde lo escrito. */
    aSalvo: computed(() => activo() && persona() !== null),
    recuperar(): void {
      const quien = persona()
      const previo = quien ? memoria.de(quien).get(tema()) : undefined
      if (previo) for (const [nombre, campo] of Object.entries(campos)) campo.set(previo[nombre] ?? '')
      recuperado.set(!!previo)
      activo.set(true)
    },
    vaciar(): void {
      for (const campo of Object.values(campos)) campo.set('')
    },
    /** El servidor ya lo tiene. */
    terminar(): void {
      activo.set(false)
      const quien = persona()
      if (quien) memoria.de(quien).delete(tema())
    },
  }
}
