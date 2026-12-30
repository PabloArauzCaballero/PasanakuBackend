import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core'

const MESES = ['ene', 'feb', 'mar', 'abr', 'may', 'jun', 'jul', 'ago', 'sep', 'oct', 'nov', 'dic']

/** Lo que se ve cuando no hay fecha. Un dato que falta no se inventa: `new Date(null)` es 1970, y en La Paz, 1969. */
const SIN_FECHA = '—'
const DIA = /^\d{4}-\d{2}-\d{2}$/

/**
 * Fecha del contrato (ISO) en hora de Bolivia, **con la zona visible**: un plazo se
 * cuenta en La Paz aunque quien lo mira esté en otro lado. Mismo formato que Flutter.
 *
 * Sin fecha (o con una ilegible) muestra «—» y al lector de pantalla le dice «Sin fecha». Donde la ausencia significa
 * algo, `sinFecha` lo dice con palabras y reemplaza a la raya: `sinFecha="Todavía no"`.
 */
@Component({
  selector: 'ap-fecha',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (legible()) { <time [attr.datetime]="iso()">{{ texto() }}</time> }
    @else if (sinFecha()) { {{ sinFecha() }} }
    @else { <span aria-hidden="true">{{ texto() }}</span><span class="oculto">Sin fecha</span> }
  `,
  styles: `
    :host { color: var(--text-3); font-variant-numeric: tabular-nums; }
    .oculto { position: absolute; width: var(--borde-fino); height: var(--borde-fino); overflow: hidden; clip: rect(0 0 0 0); }
  `,
})
export class Fecha {
  readonly iso = input.required<string | null | undefined>()
  readonly conHora = input(true)
  readonly sinFecha = input('')
  readonly legible = computed(() => esLegible(this.iso()))
  readonly texto = computed(() => formatearFecha(this.iso(), this.conHora()))
}

/**
 * «2027-05-10» (un `format: date`, sin hora ni zona) → «10 may 2027». Aparte de
 * `formatearFecha` a propósito: `new Date('2027-05-10')` es medianoche UTC, y pasarla a
 * La Paz la corre al 9 — un vencimiento mostrado un día antes del real.
 */
export function formatearDia(dia: string | null | undefined): string {
  if (!dia || !DIA.test(dia) || !esLegible(dia)) return SIN_FECHA
  const [a, m, d] = dia.split('-')
  return `${Number(d)} ${MESES[Number(m) - 1]} ${a}`
}

/** `Date` acepta `null` y da 1970: por eso se mira el texto antes que la fecha. */
function esLegible(iso: string | null | undefined): iso is string {
  return typeof iso === 'string' && iso.trim() !== '' && !Number.isNaN(new Date(iso).getTime())
}

/**
 * Desde cuándo se puede algo, para decirlo en una frase: sin segundos y sin adelantarse, así que se redondea al minuto
 * siguiente. `null` si no vino un instante legible: ahí se usa el mensaje sin fecha.
 */
export function desdeCuando(instante: unknown): string | null {
  if (typeof instante !== 'string' || DIA.test(instante) || !esLegible(instante)) return null
  return formatearFecha(new Date(Math.ceil(new Date(instante).getTime() / 60_000) * 60_000).toISOString())
}

/**
 * «2026-09-10T18:05:00Z» → «10 sep 2026, 14:05 (La Paz)». Sin fecha, o ilegible → «—». Un día sin hora («2027-05-10») se
 * muestra tal cual: no tiene zona que convertir.
 */
export function formatearFecha(iso: string | null | undefined, conHora = true): string {
  if (!esLegible(iso)) return SIN_FECHA
  if (DIA.test(iso)) return formatearDia(iso)
  const utc = new Date(iso).getTime()
  const laPaz = new Date(utc - 4 * 60 * 60 * 1000)
  const d = `${laPaz.getUTCDate()} ${MESES[laPaz.getUTCMonth()]} ${laPaz.getUTCFullYear()}`
  if (!conHora) return d
  const hh = String(laPaz.getUTCHours()).padStart(2, '0')
  const mm = String(laPaz.getUTCMinutes()).padStart(2, '0')
  return `${d}, ${hh}:${mm} (La Paz)`
}
