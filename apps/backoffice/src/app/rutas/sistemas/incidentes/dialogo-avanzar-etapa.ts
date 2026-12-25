import { ChangeDetectionStrategy, Component, computed, input, model, output, signal } from '@angular/core'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import type { EstadoDeIncidenteOperativo, IncidenteOperativo } from 'clientes/angular/auditoria'
import { etapaSiguiente, gestionDeIncidentes, NOMBRE_DE_ETAPA, rechazoDe, type Etapa, type RechazoDeIncidente } from '../dominio/gestion-de-incidentes'
import type { Incidente } from '../dominio/puertos'

/**
 * CU-159 · Move an incident to its next stage. The stage the person saw travels as `desde`: if someone else moved it,
 * the server answers 409 and this dialog keeps what was typed. Post mortem asks for the root cause; its refusal from
 * the server lands on that field.
 */
@Component({
  selector: 'ap-dialogo-avanzar-etapa',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AreaDeTexto, Dialogo, ErrorDeEnvio],
  template: `
    @if (hacia(); as destino) {
      <ap-dialogo [titulo]="'Pasar a ' + nombre(destino)" [textoDeConfirmar]="enviando() ? 'Guardando…' : 'Pasar a ' + nombre(destino)" [cargando]="enviando()" [confirmarDeshabilitado]="!valido() || enviando()" [puedeDescartar]="puedeCerrar" [hayCambiosSinGuardar]="!!nota()" [(abierto)]="abierto" (confirmar)="avanzar()" (cancelar)="abierto.set(false)">
        <p class="contexto">{{ incidente().titulo }} · hoy en <strong>{{ incidente().etapa }}</strong></p>
        <div class="campos">
          <ap-area-de-texto etiqueta="Nota del paso" [(valor)]="nota" [maximo]="1000" [deshabilitado]="enviando()" ayuda="Qué se hizo. Queda en la bitácora. Mínimo 5 caracteres." />
          @if (destino === 'POST_MORTEM') {
            <ap-area-de-texto etiqueta="Causa raíz" [(valor)]="causaRaiz" [maximo]="4000" [deshabilitado]="enviando()" ayuda="Obligatoria para el post mortem. Mínimo 10 caracteres." [error]="errorDeCausa()" />
            <ap-area-de-texto etiqueta="Acciones correctivas (opcional)" [(valor)]="acciones" [maximo]="4000" [deshabilitado]="enviando()" />
          }
        </div>
        <ap-error-de-envio [error]="errorGeneral()" />
      </ap-dialogo>
    }
  `,
  styles: `
    .contexto { margin: 0 0 var(--s3); font: var(--t-cuerpo-chico); color: var(--text-2); overflow-wrap: anywhere; }
    .campos { display: grid; gap: var(--s4); }
  `,
})
export class DialogoAvanzarEtapa {
  readonly incidente = input.required<Incidente>()
  readonly abierto = model(false)
  readonly avanzado = output<IncidenteOperativo>()

  protected readonly nota = signal('')
  protected readonly causaRaiz = signal('')
  protected readonly acciones = signal('')
  protected readonly enviando = signal(false)
  protected readonly rechazo = signal<RechazoDeIncidente | null>(null)
  protected readonly puedeCerrar = () => !this.enviando()
  protected readonly hacia = computed(() => etapaSiguiente(this.incidente().etapaCodigo))
  protected readonly valido = computed(
    () => this.nota().trim().length >= 5 && (this.hacia() !== 'POST_MORTEM' || this.causaRaiz().trim().length >= 10),
  )
  protected readonly errorDeCausa = computed(() => (this.rechazo()?.campo === 'causaRaiz' ? this.rechazo()?.mensaje : undefined))
  protected readonly errorGeneral = computed(() => (this.rechazo() && !this.rechazo()?.campo ? this.rechazo() : null))
  private readonly gestion = gestionDeIncidentes()

  protected nombre(etapa: Etapa): string {
    return NOMBRE_DE_ETAPA[etapa]
  }

  async avanzar(): Promise<void> {
    const hacia = this.hacia()
    if (!hacia || !this.valido() || this.enviando()) return
    this.enviando.set(true)
    this.rechazo.set(null)
    try {
      const causa = this.causaRaiz().trim()
      const acciones = this.acciones().trim()
      const movido = await this.gestion.avanzar(this.incidente().id, {
        desde: this.incidente().etapaCodigo as EstadoDeIncidenteOperativo,
        hacia: hacia as EstadoDeIncidenteOperativo,
        nota: this.nota().trim(),
        ...(hacia === 'POST_MORTEM' && causa ? { causaRaiz: causa } : {}),
        ...(hacia === 'POST_MORTEM' && acciones ? { accionesCorrectivas: acciones } : {}),
      })
      this.avanzado.emit(movido)
      this.nota.set('')
      this.causaRaiz.set('')
      this.acciones.set('')
      this.abierto.set(false)
    } catch (e) {
      this.rechazo.set(rechazoDe(e))
    } finally {
      this.enviando.set(false)
    }
  }
}
