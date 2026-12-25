import { ChangeDetectionStrategy, Component, computed, input, output } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { ListaDeRequisitos, type Requisito } from '@aportaya/ui/lista-de-requisitos/lista-de-requisitos'
import { AvisoDeListasSimuladas } from './aviso-de-listas-simuladas'
import { CoincidenciasDelAlta } from './coincidencias-del-alta'
import type { ExpedienteDeSocio, Faltante } from './dominio/tipos'
import { SeccionDeDecision } from './seccion-de-decision'
import { SeccionDeRevision } from './seccion-de-revision'
import { textosSocios } from './textos'

const REQUISITOS = Object.keys(textosSocios.faltantes) as Faltante[]

/**
 * CU-143 · El paso de la decisión: qué está cumplido y qué falta, avisar que se terminó de cargar y decidir. Son dos personas
 * distintas (R-PUB-30): quien cargó envía a revisión; quien no cargó nada decide.
 */
@Component({
  selector: 'ap-paso-de-decision',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, AvisoDeListasSimuladas, CoincidenciasDelAlta, ListaDeRequisitos, SeccionDeDecision, SeccionDeRevision],
  template: `
    <h2 class="titulo">{{ t.ficha.faltantes }}</h2>
    <ap-aviso-de-listas-simuladas [expediente]="expediente()" />
    <ap-coincidencias-del-alta [expediente]="expediente()" />
    @if (expediente().faltantes.length === 0 && !resuelto()) { <p class="nota">{{ t.ficha.listo }}</p> }
    <ap-lista-de-requisitos [requisitos]="requisitos()" />
    @if (expediente().motivoDecision; as m) { <ap-alerta [tono]="expediente().estado === 'RECHAZADO' ? 'error' : 'aviso'" titulo="Motivo de la decisión">{{ m }}</ap-alerta> }
    @if (porEnviar()) { <ap-seccion-de-revision [expediente]="expediente()" (cambio)="cambio.emit($event)" /> }
    @if (!resuelto()) { <ap-seccion-de-decision [expediente]="expediente()" (cambio)="cambio.emit($event)" /> }
    @else { <p class="nota">{{ t.decision.resuelto }}</p> }
  `,
  styles: `
    :host { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); min-width: 0; }
    .titulo { font: var(--t-titulo-3); margin: 0; }
    .nota { color: var(--text-2); margin: 0; font: var(--t-cuerpo-chico); }
  `,
})
export class PasoDeDecision {
  readonly expediente = input.required<ExpedienteDeSocio>()
  readonly cambio = output<ExpedienteDeSocio | undefined>()
  protected readonly t = textosSocios
  protected readonly resuelto = computed(() => ['APROBADO', 'RECHAZADO'].includes(this.expediente().estado))
  protected readonly porEnviar = computed(() => ['BORRADOR', 'OBSERVADO'].includes(this.expediente().estado))
  protected readonly requisitos = computed<Requisito[]>(() => {
    const faltan = new Set(this.expediente().faltantes)
    return REQUISITOS.map((id) => ({ id, nombre: textosSocios.faltantes[id], estado: faltan.has(id) ? 'pendiente' : 'cumplido' }))
  })
}
