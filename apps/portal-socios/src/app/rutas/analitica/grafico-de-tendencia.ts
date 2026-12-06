import { afterNextRender, ChangeDetectionStrategy, Component, computed, DestroyRef, ElementRef, inject, input, signal } from '@angular/core'
import { decimal, semanaCorta, type Semana } from './dominio/analitica'

const ALTO = 240
const M = { arriba: 24, derecha: 16, abajo: 52, izquierda: 36 }
const ESCALA = [1, 2, 3, 4, 5]
type Punto = { semana: string; x: number; y: number; texto: string; fecha: string; resenas: number }
const trazo = (p: Punto[]): string => p.map((q, i) => `${i ? 'L' : 'M'}${q.x},${q.y}`).join(' ')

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
      @for (a of areas(); track $index) { <path class="area" [attr.d]="a" /> }
      @if (linea()) { <path class="linea" [attr.d]="linea()" /> }
      @for (p of puntos(); track p.semana) {
        <circle class="punto" [attr.cx]="p.x" [attr.cy]="p.y" />
        @if (conValores()) { <text class="valor" [attr.x]="p.x" [attr.y]="p.y - 12" text-anchor="middle">{{ p.texto }}</text> }
      }
      @for (c of columnas(); track c.semana; let i = $index) {
        @if ((columnas().length - 1 - i) % paso() === 0) {
          <text class="fecha" [attr.x]="c.x" [attr.y]="alto - m.abajo + 20" text-anchor="middle">{{ c.fecha }}</text>
          <text class="cuenta" [attr.x]="c.x" [attr.y]="alto - m.abajo + 38" text-anchor="middle">{{ c.y === null ? 'sin reseñas' : c.resenas + (c.resenas === 1 ? ' reseña' : ' reseñas') }}</text>
        }
      }
    </svg>
  `,
  styles: `
    :host { --trazo-de-linea: var(--borde-foco); --radio-de-punto: calc(var(--s1) + var(--borde-fino)); display: block; min-width: 0; }
    svg { display: block; overflow: visible; }
    .guia { stroke: var(--border); stroke-width: var(--borde-fino); }
    .eje, .cuenta { fill: var(--text-3); font: var(--t-ayuda); font-variant-numeric: tabular-nums; }
    .fecha { fill: var(--text-2); font: var(--t-ayuda); }
    .valor { fill: var(--text); font: var(--t-etiqueta); font-variant-numeric: tabular-nums; }
    .area { fill: color-mix(in srgb, var(--brand) 16%, transparent); stroke: none; }
    .linea { fill: none; stroke: var(--brand); stroke-width: var(--trazo-de-linea); stroke-linejoin: round; stroke-linecap: round; }
    .punto { r: var(--radio-de-punto); fill: var(--surface); stroke: var(--brand); stroke-width: var(--trazo-de-linea); }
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

  /**
   * Una columna por CADA semana del contrato, también las que no tienen reseñas (`promedio: null`, `y: null`): el eje
   * es de tiempo, así que la distancia entre dos puntos es la cantidad de semanas que los separan (R0-637 H1).
   */
  protected readonly columnas = computed(() => {
    const s = this.semanas()
    const util = this.ancho() - M.izquierda - M.derecha - 24
    return s.map((x, i) => ({
      semana: x.semana,
      x: M.izquierda + 12 + (s.length === 1 ? util / 2 : (i * util) / (s.length - 1)),
      y: x.promedio ? this.y(Number(x.promedio)) : null,
      texto: decimal(x.promedio),
      fecha: semanaCorta(x.semana),
      resenas: x.resenas,
    }))
  })
  protected readonly puntos = computed(() => this.columnas().filter((c): c is Punto => c.y !== null))
  /** Tramos de semanas seguidas con dato: la línea y el área se cortan en cada hueco, nunca lo cruzan. */
  private readonly tramos = computed(() => {
    const t: Punto[][] = [[]]
    for (const c of this.columnas()) {
      if (c.y === null) t.push([])
      else t[t.length - 1]!.push(c as Punto)
    }
    return t.filter((x) => x.length > 1)
  })
  /** Con muchas semanas, se rotula una de cada N contando desde la última (siempre rotulada), unos 80 px por rótulo. */
  protected readonly paso = computed(() => Math.max(1, Math.ceil(this.columnas().length / Math.max(2, Math.floor(this.ancho() / 80)))))
  protected readonly conValores = computed(() => this.paso() === 1)
  protected readonly linea = computed(() => this.tramos().map(trazo).join(' '))
  protected readonly areas = computed(() => {
    const base = this.y(1)
    return this.tramos().map((p) => `${trazo(p)} L${p[p.length - 1]!.x},${base} L${p[0]!.x},${base} Z`)
  })
  protected readonly resumen = computed(() => {
    const p = this.puntos()
    if (!p.length) return 'Sin reseñas con estrellas en el período.'
    const vacias = this.columnas().length - p.length
    const huecos = vacias ? ` Hay ${vacias} ${vacias === 1 ? 'semana' : 'semanas'} sin reseñas en el medio.` : ''
    return `Promedio semanal de estrellas, de ${p[0]!.texto} la semana del ${p[0]!.fecha} a ${p[p.length - 1]!.texto} la semana del ${p[p.length - 1]!.fecha}.${huecos} El detalle está en la tabla.`
  })
}
