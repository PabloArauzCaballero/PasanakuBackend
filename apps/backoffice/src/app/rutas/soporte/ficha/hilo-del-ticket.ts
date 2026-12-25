import { ChangeDetectionStrategy, Component, ElementRef, effect, inject, input, output, untracked, viewChild } from '@angular/core'
import { Boton } from '@aportaya/ui/boton/boton'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import type { Mensaje } from '../dominio/cu161-tickets'
import { textosDeSoporte } from '../textos'

/**
 * CU-161 · Lo que se dijeron la persona y soporte. `role="log"`: un mensaje nuevo se anuncia sin mover el foco (WCAG 4.1.3).
 * Baja sola al final solo si el operador ya estaba al final: si está leyendo más arriba, no se le mueve la lectura.
 */
@Component({
  selector: 'ap-hilo-del-ticket',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Boton, Fecha],
  template: `
    @if (hayAnteriores()) { <ap-boton variante="fantasma" tamano="sm" [cargando]="cargandoAnteriores()" (pulsado)="anteriores.emit()">{{ t.anteriores }}</ap-boton> }
    <div #caja class="caja" role="log" [attr.aria-label]="t.conversacion" tabindex="0">
      <ol>
        @for (m of mensajes(); track m.mensajeId) {
          <li [class.soporte]="m.lado === 'SOPORTE'">
            <p class="autor">{{ m.lado === 'SOPORTE' ? (m.esMio ? 'Vos' : t.soporte) : t.persona }} · <ap-fecha [iso]="m.enviadoEn" /></p>
            @if (m.texto) { <p class="texto">{{ m.texto }}</p> }
            @if (m.adjunto; as a) { <ap-boton tamano="sm" icono="imagen" (pulsado)="verFoto.emit(a.adjuntoId)">{{ t.verFoto }}</ap-boton> }
          </li>
        }
      </ol>
    </div>
  `,
  styles: `
    :host { display: grid; gap: var(--s3); min-width: 0; }
    .caja { max-height: 60vh; overflow-y: auto; border-radius: var(--r-md); }
    .caja:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
    ol { display: grid; gap: var(--s3); margin: 0; padding: 0; list-style: none; }
    li { justify-self: start; max-width: 85%; padding: var(--s3); border: var(--borde-fino) solid var(--border); border-radius: var(--r-md); background: var(--surface-2); }
    li.soporte { justify-self: end; background: var(--brand-bg); }
    p { margin: 0; }
    .autor { color: var(--text-2); font: var(--t-cuerpo-chico); }
    li.soporte .autor { color: var(--brand-ink); }
    .texto { white-space: pre-wrap; overflow-wrap: anywhere; color: var(--text); }
    li.soporte .texto { color: var(--brand-ink); }
  `,
})
export class HiloDelTicket {
  protected readonly t = textosDeSoporte.ficha
  readonly mensajes = input.required<readonly Mensaje[]>()
  readonly hayAnteriores = input(false)
  readonly cargandoAnteriores = input(false)
  readonly anteriores = output<void>()
  readonly verFoto = output<string>()
  private readonly caja = viewChild.required<ElementRef<HTMLElement>>('caja')
  private readonly raiz = inject<ElementRef<HTMLElement>>(ElementRef)

  constructor() {
    let ultima = 0
    effect(() => {
      const nueva = this.mensajes().at(-1)?.secuencia ?? 0
      if (nueva === ultima) return
      const primera = ultima === 0
      ultima = nueva
      untracked(() => {
        const c = this.caja().nativeElement
        const alFinal = c.scrollHeight - c.scrollTop - c.clientHeight < 80
        if (primera || alFinal) requestAnimationFrame(() => this.raiz.nativeElement.isConnected && (c.scrollTop = c.scrollHeight))
      })
    })
  }
}
