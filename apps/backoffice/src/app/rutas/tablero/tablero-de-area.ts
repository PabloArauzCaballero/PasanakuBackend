import { ChangeDetectionStrategy, Component, computed, effect, inject, input, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { EstadoDePantalla } from '@aportaya/ui/estado-de-pantalla/estado-de-pantalla'
import { SelectorSegmentado } from '@aportaya/ui/selector-segmentado/selector-segmentado'
import { ExplicadorDeVista } from '../../nucleo/explicador-de-vista'
import { CampoDePeriodo } from './campo-de-periodo'
import { DescargaDeTablero } from './descarga-de-tablero'
import { AREAS_PROPIAS, type AreaPropia } from './dominio/areas-propias'
import type { Esperado } from './dominio/catalogo-de-tableros'
import { periodoCerrado, recursoTablero, tarjetas, type Granularidad, type SalidaTablero } from './dominio/indicadores'
import { periodoAnterior } from './dominio/para-mirar-primero'
import { recursoDisponibles } from './dominio/tableros-propios'
import { GrupoDeIndicadores } from './grupo-de-indicadores'
import { ParaMirarPrimero } from './para-mirar-primero'
import { nombreDe } from './propios/armado'
import { textosTablero } from './textos'

/**
 * El tablero de un área (contabilidad, riesgos, cumplimiento, operaciones, soporte o marketing). Qué indicadores entran lo
 * dice el servidor; uno sin valor se muestra «sin datos» y uno oculto, sin número. La ruta oculta, no protege.
 */
@Component({
  selector: 'ap-tablero-de-area',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, CabeceraDePagina, CampoDePeriodo, DescargaDeTablero, EstadoDePantalla, GrupoDeIndicadores, ParaMirarPrimero, SelectorSegmentado],
  template: `
    <section class="pantalla">
      <ap-cabecera-de-pagina [titulo]="definicion().titulo" [descripcion]="definicion().proposito" eyebrow="Tableros" />

      <form class="periodo" (submit)="$event.preventDefault()">
        <ap-selector-segmentado [etiqueta]="t.granularidad" [segmentos]="t.segmentos" [(elegido)]="granularidad" />
        <ap-campo-de-periodo [granularidad]="granularidadElegida()" [valor]="periodo()" [maximo]="maximo()" (elegido)="elegir($event)" />
      </form>
      @if (enCurso()) { <p role="status" class="aviso">{{ t.enCurso }}</p> }

      @if (disponibles.error()) {
        <ap-alerta tono="error">{{ textos.area.falloLista }}</ap-alerta>
        <ap-boton variante="secundario" icono="recarga" (pulsado)="disponibles.reload()">{{ textos.area.reintentar }}</ap-boton>
      } @else {
        <ap-estado-de-pantalla
          [recurso]="tablero"
          [vacio]="sinIndicadores"
          [mensajeVacio]="t.vacio"
          [explicacionVacio]="t.explicacionVacio"
          [accionVacio]="t.verAnterior"
          (actuarEnVacio)="elegir(anterior())"
          [etiquetaDeCarga]="t.cargando"
          (reintentar)="tablero.reload()"
        >
          @if (salida()?.provisorio) { <p role="status" class="aviso">{{ t.provisorio }}</p> }
          <ap-para-mirar-primero [tarjetas]="todas()" />
          <ap-grupo-de-indicadores [nombre]="textos.area.grupo" [tarjetas]="todas()" />
          <ap-descarga-de-tablero class="pie" [periodo]="periodo()" />
        </ap-estado-de-pantalla>
      }
    </section>
  `,
  styles: `
    .pantalla { display: grid; gap: var(--s5); }
    .pantalla > * { min-width: 0; }
    .periodo { display: flex; flex-wrap: wrap; align-items: end; gap: var(--s4); }
    .aviso { margin: 0; color: var(--text-2); }
    ap-grupo-de-indicadores { display: block; margin-top: var(--s5); }
    .pie { margin-top: var(--s5); }
  `,
})
export class TableroDeArea {
  /** Lo fija la ruta (`data: { area }`). */
  readonly area = input.required<AreaPropia>()

  protected readonly textos = textosTablero
  protected readonly t = textosTablero.porRol
  private readonly hoy = new Date()
  private readonly explicador = inject(ExplicadorDeVista)
  protected readonly definicion = computed(() => AREAS_PROPIAS[this.area()])

  protected readonly granularidad = signal<string>('mes')
  protected readonly granularidadElegida = computed(() => this.granularidad() as Granularidad)
  private readonly elegido = signal<Partial<Record<Granularidad, string>>>({})
  protected readonly periodo = computed(() => this.elegido()[this.granularidadElegida()] ?? periodoCerrado(this.hoy, this.granularidadElegida()))
  protected readonly maximo = computed(() => periodoCerrado(this.hoy, this.granularidadElegida()))
  protected readonly enCurso = computed(() => this.periodo() > this.maximo())
  protected readonly anterior = computed(() => periodoAnterior(this.periodo()))

  protected readonly tablero = recursoTablero(this.periodo)
  protected readonly disponibles = recursoDisponibles()
  protected readonly salida = computed(() => (this.tablero.hasValue() ? this.tablero.value() : undefined))

  private readonly esperados = computed<Esperado[]>(() => {
    if (!this.disponibles.hasValue()) return []
    const nombres = new Map((this.salida()?.indicadores ?? []).map((i) => [i.codigo, i.nombre]))
    const area = this.definicion().area
    return this.disponibles
      .value()
      .items.filter((d) => d.areas.some((a) => a === area))
      .map((d) => ({ codigo: d.codigo, nombre: nombres.get(d.codigo) ?? nombreDe(d.codigo), grupo: textosTablero.area.grupo }))
  })

  protected readonly todas = computed(() => tarjetas(this.salida(), this.esperados()))
  protected readonly sinIndicadores = (s: SalidaTablero) => tarjetas(s, this.esperados()).length === 0

  constructor() {
    effect(() => this.explicador.fijar(this.definicion().proposito))
  }

  protected elegir(valor: string): void {
    this.elegido.update((actual) => ({ ...actual, [this.granularidadElegida()]: valor }))
  }
}
