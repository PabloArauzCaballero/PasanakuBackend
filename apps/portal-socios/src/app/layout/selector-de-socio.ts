import { ChangeDetectionStrategy, Component, inject } from '@angular/core'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { NOMBRE_DE_PLANTILLA } from '../nucleo/roles'
import { SocioActivo } from '../nucleo/socio-activo'

/**
 * El negocio con el que se trabaja y el acceso de la persona en él. Con más de un negocio es un `<select>` nativo con
 * etiqueta (teclado y lector de pantalla gratis); con uno solo, el nombre. El rol va como texto, no solo como color.
 */
@Component({
  selector: 'ap-selector-de-socio',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ChipEstado],
  template: `
    @if (socio.lista().length > 1) {
      <label for="selector-de-socio">Negocio</label>
      <select id="selector-de-socio" [value]="socio.elegidoId() ?? ''" (change)="elegir($event)">
        @for (s of socio.lista(); track s.socioId) { <option [value]="s.socioId">{{ s.razonSocial }}</option> }
      </select>
    } @else if (socio.socio(); as s) {
      <span class="nombre" [title]="s.razonSocial">{{ s.razonSocial }}</span>
    }
    @if (socio.plantilla(); as rol) { <ap-chip-estado tono="info" icono="persona">{{ roles[rol] }}</ap-chip-estado> }
  `,
  styles: `
    :host { display: flex; align-items: center; gap: var(--s2); min-width: 0; }
    label { font: var(--t-cuerpo-chico); color: var(--text-2); }
    select { min-height: var(--area-tactil); min-width: 0; max-width: calc(var(--s7) * 5); padding: 0 var(--s3); border: var(--borde-fino) solid var(--borde-control); border-radius: var(--r-md); background: var(--field); color: var(--text); font: var(--t-cuerpo); }
    select:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
    .nombre { min-width: 0; font: var(--t-cuerpo-fuerte); color: var(--text); white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
    @media (max-width: 40rem) { label, ap-chip-estado { display: none; } }
  `,
})
export class SelectorDeSocio {
  protected readonly socio = inject(SocioActivo)
  protected readonly roles = NOMBRE_DE_PLANTILLA

  protected elegir(evento: Event): void {
    this.socio.elegir((evento.target as HTMLSelectElement).value)
  }
}
