import { ChangeDetectionStrategy, Component, computed, input, output, signal } from '@angular/core'
import { Boton } from '@aportaya/ui/boton/boton'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import type { Tono } from '@aportaya/ui/tono/tono'
import { AvisoDeListasSimuladas } from './aviso-de-listas-simuladas'
import { CoincidenciasDelAlta } from './coincidencias-del-alta'
import { accionesDeExpediente } from './dominio/expedientes'
import { traducirRechazo, type Rechazo } from './dominio/rechazos'
import type { ExpedienteDeSocio, ResultadoDeCribado } from './dominio/tipos'
import { textosSocios } from './textos'

const t = textosSocios
const TONO: Record<ResultadoDeCribado, Tono> = { SIN_COINCIDENCIA: 'ok', DESCARTADA: 'ok', COINCIDENCIA_POTENCIAL: 'aviso', CONFIRMADA: 'error' }

/**
 * CU-143 · El control en listas de la empresa con su representante y de cada beneficiario final. Un solo pedido criba lo que
 * falte. Nunca se muestra el motivo de una coincidencia (deber de reserva): lo resuelve el oficial de cumplimiento.
 */
@Component({
  selector: 'ap-seccion-de-cribado',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AvisoDeListasSimuladas, CoincidenciasDelAlta, Boton, ChipEstado, ErrorDeEnvio],
  template: `
    <h2 class="titulo">{{ t.ficha.cribado }}</h2>
    <ap-aviso-de-listas-simuladas [expediente]="expediente()" />
    @if (expediente().cribado; as c) { <p class="fila"><ap-chip-estado [tono]="tono[c.resultado]">{{ t.cribados[c.resultado] }}</ap-chip-estado></p> }
    @else { <p class="nota">{{ t.ficha.sinCribado }}</p> }
    @if (expediente().beneficiarios?.length) {
      <h3 class="subtitulo">{{ t.cribadoDePersonas.titulo }}</h3>
      <ul>
        @for (b of expediente().beneficiarios; track b.beneficiarioId) {
          <li><span>{{ b.nombre }}</span><ap-chip-estado [tono]="b.resultadoCribado ? tono[b.resultadoCribado] : 'neutro'">{{ b.resultadoCribado ? t.cribados[b.resultadoCribado] : t.cribadoDePersonas.sin }}</ap-chip-estado></li>
        }
      </ul>
    }
    <ap-coincidencias-del-alta [expediente]="expediente()" />
    @if (conCoincidencia()) { <p class="nota">{{ t.ficha.reservaCribado }}</p> }
    @if (editable() && porCribar()) {
      <ap-error-de-envio [error]="error()" />
      <ap-boton variante="primario" icono="escudo" [cargando]="cribando()" [deshabilitado]="cribando()" (pulsado)="cribar()">{{ t.ficha.pedirCribado }}</ap-boton>
    }
  `,
  styles: `
    :host { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s3); justify-items: start; }
    .titulo { font: var(--t-titulo-3); margin: 0; }
    .subtitulo { font: var(--t-cuerpo-fuerte); margin: 0; }
    .nota { color: var(--text-2); margin: 0; font: var(--t-cuerpo-chico); }
    .fila { margin: 0; }
    ul { list-style: none; width: 100%; margin: 0; padding: 0; display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s2); }
    li { display: flex; flex-wrap: wrap; align-items: center; gap: var(--s2) var(--s3); }
  `,
})
export class SeccionDeCribado {
  readonly expediente = input.required<ExpedienteDeSocio>()
  readonly editable = input(true)
  /** El expediente como quedó; vacío si hay que volver a pedirlo. */
  readonly cambio = output<ExpedienteDeSocio | undefined>()

  private readonly acciones = accionesDeExpediente()
  protected readonly t = t
  protected readonly tono = TONO
  protected readonly cribando = signal(false)
  protected readonly error = signal<Rechazo | null>(null)
  protected readonly porCribar = computed(() => !this.expediente().cribado || !!this.expediente().beneficiarios?.some((b) => !b.resultadoCribado))
  protected readonly conCoincidencia = computed(() =>
    [this.expediente().cribado?.resultado, ...(this.expediente().beneficiarios ?? []).map((b) => b.resultadoCribado)].some((r) => r && r !== 'SIN_COINCIDENCIA'),
  )

  async cribar(): Promise<void> {
    if (this.cribando()) return
    this.cribando.set(true)
    this.error.set(null)
    try {
      this.cambio.emit(await this.acciones.solicitarCribado(this.expediente().socioId))
    } catch (e) {
      this.error.set(traducirRechazo(e))
    } finally {
      this.cribando.set(false)
    }
  }
}
