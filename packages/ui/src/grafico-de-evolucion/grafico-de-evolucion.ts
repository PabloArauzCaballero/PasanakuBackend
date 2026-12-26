import { ChangeDetectionStrategy, Component, computed, input, linkedSignal } from '@angular/core'

/** Un período del gráfico. Sin `valor`, es un hueco: la línea se corta y la tabla lo dice. */
export type PuntoDeEvolucion = {
  /** Como se lee: «octubre de 2026». */
  periodo: string
  /** Cadena decimal. Solo da la altura del punto; lo que se lee es `texto`. */
  valor?: string
  /** El valor con su unidad, o por qué no hay. */
  texto: string
  /** Desde acá cambió la fórmula: no se une con lo anterior. */
  corte?: boolean
}

/** Cómo se dibuja. En las tres, la tabla trae lo mismo. */
export type FormaDeEvolucion = 'linea' | 'barras' | 'tabla'

type Ubicado = { x: number; y: number; i: number }

const ANCHO = 100
const ALTO = 40

/**
 * La evolución de UN número: una línea desde el cero, sin leyenda porque hay una sola serie. Es un control que se recorre con las
 * flechas, y el período elegido se lee abajo y por el lector de pantalla. Los mismos datos están en la tabla: nada depende
 * del color ni de pasar el mouse. Un período sin dato deja un hueco, nunca un cero.
 */
@Component({
  selector: 'ap-grafico-de-evolucion',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (forma() !== 'tabla') {
    <div
      class="lienzo"
      role="slider"
      tabindex="0"
      [attr.aria-label]="'Evolución de ' + etiqueta()"
      aria-valuemin="1"
      [attr.aria-valuemax]="puntos().length"
      [attr.aria-valuenow]="elegido() + 1"
      [attr.aria-valuetext]="lectura()"
      (keydown)="tecla($event)"
      (pointermove)="apuntar($event)"
      (pointerdown)="apuntar($event)"
      (pointerleave)="elegido.set(puntos().length - 1)"
    >
      <svg [attr.viewBox]="caja" preserveAspectRatio="none" aria-hidden="true">
        <line class="base" x1="0" [attr.x2]="ancho" [attr.y1]="cero()" [attr.y2]="cero()" />
        @if (forma() === 'barras') {
          @for (b of barras(); track b.i) { <rect [class.elegida]="b.i === elegido()" [attr.x]="b.x" [attr.y]="b.y" [attr.width]="b.ancho" [attr.height]="b.alto" /> }
        } @else {
          <line class="guia" [attr.x1]="xDe(elegido())" [attr.x2]="xDe(elegido())" y1="0" [attr.y2]="alto" />
          @for (t of tramos(); track $index) { <polyline [attr.points]="t" /> }
        }
      </svg>
      @if (forma() === 'linea') {
      @for (p of sueltos(); track p.i) { <span class="punto" [style.left.%]="p.x" [style.top.%]="p.y" aria-hidden="true"></span> }
      @if (marcado(); as m) { <span class="punto elegido" [style.left.%]="m.x" [style.top.%]="m.y" aria-hidden="true"></span> }
      }
    </div>
    <p class="extremos" aria-hidden="true"><span>{{ puntos()[0]?.periodo }}</span><span>{{ puntos().at(-1)?.periodo }}</span></p>
    <p class="lectura" aria-hidden="true">{{ lectura() }}</p>
    @if (hayCorte()) { <p class="nota">{{ forma() === 'barras' ? 'La fórmula cambió en el camino: la tabla dice dónde' : 'La línea se corta donde cambió la fórmula' }}: lo anterior y lo posterior no se comparan.</p> }
    }
    <details [open]="forma() === 'tabla'">
      <summary>Ver en tabla<span class="oculto"> la evolución de {{ etiqueta() }}</span></summary>
      <table>
        <caption class="oculto">Evolución de {{ etiqueta() }}</caption>
        <thead><tr><th scope="col">Período</th><th scope="col">Valor</th></tr></thead>
        <tbody>
          @for (p of puntos(); track $index) {
            <tr><th scope="row">{{ p.periodo }}{{ p.corte ? ' (cambió la fórmula)' : '' }}</th><td>{{ p.texto }}</td></tr>
          }
        </tbody>
      </table>
    </details>
  `,
  styles: `
    :host { position: relative; display: grid; gap: var(--s1); min-width: 0; }
    .lienzo { position: relative; height: calc(var(--s7) + var(--s5)); margin: var(--s2); touch-action: pan-y; cursor: crosshair; }
    .lienzo:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--s2); border-radius: var(--r-sm); }
    svg { display: block; width: 100%; height: 100%; overflow: visible; }
    line, polyline { fill: none; vector-effect: non-scaling-stroke; }
    polyline { stroke: var(--verde-solido); stroke-width: 2; stroke-linejoin: round; stroke-linecap: round; }
    rect { fill: var(--verde-solido); opacity: .55; }
    rect.elegida { opacity: 1; }
    .base { stroke: var(--border); stroke-width: 1; }
    .guia { stroke: var(--text-3); stroke-width: 1; }
    .punto { position: absolute; width: var(--s2); height: var(--s2); transform: translate(-50%, -50%); border-radius: 50%; background: var(--verde-solido); pointer-events: none; }
    .elegido { outline: var(--borde-desfase) solid var(--surface); }
    p { margin: 0; }
    .extremos { display: flex; justify-content: space-between; gap: var(--s2); font: var(--t-ayuda); color: var(--text-3); }
    .lectura { font-weight: 600; font-variant-numeric: tabular-nums; color: var(--text); }
    .nota { font: var(--t-ayuda); color: var(--text-2); }
    summary { display: flex; align-items: center; min-height: var(--area-tactil); color: var(--text-2); cursor: pointer; text-decoration: underline; }
    summary:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
    table { width: 100%; border-collapse: collapse; font-size: .875rem; }
    th, td { padding: var(--s1) var(--s2); border-bottom: var(--borde-fino) solid var(--border); text-align: left; font-weight: 400; color: var(--text); }
    thead th { color: var(--text-2); font-weight: 600; }
    td, thead th:last-child { text-align: right; font-variant-numeric: tabular-nums; }
    .oculto { position: absolute; left: 0; max-width: 100%; overflow: hidden; clip-path: inset(50%); white-space: nowrap; }
  `,
})
export class GraficoDeEvolucion {
  readonly etiqueta = input.required<string>()
  /** Del más viejo al más nuevo, con los huecos incluidos. */
  readonly puntos = input.required<readonly PuntoDeEvolucion[]>()

  readonly forma = input<FormaDeEvolucion>('linea')

  protected readonly ancho = ANCHO
  protected readonly alto = ALTO
  protected readonly caja = `0 0 ${ANCHO} ${ALTO}`

  /** Abre en el último, y vuelve a él si cambian los datos. */
  readonly elegido = linkedSignal(() => this.puntos().length - 1)
  protected readonly lectura = computed(() => {
    const p = this.puntos()[this.elegido()]
    return p ? `${p.periodo}: ${p.texto}` : ''
  })
  protected readonly hayCorte = computed(() => this.puntos().some((p) => p.corte))

  /** El eje incluye siempre el cero: sin él, un cambio chico parece enorme. */
  private readonly escala = computed(() => {
    const valores = this.puntos().flatMap((p) => (p.valor === undefined ? [] : [Number(p.valor)]))
    const min = Math.min(0, ...valores)
    const max = Math.max(0, ...valores)
    return { min, rango: max - min || 1 }
  })
  protected readonly cero = computed(() => this.yDe(0))

  /** Tramos seguidos: un hueco o un cambio de fórmula empieza otro. */
  private readonly partes = computed(() => {
    const partes: Ubicado[][] = []
    let actual: Ubicado[] = []
    this.puntos().forEach((p, i) => {
      if (p.valor === undefined || p.corte) {
        if (actual.length) partes.push(actual)
        actual = []
      }
      if (p.valor !== undefined) actual.push({ x: this.xDe(i), y: this.yDe(Number(p.valor)), i })
    })
    return actual.length ? [...partes, actual] : partes
  })
  protected readonly tramos = computed(() => this.partes().filter((t) => t.length > 1).map((t) => t.map((p) => `${p.x},${p.y}`).join(' ')))
  /** Un valor entre dos huecos no tiene línea que lo muestre. */
  protected readonly sueltos = computed(() => this.partes().filter((t) => t.length === 1).map(([p]) => this.enPorcentaje(p!)))
  /** Desde el cero, para arriba o para abajo. Un período sin dato no tiene barra. */
  protected readonly barras = computed(() => {
    const ancho = (ANCHO / this.puntos().length) * 0.7
    return this.partes().flat().map((p) => ({ i: p.i, x: p.x - ancho / 2, ancho, y: Math.min(p.y, this.cero()), alto: Math.max(Math.abs(p.y - this.cero()), 0.5) }))
  })
  protected readonly marcado = computed(() => {
    const p = this.partes().flat().find((u) => u.i === this.elegido())
    return p && this.enPorcentaje(p)
  })

  protected xDe(i: number): number {
    if (this.forma() === 'barras') return ((i + 0.5) / this.puntos().length) * ANCHO
    const saltos = this.puntos().length - 1
    return saltos > 0 ? (i / saltos) * ANCHO : ANCHO / 2
  }

  private yDe(valor: number): number {
    const { min, rango } = this.escala()
    return ALTO - ((valor - min) / rango) * ALTO
  }

  private enPorcentaje(p: Ubicado): Ubicado {
    return { ...p, y: (p.y / ALTO) * 100 }
  }

  protected tecla(e: KeyboardEvent): void {
    const ultimo = this.puntos().length - 1
    const destino = { ArrowLeft: this.elegido() - 1, ArrowDown: this.elegido() - 1, ArrowRight: this.elegido() + 1, ArrowUp: this.elegido() + 1, Home: 0, End: ultimo }[e.key]
    if (destino === undefined) return
    e.preventDefault()
    this.elegido.set(Math.min(ultimo, Math.max(0, destino)))
  }

  protected apuntar(e: PointerEvent): void {
    const caja = (e.currentTarget as HTMLElement).getBoundingClientRect()
    const saltos = this.puntos().length - 1
    if (!caja.width || saltos < 1) return
    this.elegido.set(Math.min(saltos, Math.max(0, Math.round(((e.clientX - caja.left) / caja.width) * saltos))))
  }
}
