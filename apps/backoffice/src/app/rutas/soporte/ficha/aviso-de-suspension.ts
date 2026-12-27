import { ChangeDetectionStrategy, Component, input, output } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { textosDeSoporte } from '../textos'

/**
 * La persona pasó por su caso con la cuenta suspendida (CU-134). Quien atiende no sabe por qué, y tampoco se lo decimos: el aviso es
 * el mismo para toda suspensión, porque distinguirla ya sería contar el motivo.
 */
@Component({
  selector: 'ap-aviso-de-suspension',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton],
  template: `
    <ap-alerta tono="aviso" [titulo]="t.titulo">
      {{ t.aviso }} <span class="cita">«{{ t.paraLaPersona }}»</span>
      @if (puedeResponder()) { <ap-boton accion tamano="sm" (pulsado)="usar.emit(t.paraLaPersona)">{{ t.usar }}</ap-boton> }
    </ap-alerta>
  `,
  styles: `.cita { display: block; margin-block: var(--s2); overflow-wrap: anywhere; }`,
})
export class AvisoDeSuspension {
  readonly puedeResponder = input.required<boolean>()
  readonly usar = output<string>()
  protected readonly t = textosDeSoporte.suspendida
}
