import { ChangeDetectionStrategy, Component, computed, input, model, output } from '@angular/core'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { Boton } from '@aportaya/ui/boton/boton'

/** Largo máximo de un mensaje de texto (contrato `EntradaMensaje.texto`). */
export const LARGO_DE_MENSAJE = 4000

/**
 * Barra para escribir y enviar (CU-152). El borrador es un `model`: lo guarda el contenedor, así
 * un fallo de envío no borra lo escrito (regla 95.3.3) y el error queda pegado al campo (95.3.1).
 * El botón se bloquea mientras se envía: no hay doble envío (95.3.4).
 */
@Component({
  selector: 'ap-chat-barra-de-composicion',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AreaDeTexto, Boton],
  template: `
    @if (motivoBloqueo(); as motivo) {
      <p class="bloqueada" role="note">{{ motivo }}</p>
    } @else {
      <form class="barra" (submit)="$event.preventDefault(); enviarSiSePuede()">
        <ap-area-de-texto class="campo" etiqueta="Mensaje" [(valor)]="borrador" [maximo]="largo" [error]="error()" [deshabilitado]="enviando()" ayuda="Enter agrega una línea; enviá con el botón." />
        <ap-boton class="enviar" tipo="submit" variante="primario" icono="enviar" [cargando]="enviando()" [deshabilitado]="vacio()">Enviar</ap-boton>
      </form>
    }
  `,
  styles: `
    :host { display: block; }
    .barra { display: flex; align-items: flex-end; gap: var(--s2); margin: 0; }
    .campo { flex: 1; min-width: 0; }
    .enviar { flex: none; margin-bottom: var(--s5); }
    .bloqueada { margin: 0; padding: var(--s3); border: var(--borde-fino) dashed var(--border); border-radius: var(--r-md); font: var(--t-cuerpo-chico); color: var(--text-2); }
  `,
})
export class BarraDeComposicion {
  protected readonly largo = LARGO_DE_MENSAJE

  readonly borrador = model('')
  readonly enviando = input(false)
  readonly error = input<string>()
  /** Si viene, la conversación no admite mensajes y se dice por qué, en lugar del campo. */
  readonly motivoBloqueo = input<string | null>(null)
  readonly enviar = output<string>()

  protected readonly vacio = computed(() => this.borrador().trim().length === 0)

  protected enviarSiSePuede(): void {
    if (this.vacio() || this.enviando()) return
    this.enviar.emit(this.borrador().trim())
  }
}
