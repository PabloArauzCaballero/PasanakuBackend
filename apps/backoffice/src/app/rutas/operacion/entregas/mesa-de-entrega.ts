import { ChangeDetectionStrategy, Component, computed, inject, input, signal } from '@angular/core'
import { Router } from '@angular/router'
import { BarraDePasos } from '@aportaya/ui/barra-de-pasos/barra-de-pasos'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { SelectorSegmentado, type Segmento } from '@aportaya/ui/selector-segmentado/selector-segmentado'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import type { SalidaAutorizacion, SalidaFondeoDelPozo } from './dominio/cu22-cu28-mesa-de-entrega'
import { ES_UUID } from './dominio/cu22-cu28-mesa-de-entrega'
import { PasoAutorizacion } from './paso-autorizacion'
import { PasoFondeo } from './paso-fondeo'
import { PasoOrden } from './paso-orden'
import { textosEntregas } from './textos'

const PASOS = ['fondear', 'autorizar', 'emitir'] as const
type Paso = (typeof PASOS)[number]

/**
 * CU-22 + CU-28 · la mesa de entrega (`/operacion/entregas`). Contenedor: decide el paso y pasa la entrega de uno al
 * siguiente; cada paso es su propio componente con su envío. El estado vive en la URL (`?paso=&entrega=`): quien
 * autoriza es OTRA persona y recibe el enlace directo a su paso con la entrega cargada.
 */
@Component({
  selector: 'ap-mesa-de-entrega',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [BarraDePasos, CabeceraDePagina, PasoAutorizacion, PasoFondeo, PasoOrden, SelectorSegmentado],
  template: `
    <section class="pantalla">
      <ap-cabecera-de-pagina eyebrow="Operación" [titulo]="t.titulo" [descripcion]="t.proposito" />
      <div class="avisos">
        <p>{{ t.porIdentificador }}</p>
        <p>{{ t.cierreAutomatico }}</p>
      </div>
      <div class="tarjeta">
        <ap-selector-segmentado etiqueta="Paso de la mesa" [segmentos]="segmentos" [elegido]="actual()" (elegidoChange)="irA($any($event))" />
        <ap-barra-de-pasos [pasos]="nombres" [actual]="indice()" />
        @switch (actual()) {
          @case ('fondear') { <ap-paso-fondeo (fondeado)="alFondear($event)" /> }
          @case ('autorizar') { <ap-paso-autorizacion [entregaInicial]="entregaElegida()" [fondeo]="fondeo()" (autorizada)="alAutorizar($event)" /> }
          @case ('emitir') { <ap-paso-orden [entregaInicial]="entregaElegida()" [autorizadaPor]="autorizadaPor()" /> }
        }
      </div>
    </section>
  `,
  styles: `
    .pantalla { display: flex; flex-direction: column; gap: var(--s5); min-width: 0; }
    .avisos { display: flex; flex-direction: column; gap: var(--s2); color: var(--text-2); }
    .avisos p { margin: 0; }
    .tarjeta { display: flex; flex-direction: column; gap: var(--s5); min-width: 0; padding: var(--s5); border: var(--borde-fino) solid var(--border); border-radius: var(--r-lg); background: var(--surface); box-shadow: var(--sombra-1); }
    /* A 390 px los tres pasos no entran en una fila: el control se parte en dos filas en vez de desbordar. */
    ap-selector-segmentado { align-self: flex-start; flex-wrap: wrap; }
  `,
})
export class MesaDeEntrega {
  protected readonly t = textosEntregas
  private readonly router = inject(Router)
  /** `?paso=` y `?entrega=` (withComponentInputBinding). Un valor desconocido cae al primer paso; una entrega mal formada se ignora. */
  readonly paso = input<string | undefined>(undefined)
  readonly entrega = input<string | undefined>(undefined)
  protected readonly nombres = [...this.t.pasos]
  protected readonly segmentos: Segmento[] = PASOS.map((valor, i) => ({ valor, texto: `${i + 1} · ${this.t.pasos[i]!.split(' ')[0]}` }))
  protected readonly actual = computed<Paso>(() => (PASOS as readonly string[]).includes(this.paso() ?? '') ? (this.paso() as Paso) : 'fondear')
  protected readonly indice = computed(() => PASOS.indexOf(this.actual()) + 1)
  protected readonly entregaElegida = computed(() => {
    const e = (this.entrega() ?? '').trim()
    return ES_UUID.test(e) ? e.toLowerCase() : null
  })
  protected readonly autorizadaPor = signal<string | null>(null)
  protected readonly fondeo = signal<SalidaFondeoDelPozo | null>(null)

  constructor() {
    inject(ExplicadorDeVista).fijar(this.t.proposito)
  }

  protected irA(paso: Paso, entrega: string | null = this.entregaElegida()): void {
    void this.router.navigate([], { queryParams: { paso, entrega: entrega ?? undefined }, queryParamsHandling: '' })
  }

  protected alFondear(r: SalidaFondeoDelPozo): void {
    this.fondeo.set(r)
    this.irA('autorizar', r.entregaId)
  }

  protected alAutorizar(r: SalidaAutorizacion): void {
    this.autorizadaPor.set(r.autorizadaPor)
    this.irA('emitir', r.entregaId)
  }
}
