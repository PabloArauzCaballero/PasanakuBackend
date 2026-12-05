import { afterNextRender, ChangeDetectionStrategy, Component, computed, DestroyRef, ElementRef, inject, input, signal } from '@angular/core'
import { decimal, semanaCorta, type Semana } from './dominio/analitica'

const ALTO = 240
const M = { arriba: 24, derecha: 16, abajo: 52, izquierda: 36 }
const ESCALA = [1, 2, 3, 4, 5]

/**
 * El promedio semanal de estrellas (1 a 5) como línea, con la cantidad de reseñas de cada semana escrita bajo su fecha
 * (sin doble eje). El SVG mide lo mismo que su contenedor (1 unidad = 1 píxel CSS, con `ResizeObserver`): el texto
 * no se achica en el teléfono. Cada punto tiene su valor escrito; la tabla alternativa la pone el panel.
 */
@Component({
  selector: 'ap-grafico-de-tendencia',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <svg [attr.viewBox]="'0 0 ' + ancho() + ' ' + alto" [attr.width]="ancho()" [attr.height]="alto" role="img" [attr.aria-label]="resumen()">
      @for (v of escala; track v) {
        <line class="guia" [attr.x1]="m.izquierda" [attr.x2]="ancho() - m.derecha" [attr.y1]="y(v)" [attr.y2]="y(v)" />
        <text class="eje" [attr.x]="m.izquierda - 10" [attr.y]="y(v) + 4" text-anchor="end">{{ v }}★</text>
      }
      @if (puntos().length > 1) {
        <path class="area" [attr.d]="area()" />
        <path class="linea" [attr.d]="linea()" />
      }
      @for (p of puntos(); track p.semana; let i = $index) {
        <circle class="punto" [attr.cx]="p.x" [attr.cy]="p.y" r="5" />
        @if (conValores()) { <text class="valor" [attr.x]="p.x" [attr.y]="p.y - 12" text-anchor="middle">{{ p.texto }}</text> }
        @if ((puntos().length - 1 - i) % paso() === 0) {
          <text class="fecha" [attr.x]="p.x" [attr.y]="alto - m.abajo + 20" text-anchor="middle">{{ p.fecha }}</text>
          <text class="cuenta" [attr.x]="p.x" [attr.y]="alto - m.abajo + 38" text-anchor="middle">{{ p.resenas }} {{ p.resenas === 1 ? 'reseña' : 'reseñas' }}</text>
        }
      }
    </svg>
  `,
  styles: `
    :host { display: block; min-width: 0; }
    svg { display: block; overflow: visible; }
    .guia { stroke: var(--border); stroke-width: 1; }
    .eje, .cuenta { fill: var(--text-3); font: var(--t-ayuda); font-variant-numeric: tabular-nums; }
    .fecha { fill: var(--text-2); font: var(--t-ayuda); }
    .valor { fill: var(--text); font: var(--t-etiqueta); font-variant-numeric: tabular-nums; }
    .area { fill: color-mix(in srgb, var(--brand) 16%, transparent); stroke: none; }
    .linea { fill: none; stroke: var(--brand); stroke-width: 3; stroke-linejoin: round; stroke-linecap: round; }
    .punto { fill: var(--surface); stroke: var(--brand); stroke-width: 3; }
  `,
})
export class GraficoDeTendencia {
  readonly semanas = input.required<Semana[]>()
  protected readonly alto = ALTO
  protected readonly m = M
  protected readonly escala = ESCALA
  protected readonly ancho = signal(600)

  constructor() {
    const host = inject<ElementRef<HTMLElement>>(ElementRef).nativeElement
    const destruir = inject(DestroyRef)
    afterNextRender(() => {
      const medir = () => this.ancho.set(Math.max(280, Math.round(host.clientWidth)))
      medir()
      if (typeof ResizeObserver === 'undefined') return
      const ro = new ResizeObserver(medir)
      ro.observe(host)
      destruir.onDestroy(() => ro.disconnect())
    })
  }

  protected y(v: number): number {
    return M.arriba + ((5 - v) / 4) * (ALTO - M.arriba - M.abajo)
  }

  protected readonly puntos = computed(() => {
    const s = this.semanas().filter((x) => x.promedio)
    const util = this.ancho() - M.izquierda - M.derecha - 24
    return s.map((x, i) => ({
      semana: x.semana,
      x: M.izquierda + 12 + (s.length === 1 ? util / 2 : (i * util) / (s.length - 1)),
      y: this.y(Number(x.promedio)),
      texto: decimal(x.promedio),
      fecha: semanaCorta(x.semana),
      resenas: x.resenas,
    }))
  })
  /** Con muchas semanas, se rotula una de cada N contando desde la última (siempre rotulada), unos 80 px por rótulo. */
  protected readonly paso = computed(() => Math.max(1, Math.ceil(this.puntos().length / Math.max(2, Math.floor(this.ancho() / 80)))))
  protected readonly conValores = computed(() => this.paso() === 1)
  protected readonly linea = computed(() => this.puntos().map((p, i) => `${i ? 'L' : 'M'}${p.x},${p.y}`).join(' '))
  protected readonly area = computed(() => {
    const p = this.puntos()
    const base = this.y(1)
    return p.length ? `${this.linea()} L${p[p.length - 1]!.x},${base} L${p[0]!.x},${base} Z` : ''
  })
  protected readonly resumen = computed(() => {
    const p = this.puntos()
    if (!p.length) return 'Sin reseñas con estrellas en el período.'
    return `Promedio semanal de estrellas, de ${p[0]!.texto} la semana del ${p[0]!.fecha} a ${p[p.length - 1]!.texto} la semana del ${p[p.length - 1]!.fecha}. El detalle está en la tabla.`
  })
}
