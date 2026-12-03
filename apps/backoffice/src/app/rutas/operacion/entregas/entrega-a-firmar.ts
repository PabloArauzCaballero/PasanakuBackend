import { ChangeDetectionStrategy, Component, computed, input, output } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { Monto } from '@aportaya/ui/monto/monto'
import type { ConsultaDeEntrega } from './dominio/consulta-de-entrega'
import { textosEntregas } from './textos'

/**
 * B-59 · lo que se va a firmar, leído del servidor: los cuatro estados de la consulta de la entrega (cargando, hallada,
 * no está / no disponible, error con reintento) y, hallada, el neto al que queda atada la firma. Si el servidor dice que
 * este paso no corresponde ahora (`puedoAutorizar`/`puedoEmitir` en falso) se avisa sin bloquear: el servidor decide.
 */
@Component({
  selector: 'ap-entrega-a-firmar',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, Monto],
  template: `
    @switch (consulta().estado()) {
      @case ('cargando') { <p class="nota" role="status">{{ f.cargando }}</p> }
      @case ('noEsta') { <ap-alerta tono="aviso">{{ f.noEsta }}</ap-alerta> }
      @case ('noDisponible') { <ap-alerta tono="aviso">{{ f.noDisponible }}</ap-alerta> }
      @case ('error') { <ap-alerta tono="error">{{ f.error }}</ap-alerta><div><ap-boton variante="secundario" (pulsado)="reintentar.emit()">{{ f.reintentar }}</ap-boton></div> }
      @case ('hallada') {
        @if (consulta().vista(); as v) {
          <p class="fila"><span>{{ f.neto }}</span> <ap-monto [monto]="v.neto.monto" [moneda]="v.neto.moneda" [etiqueta]="f.neto" /></p>
          @if (consulta().netoAnterior(); as antes) { <ap-alerta tono="aviso">{{ f.netoCambio }} <ap-monto [monto]="antes.monto" [moneda]="antes.moneda" [etiqueta]="f.netoAnteriorEtiqueta" />.</ap-alerta> }
          @if (!corresponde()) { <ap-alerta tono="aviso">{{ f.servidorNoOfrece }}</ap-alerta> }
        }
      }
    }
  `,
  styles: `
    :host { display: grid; gap: var(--s2); min-width: 0; }
    .nota { margin: 0; color: var(--text-2); font: var(--t-cuerpo-chico); }
    .fila { display: flex; flex-wrap: wrap; align-items: center; gap: var(--s2); margin: 0; color: var(--text-2); }
  `,
})
export class EntregaAFirmar {
  protected readonly f = textosEntregas.firma
  readonly consulta = input.required<ConsultaDeEntrega>()
  readonly paso = input.required<'autorizar' | 'emitir'>()
  readonly reintentar = output<void>()
  protected readonly corresponde = computed(() => {
    const v = this.consulta().vista()
    return !v || (this.paso() === 'autorizar' ? v.puedoAutorizar : v.puedoEmitir)
  })
}
