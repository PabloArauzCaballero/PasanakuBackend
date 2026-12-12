import { ChangeDetectionStrategy, Component, ElementRef, afterRenderEffect, computed, input, signal, viewChild } from '@angular/core'
import { Boton } from '@aportaya/ui/boton/boton'
import { calcularLayout } from './dominio/layout-de-flujo'
import type { FlujoInfo } from './dominio/tipos'
import { NodoDeFlujo } from './nodo-de-flujo'

const ZOOM_MIN = 0.4
const ZOOM_MAX = 1.6
const PASO_ZOOM = 0.2

/**
 * The flow drawn as a top-to-bottom graph: dagre places the steps, SVG draws the transitions and every step is an
 * Angular node. Zoom with the buttons or with + / − / 0 while the viewer has focus; the viewer scrolls (and pans by
 * touch) when the graph is wider or taller than the screen.
 */
@Component({
  selector: 'ap-grafo-de-flujo',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Boton, NodoDeFlujo],
  template: `
    <div class="controles" role="group" aria-label="Zoom del grafo">
      <ap-boton tamano="sm" icono="menos" [deshabilitado]="zoom() <= minimo" (pulsado)="cambiarZoom(-paso)">Alejar</ap-boton>
      <span class="nivel" aria-live="polite">{{ porcentaje() }} %</span>
      <ap-boton tamano="sm" icono="mas" [deshabilitado]="zoom() >= maximo" (pulsado)="cambiarZoom(paso)">Acercar</ap-boton>
      <ap-boton tamano="sm" variante="fantasma" (pulsado)="ajustar()">Ajustar al ancho</ap-boton>
      <ap-boton tamano="sm" variante="fantasma" (pulsado)="zoom.set(1)">100 %</ap-boton>
    </div>
    <ul class="leyenda" aria-label="Leyenda de las transiciones">
      <li><span class="muestra exito" aria-hidden="true"></span>Éxito (línea continua)</li>
      <li><span class="muestra condicion" aria-hidden="true"></span>Condición (línea a trazos)</li>
      <li><span class="muestra error" aria-hidden="true"></span>Error (línea punteada)</li>
    </ul>
    <div #visor class="visor" tabindex="0" role="region" [attr.aria-label]="'Grafo del flujo ' + flujo().nombre + '. Usá + y − para el zoom.'" (keydown)="teclado($event)">
      <div class="area" [style.width.px]="layout().ancho * zoom()" [style.height.px]="layout().alto * zoom()">
        <div class="lienzo" [style.width.px]="layout().ancho" [style.height.px]="layout().alto" [style.transform]="'scale(' + zoom() + ')'">
          <svg class="aristas" [attr.width]="layout().ancho" [attr.height]="layout().alto" aria-hidden="true" focusable="false">
            <defs>
              @for (t of tipos; track t) {
                <marker [attr.id]="idMarcador(t)" viewBox="0 0 10 10" refX="9" refY="5" markerWidth="8" markerHeight="8" orient="auto-start-reverse">
                  <path d="M 0 0 L 10 5 L 0 10 z" [attr.class]="'punta ' + t" />
                </marker>
              }
            </defs>
            @for (a of layout().aristas; track a.id) {
              <path [attr.d]="a.camino" [attr.class]="'arista ' + a.tipo" [attr.marker-end]="'url(#' + idMarcador(a.tipo) + ')'" />
            }
          </svg>
          @for (a of layout().aristas; track a.id) {
            <span class="etiqueta" [class]="a.tipo" [style.left.px]="a.etiquetaX" [style.top.px]="a.etiquetaY" [title]="a.detalle.join('\n')">{{ a.etiqueta }}</span>
          }
          @for (n of layout().nodos; track n.id) {
            <ap-nodo-de-flujo [nodo]="n" />
          }
        </div>
      </div>
    </div>
  `,
  styles: `
    :host { display: flex; flex-direction: column; gap: var(--s2); min-width: 0; }
    .controles { display: flex; flex-wrap: wrap; align-items: center; gap: var(--s2); }
    .nivel { font: var(--t-etiqueta); color: var(--text-2); min-width: 3.5rem; text-align: center; }
    .leyenda { display: flex; flex-wrap: wrap; gap: var(--s1) var(--s3); margin: 0; padding: 0; list-style: none; font: var(--t-etiqueta); color: var(--text-2); }
    .leyenda li { display: inline-flex; align-items: center; gap: var(--s1); }
    .muestra { display: inline-block; width: var(--s5); border-top: var(--borde-foco) solid var(--brand); }
    .muestra.condicion { border-top-style: dashed; border-top-color: var(--info); }
    .muestra.error { border-top-style: dotted; border-top-color: var(--err); }
    .visor { overflow: auto; max-height: 70vh; border: var(--borde-fino) solid var(--border); border-radius: var(--r-md); background: var(--surface-2); overscroll-behavior: contain; }
    .area { position: relative; }
    .lienzo { position: absolute; top: 0; left: 0; transform-origin: 0 0; }
    .aristas { position: absolute; inset: 0; overflow: visible; }
    .arista { fill: none; stroke-width: 2; stroke: var(--brand); }
    .arista.condicion { stroke: var(--info); stroke-dasharray: 8 5; }
    .arista.error { stroke: var(--err); stroke-dasharray: 2 4; }
    .punta { fill: var(--brand); }
    .punta.condicion { fill: var(--info); }
    .punta.error { fill: var(--err); }
    .etiqueta { position: absolute; transform: translate(-50%, -50%); max-width: 10.5rem; padding: 0 var(--s1); border-radius: var(--r-sm);
      font: var(--t-etiqueta); white-space: nowrap; overflow: hidden; text-overflow: ellipsis; background: var(--surface); color: var(--brand-texto);
      border: var(--borde-fino) solid var(--border); }
    .etiqueta.condicion { color: var(--info-texto); }
    .etiqueta.error { color: var(--err-texto); }
  `,
})
export class GrafoDeFlujo {
  readonly flujo = input.required<FlujoInfo>()

  protected readonly tipos = ['exito', 'condicion', 'error'] as const
  protected readonly minimo = ZOOM_MIN
  protected readonly maximo = ZOOM_MAX
  protected readonly paso = PASO_ZOOM
  protected readonly zoom = signal(1)
  protected readonly layout = computed(() => calcularLayout(this.flujo()))
  protected readonly porcentaje = computed(() => Math.round(this.zoom() * 100))
  private readonly visor = viewChild.required<ElementRef<HTMLElement>>('visor')

  constructor() {
    // On a narrow screen the graph is wider than the viewer: open each flow on its first step, not on empty canvas.
    afterRenderEffect(() => {
      const primero = this.layout().nodos[0]
      const visor = this.visor().nativeElement
      if (!primero) return
      const centro = (primero.x + primero.ancho / 2) * this.zoom()
      visor.scrollLeft = Math.max(0, centro - visor.clientWidth / 2)
    })
  }

  protected idMarcador(tipo: string): string {
    return `punta-${this.flujo().id}-${tipo}`
  }

  protected cambiarZoom(delta: number): void {
    this.zoom.update((z) => Math.min(ZOOM_MAX, Math.max(ZOOM_MIN, Math.round((z + delta) * 10) / 10)))
  }

  protected ajustar(): void {
    const ancho = this.layout().ancho
    if (!ancho) return
    const z = this.visor().nativeElement.clientWidth / ancho
    this.zoom.set(Math.min(1, Math.max(ZOOM_MIN, Math.floor(z * 10) / 10)))
  }

  protected teclado(evento: KeyboardEvent): void {
    if (evento.key === '+' || evento.key === '=') this.cambiarZoom(PASO_ZOOM)
    else if (evento.key === '-') this.cambiarZoom(-PASO_ZOOM)
    else if (evento.key === '0') this.zoom.set(1)
    else return
    evento.preventDefault()
  }
}
