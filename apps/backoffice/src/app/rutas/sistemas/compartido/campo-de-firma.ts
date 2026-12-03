import { ChangeDetectionStrategy, Component, input } from '@angular/core'
import { CampoOTP } from '@aportaya/ui/campo-otp/campo-otp'
import type { FirmaAtada } from '../dominio/firma-atada'
import { LARGO_DEL_CODIGO } from '../dominio/paso-de-seguridad'

/**
 * El campo del código del segundo factor de una firma atada (step-up v2, B-59): el `ap-campo-otp` con su etiqueta
 * accesible y su error vinculado, deshabilitado mientras se envía o mientras hay una evidencia que se va a reusar,
 * y la ayuda que dice a qué queda atada la firma. El estado vive en `FirmaAtada`; esto solo lo pinta.
 */
@Component({
  selector: 'ap-campo-de-firma',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [CampoOTP],
  template: `
    <span class="rotulo" aria-hidden="true">{{ rotulo() }}</span>
    <fieldset class="bloque" [disabled]="deshabilitado() || firma().conEvidencia()">
      <ap-campo-otp [etiqueta]="etiqueta()" [largo]="largo" [valor]="firma().codigo()" (valorChange)="firma().escribir($event)" [error]="firma().error() || undefined" />
    </fieldset>
    <p class="ayuda">{{ ayuda() }}</p>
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
  readonly etiqueta = input.required<string>()
  readonly ayuda = input.required<string>()
  readonly deshabilitado = input(false)
  /** Rótulo visible (la etiqueta accesible del campo es `etiqueta`; este se oculta al lector para no repetirla). */
  readonly rotulo = input('Confirmá con tu segundo factor')
  protected readonly largo = LARGO_DEL_CODIGO
}
