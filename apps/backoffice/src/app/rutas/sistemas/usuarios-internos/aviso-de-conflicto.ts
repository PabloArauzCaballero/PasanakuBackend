import { ChangeDetectionStrategy, Component, computed, input, output } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { Esqueleto } from '@aportaya/ui/esqueleto/esqueleto'
import type { ConflictoDeRol } from '../dominio/excepciones-de-segregacion'

/** El conflicto de segregación del rol elegido, dicho antes de enviar (ADR-095). Presentacional. */
@Component({
  selector: 'ap-aviso-de-conflicto',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, Esqueleto],
  template: `
    @if (cargando()) {
      <ap-esqueleto [lineas]="2" etiqueta="Revisando si el rol choca con otro" />
    } @else if (fallo()) {
      <p role="alert">No se pudo revisar si este rol choca con otro. El servidor lo vuelve a revisar al asignar.</p>
      <ap-boton variante="enlace" (pulsado)="reintentar.emit()">Revisar de nuevo</ap-boton>
    } @else if (pares().length) {
      <ap-alerta tono="aviso" titulo="Este rol choca con lo que la persona ya puede hacer">
        @for (p of pares(); track p.permisoUno + p.permisoOtro) { <span class="par">{{ p.permisoUno }} con {{ p.permisoOtro }}</span> }
        @if (!conflicto()?.admiteExcepcion) { <span class="par">No admite excepción: elegí otro rol o revocá antes el que choca.</span> }
      </ap-alerta>
      @if (conflicto()?.admiteExcepcion) { <ap-boton variante="fantasma" (pulsado)="pedir.emit()">Pedir excepción temporal</ap-boton> }
    }
  `,
  styles: `
    :host { display: grid; gap: var(--s2); justify-items: start; }
    .par { display: block; overflow-wrap: anywhere; }
    p { margin: 0; font: var(--t-cuerpo-chico); color: var(--err-texto); }
  `,
})
export class AvisoDeConflicto {
  readonly conflicto = input<ConflictoDeRol | undefined>()
  readonly cargando = input(false)
  readonly fallo = input(false)
  readonly pedir = output<void>()
  readonly reintentar = output<void>()
  protected readonly pares = computed(() => this.conflicto()?.pares ?? [])
}
