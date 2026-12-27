import { ChangeDetectionStrategy, Component, computed, inject, input, linkedSignal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { SelectorSegmentado } from '@aportaya/ui/selector-segmentado/selector-segmentado'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import { Sesion } from '../../../nucleo/sesion'
import { CuotasSimuladas } from './cuotas-simuladas'
import { OrdenesSimuladas } from './ordenes-simuladas'
import { textosPagosSimulados } from './textos'

/**
 * «Pagos simulados»: hacer de proveedor de pagos en un ambiente de prueba (cuotas, recargas y retiros). Muestra solo lo
 * que el servidor tiene y el permiso alcanza (`Sesion.simulables`, que llena la guardia de la ruta): donde no hay
 * simulador, la ruta ni siquiera monta esta pantalla.
 */
@Component({
  selector: 'ap-pantalla-de-pagos-simulados',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, CabeceraDePagina, CuotasSimuladas, OrdenesSimuladas, SelectorSegmentado],
  template: `
    <section class="pantalla">
      <ap-cabecera-de-pagina eyebrow="Operación" [titulo]="t.titulo" [descripcion]="t.proposito" />
      <ap-alerta tono="aviso">{{ t.rotulo }}</ap-alerta>
      @if (segmentos().length > 1) { <div><ap-selector-segmentado [etiqueta]="t.queSimular" [segmentos]="segmentos()" [(elegido)]="parte" /></div> }
      @switch (parte()) {
        @case ('cuotas') { <ap-cuotas-simuladas [grupo]="grupo()" /> }
        @case ('recargas') { <ap-ordenes-simuladas clase="recargas" /> }
        @case ('retiros') { <ap-ordenes-simuladas clase="retiros" /> }
      }
    </section>
  `,
  styles: `.pantalla { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s5); min-width: 0; }`,
})
export class PantallaDePagosSimulados {
  constructor() {
    inject(ExplicadorDeVista).fijar(textosPagosSimulados.proposito)
  }
  private readonly sesion = inject(Sesion)
  protected readonly t = textosPagosSimulados
  /** `?grupo=` desde el detalle del grupo: llega preelegido, en cuotas. */
  readonly grupo = input<string>()
  protected readonly segmentos = computed(() => this.sesion.simulables().map((p) => ({ valor: p, texto: textosPagosSimulados.partes[p]! })))
  protected readonly parte = linkedSignal<string, string>({
    source: () => this.segmentos()[0]?.valor ?? '',
    computation: (primera, antes) => (antes && this.segmentos().some((s) => s.valor === antes.value) ? antes.value : primera),
  })
}
