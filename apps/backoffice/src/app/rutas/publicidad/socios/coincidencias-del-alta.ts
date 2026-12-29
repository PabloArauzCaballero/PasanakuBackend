import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { formatearFecha } from '@aportaya/ui/fecha/fecha'
import type { Tono } from '@aportaya/ui/tono/tono'
import type { CoincidenciaDelExpediente, ExpedienteDeSocio } from './dominio/tipos'
import { textosSocios } from './textos'

const TONO: Record<CoincidenciaDelExpediente['estado'], Tono> = { SIN_RESOLVER: 'aviso', CONFIRMADA: 'error', LIBERADA: 'info', DESCARTADA: 'neutro' }

/**
 * CU-143 · lo que encontró cada control en listas, también el de quien ya no es dueño ni representante, y el aviso de que el
 * negocio está frenado (R-PUB-35). Quien decide lo ve antes de decidir. Sin hallazgos no muestra nada.
 */
@Component({
  selector: 'ap-coincidencias-del-alta',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, ChipEstado],
  template: `
    @if (frenado()) { <ap-alerta tono="error" [titulo]="t.frenado">{{ t.frenadoDetalle }}</ap-alerta> }
    @if (filas().length) {
      <section aria-labelledby="t-coincidencias-del-alta">
        <h3 id="t-coincidencias-del-alta">{{ t.titulo }}</h3>
        <ul>
          @for (c of filas(); track c.cribadoId) {
            <li>
              <span>{{ c.nombre }}@if (!c.vigente) { <span class="nota"> · {{ t.anterior }}</span> }</span>
              <ap-chip-estado [tono]="tono[c.estado]">{{ t.estados[c.estado] }}</ap-chip-estado>
              <span class="nota">{{ t.cuando[c.estado] }} {{ fecha(c.liberadaEn ?? c.resueltaEn ?? c.hechaEn) }}</span>
            </li>
          }
        </ul>
      </section>
    }
  `,
  styles: `
    :host { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s3); width: 100%; }
    :host:not(:has(*)) { display: none; }
    section { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s2); }
    h3 { font: var(--t-cuerpo-fuerte); margin: 0; }
    .nota { color: var(--text-2); font: var(--t-cuerpo-chico); }
    ul { list-style: none; margin: 0; padding: 0; display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s2); }
    li { display: flex; flex-wrap: wrap; align-items: center; gap: var(--s1) var(--s3); }
  `,
})
export class CoincidenciasDelAlta {
  readonly expediente = input.required<ExpedienteDeSocio>()
  protected readonly t = textosSocios.coincidencias
  protected readonly tono = TONO
  protected readonly fecha = (iso: string) => formatearFecha(iso)
  protected readonly filas = computed(() => this.expediente().coincidencias ?? [])
  protected readonly frenado = computed(() => this.filas().some((c) => c.estado === 'CONFIRMADA'))
}
