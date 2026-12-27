import { ChangeDetectionStrategy, Component, computed, output, signal } from '@angular/core'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { claveDeIdempotencia } from '../../../nucleo/idempotencia.interceptor'
import { textosDeVotaciones, TIPOS } from './textos'
import { frenoDeVotaciones, MOTIVO_MAXIMO, MOTIVO_MINIMO, NO_SE_PUEDE_FRENAR, traducir, type Votacion } from '../dominio/cu63-votaciones'

/**
 * CU-63 · Detener una votación: dice qué pasa, exige el motivo y manda una sola vez. Ante un error queda abierto con lo
 * escrito; repetir el mismo motivo usa la misma clave, así un reintento no cuenta dos veces.
 */
@Component({
  selector: 'ap-dialogo-de-freno',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AreaDeTexto, Dialogo, ErrorDeEnvio],
  template: `
    <ap-dialogo [titulo]="t.detener" [textoDeConfirmar]="t.detener" [destructivo]="true" [(abierto)]="abierto" [cargando]="enviando()" [confirmarDeshabilitado]="vieja()" [hayCambiosSinGuardar]="motivo().trim().length > 0 && !vieja()" (confirmar)="confirmar()" (cancelar)="abierto.set(false)">
      <div class="campos">
        @if (votacion(); as v) { <p><strong>{{ v.grupoNombre }}</strong> · {{ tipos[v.tipo] }}</p> }
        <p>{{ t.pregunta }} {{ t.aviso }}</p>
        <ap-area-de-texto [etiqueta]="t.motivo" [ayuda]="t.motivoAyuda" [maximo]="maximo" [(valor)]="motivo" [deshabilitado]="enviando() || vieja()" [error]="intento() && !valido() ? t.faltaMotivo : undefined" />
        <ap-error-de-envio [error]="error()" />
      </div>
    </ap-dialogo>
  `,
  styles: `.campos { display: grid; gap: var(--s4); } p { margin: 0; overflow-wrap: anywhere; }`,
})
export class DialogoDeFreno {
  protected readonly t = textosDeVotaciones
  protected readonly tipos = TIPOS
  protected readonly maximo = MOTIVO_MAXIMO
  private readonly frenar = frenoDeVotaciones()
  readonly hecho = output<void>()
  /** Lo que se veía quedó viejo: otra persona la detuvo o ya terminó. */
  readonly desactualizada = output<void>()
  protected readonly abierto = signal(false)
  protected readonly votacion = signal<Votacion | null>(null)
  protected readonly motivo = signal('')
  protected readonly intento = signal(false)
  protected readonly enviando = signal(false)
  protected readonly error = signal<ErrorTraducido | null>(null)
  protected readonly vieja = computed(() => this.error()?.codigo === NO_SE_PUEDE_FRENAR)
  protected readonly valido = computed(() => this.motivo().trim().length >= MOTIVO_MINIMO)
  private clave = { motivo: '', valor: '' }

  abrir(v: Votacion): void {
    this.votacion.set(v)
    this.motivo.set('')
    this.intento.set(false)
    this.error.set(null)
    this.clave = { motivo: '', valor: '' }
    this.abierto.set(true)
  }

  protected async confirmar(): Promise<void> {
    const v = this.votacion()
    if (!v || this.enviando() || this.vieja()) return
    this.intento.set(true)
    if (!this.valido()) return
    const motivo = this.motivo().trim()
    if (this.clave.motivo !== motivo) this.clave = { motivo, valor: claveDeIdempotencia() }
    this.enviando.set(true)
    this.error.set(null)
    try {
      await this.frenar(v.acuerdoId, this.clave.valor, motivo)
      this.motivo.set('')
      this.abierto.set(false)
      this.hecho.emit()
    } catch (e) {
      this.error.set(traducir(e))
      if (this.vieja()) this.desactualizada.emit()
    } finally {
      this.enviando.set(false)
    }
  }
}
