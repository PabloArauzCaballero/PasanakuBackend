import { ChangeDetectionStrategy, Component, computed, inject, input } from '@angular/core'
import { RouterLink } from '@angular/router'
import { Sesion } from './sesion'

/**
 * El acceso directo de una operación a su asiento (CU-192), para la fila o la ficha de cualquier sección. Lleva a la ficha
 * contable, que muestra el asiento o dice por qué no lo tiene: quien lo pone no necesita saber si existe. Solo se dibuja si la
 * sesión puede abrir esa pantalla, con la misma condición que la guardia de `/contabilidad/operaciones`.
 */
@Component({
  selector: 'ap-enlace-al-libro',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterLink],
  template: `@if (puede()) { <a [routerLink]="['/contabilidad/operaciones', clase(), operacionId()]" [attr.aria-label]="'Ver en el libro de asientos: ' + operacionId()">Ver asiento</a> }`,
  styles: `
    a { display: inline-flex; align-items: center; min-height: var(--area-tactil); color: var(--brand-texto); font-weight: 600; white-space: nowrap; text-underline-offset: var(--borde-desfase); }
    a:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); border-radius: var(--r-sm); }
  `,
})
export class EnlaceAlLibro {
  /** Con qué identificador se nombra la operación (`ClaseDeOperacion` de nucleo-financiero.yaml). */
  readonly clase = input.required<'RECARGA' | 'RETIRO' | 'COMPRA' | 'APORTE' | 'ENTREGA' | 'TRANSFERENCIA' | 'INVERSION' | 'RESCATE' | 'MOVIMIENTO'>()
  readonly operacionId = input.required<string>()
  private readonly sesion = inject(Sesion)
  protected readonly puede = computed(() => this.sesion.puede('ver:contabilidad') && (this.sesion.puede('AUDITORIA_LEER') || this.sesion.puede('CONTABILIDAD')))
}
