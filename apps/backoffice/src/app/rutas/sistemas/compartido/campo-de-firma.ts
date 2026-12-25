import { ChangeDetectionStrategy, Component, computed, input, output } from '@angular/core'
import { Boton } from '@aportaya/ui/boton/boton'
import { CampoOTP } from '@aportaya/ui/campo-otp/campo-otp'
import type { FirmaAtada } from '../dominio/firma-atada'
import { LARGO_DEL_CODIGO } from '../dominio/paso-de-seguridad'

/**
 * El campo del código del segundo factor de una firma atada (step-up v2, B-59): el `ap-campo-otp` con su etiqueta
 * accesible y su error vinculado, deshabilitado mientras se envía o mientras hay una evidencia que se va a reusar.
 * The label and help say where the code comes from (`FirmaAtada.origen`): neutral until it is requested, then the
 * authenticator app or the message identity just sent. `pedir` asks the screen to request it (the screen knows what is
 * signed and validates it first); with a message factor the same button resends it. The state lives in `FirmaAtada`.
 */
@Component({
  selector: 'ap-campo-de-firma',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Boton, CampoOTP],
  template: `
    <span class="rotulo" aria-hidden="true">{{ rotulo() }}</span>
    <fieldset class="bloque" [disabled]="deshabilitado() || firma().conEvidencia()">
      <ap-campo-otp [etiqueta]="firma().origen().etiqueta" [largo]="largo" [valor]="firma().codigo()" (valorChange)="firma().escribir($event)" [error]="firma().error() || undefined" />
    </fieldset>
    <p class="ayuda" data-testid="origen-del-codigo">{{ firma().origen().ayuda }} {{ ayuda() }}</p>
    @if (pedible()) {
      <span><ap-boton variante="enlace" [cargando]="firma().pidiendo()" [deshabilitado]="firma().pidiendo() || deshabilitado()" (pulsado)="pedir.emit()">{{ firma().factor() ? 'Mandarme otro código' : 'Pedir el código' }}</ap-boton></span>
    }
  `,
  styles: `
    :host { display: grid; gap: var(--s1); }
    .rotulo { font-weight: 600; color: var(--text-2); }
    .bloque { margin: 0; min-width: 0; padding: 0; border: 0; }
    .ayuda { margin: 0; font: var(--t-ayuda); color: var(--text-3); }
  `,
})
export class CampoDeFirma {
  readonly firma = input.required<FirmaAtada>()
  /** What the signature is bound to, appended to the origin help (e.g. «La firma queda atada a esta cuenta»). */
  readonly ayuda = input('')
  readonly deshabilitado = input(false)
  /** Rótulo visible (la etiqueta accesible del campo es la del origen; este se oculta al lector para no repetirla). */
  readonly rotulo = input('Confirmá con tu segundo factor')
  /** The person asks for the code (first time, or again with a message factor). */
  readonly pedir = output<void>()
  protected readonly largo = LARGO_DEL_CODIGO
  /** Before a challenge exists anyone can request it; afterwards only a message code is resent. Never with pending evidence. */
  protected readonly pedible = computed(() => !this.firma().conEvidencia() && (this.firma().factor() === null || this.firma().reenviable()))
}
