import { ChangeDetectionStrategy, Component, computed, model, output, signal } from '@angular/core'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { Campo } from '@aportaya/ui/campo/campo'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import { GrupoRadio, type OpcionDeRadio } from '@aportaya/ui/grupo-radio/grupo-radio'
import type { IncidenteOperativo, SeveridadDeIncidenteOperativo } from 'clientes/angular/auditoria'
import { gestionDeIncidentes, rechazoDe, type RechazoDeIncidente } from '../dominio/gestion-de-incidentes'

const SEVERIDADES: OpcionDeRadio[] = [
  { valor: 'SEV1', texto: 'SEV-1 · crítica', detalle: 'Se cayó algo que mueve plata o la mayoría no puede operar.' },
  { valor: 'SEV2', texto: 'SEV-2 · alta', detalle: 'Una función importante falla o está muy lenta para muchas personas.' },
  { valor: 'SEV3', texto: 'SEV-3 · menor', detalle: 'Afecta a pocas personas o tiene un camino alternativo.' },
]

/**
 * CU-159 · Declare an operational incident. The native `ap-dialogo` gives focus trap, `Escape` and focus return. The
 * button locks while sending (no double submit); on failure everything typed stays and the refusal is shown. Bounds
 * mirror the contract so the common mistakes are caught before the round trip, but the server still decides.
 */
@Component({
  selector: 'ap-formulario-declarar-incidente',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AreaDeTexto, Campo, Dialogo, ErrorDeEnvio, GrupoRadio],
  template: `
    <ap-dialogo titulo="Declarar un incidente" [textoDeConfirmar]="enviando() ? 'Declarando…' : 'Declarar incidente'" [cargando]="enviando()" [confirmarDeshabilitado]="enviando()" [puedeDescartar]="puedeCerrar" [hayCambiosSinGuardar]="hayCambios()" [(abierto)]="abierto" (confirmar)="declarar()" (cancelar)="abierto.set(false)">
      <div class="campos">
        <ap-campo etiqueta="Título" [(valor)]="titulo" [deshabilitado]="enviando()" ayuda="Qué pasa, en una frase. Entre 5 y 160 caracteres." [error]="errorDe('titulo')" />
        <div class="grupo">
          <ap-grupo-radio etiqueta="Severidad" [opciones]="severidades" [(elegido)]="severidad" />
          @if (errorDe('severidad'); as e) { <p class="error" role="alert">{{ e }}</p> }
        </div>
        <ap-campo etiqueta="Sistema afectado" [(valor)]="sistema" [deshabilitado]="enviando()" ayuda="Por ejemplo: aportes, entregas, kong." [error]="errorDe('sistema')" />
        <ap-campo etiqueta="Personas afectadas (estimado)" tipo="number" modoDeEntrada="numeric" [(valor)]="impacto" [deshabilitado]="enviando()" [error]="errorDe('impacto')" />
        <ap-area-de-texto etiqueta="Descripción" [(valor)]="descripcion" [maximo]="4000" [deshabilitado]="enviando()" ayuda="Qué se observa y desde cuándo. Sin datos de personas." [error]="errorDe('descripcion')" />
      </div>
      <ap-error-de-envio [error]="rechazo()" />
    </ap-dialogo>
  `,
  styles: `.campos { display: grid; gap: var(--s4); } .grupo { display: grid; gap: var(--s1); } .error { margin: 0; font: var(--t-ayuda); color: var(--err-texto); }`,
})
export class FormularioDeclararIncidente {
  readonly abierto = model(false)
  readonly declarado = output<IncidenteOperativo>()

  protected readonly severidades = SEVERIDADES
  protected readonly titulo = signal('')
  protected readonly severidad = signal<string | null>(null)
  protected readonly sistema = signal('')
  protected readonly impacto = signal('0')
  protected readonly descripcion = signal('')
  protected readonly enviando = signal(false)
  protected readonly intentado = signal(false)
  protected readonly rechazo = signal<RechazoDeIncidente | null>(null)
  protected readonly puedeCerrar = () => !this.enviando()
  private readonly gestion = gestionDeIncidentes()

  private readonly problemas = computed(() => {
    const p: Record<string, string> = {}
    const titulo = this.titulo().trim()
    if (titulo.length < 5 || titulo.length > 160) p['titulo'] = 'Escribí un título de 5 a 160 caracteres.'
    if (this.sistema().trim().length < 2 || this.sistema().trim().length > 60) p['sistema'] = 'Indicá el sistema (2 a 60 caracteres).'
    if (!/^\d{1,8}$/.test(this.impacto().trim())) p['impacto'] = 'Usá un número entero, 0 si no se sabe.'
    if (this.descripcion().trim().length < 10) p['descripcion'] = 'Describí el incidente en al menos 10 caracteres.'
    if (this.severidad() === null) p['severidad'] = 'Elegí la severidad.'
    return p
  })
  protected readonly valido = computed(() => Object.keys(this.problemas()).length === 0)
  protected readonly hayCambios = computed(() => !!(this.titulo() || this.sistema() || this.descripcion()))

  /** A field error shows once the person tried to send, not while they are still typing for the first time. */
  protected errorDe(campo: string): string | undefined {
    return this.intentado() ? this.problemas()[campo] : undefined
  }

  async declarar(): Promise<void> {
    this.intentado.set(true)
    if (!this.valido() || this.enviando()) return
    this.enviando.set(true)
    this.rechazo.set(null)
    try {
      const nuevo = await this.gestion.declarar({
        titulo: this.titulo().trim(),
        severidad: this.severidad() as SeveridadDeIncidenteOperativo,
        sistemaAfectado: this.sistema().trim(),
        descripcion: this.descripcion().trim(),
        impactoUsuarios: Number(this.impacto().trim()),
      })
      this.declarado.emit(nuevo)
      this.titulo.set('')
      this.sistema.set('')
      this.descripcion.set('')
      this.impacto.set('0')
      this.severidad.set(null)
      this.intentado.set(false)
      this.abierto.set(false)
    } catch (e) {
      this.rechazo.set(rechazoDe(e))
    } finally {
      this.enviando.set(false)
    }
  }
}
