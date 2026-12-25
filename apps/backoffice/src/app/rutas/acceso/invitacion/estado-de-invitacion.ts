import { ChangeDetectionStrategy, Component, computed, input, linkedSignal, signal } from '@angular/core'
import { finalize } from 'rxjs'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { Boton } from '@aportaya/ui/boton/boton'
import { CabeceraDeSeccion } from '@aportaya/ui/cabecera-de-seccion/cabecera-de-seccion'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import { Esqueleto } from '@aportaya/ui/esqueleto/esqueleto'
import { EstadoDeError } from '@aportaya/ui/estado-de-error/estado-de-error'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { invitacionDeOperador, PRESENTACION, reenviadorDeInvitacion } from '../dominio/invitacion-de-operador'

/**
 * CU-197 · En la ficha de un operador que todavía no entró: si su invitación salió y el botón para mandar otra. El destino es
 * siempre el correo registrado y se muestra enmascarado. El servidor manda: la espera entre envíos y el tope del día.
 */
@Component({
  selector: 'ap-estado-de-invitacion',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, AreaDeTexto, Boton, CabeceraDeSeccion, ChipEstado, Dialogo, Esqueleto, EstadoDeError, Fecha],
  template: `
    <section aria-labelledby="titulo-invitacion">
      <ap-cabecera-de-seccion idTitulo="titulo-invitacion" icono="enviar" titulo="Invitación por correo" />
      @if (estado(); as e) {
        <div class="linea" aria-live="polite">
          <ap-chip-estado [tono]="vista()!.tono">{{ vista()!.texto }}</ap-chip-estado>
          @if (e.destinoEnmascarado) { <span>{{ e.destinoEnmascarado }}</span> }
          @if (e.enviadaEn) { <span>Salió el <ap-fecha [iso]="e.enviadaEn" /></span> }
          @if (e.venceEn && e.estado !== 'ACEPTADA') { <span>{{ e.estado === 'VENCIDA' ? 'Venció' : 'Vence' }} el <ap-fecha [iso]="e.venceEn" /></span> }
        </div>
        <p>{{ vista()!.explicacion }}</p>
        @if (gestiona() && e.estado !== 'ACEPTADA') {
          <ap-boton variante="secundario" icono="enviar" [deshabilitado]="!e.puedeReenviar" (pulsado)="abrir()">{{ e.estado === 'SIN_INVITACION' ? 'Mandar invitación' : 'Mandar otra invitación' }}</ap-boton>
          @if (!e.puedeReenviar && e.reenviarDesde) { <p class="sub">Vas a poder mandar otra desde el <ap-fecha [iso]="e.reenviarDesde" />.</p> }
        }
      } @else if (recurso.error()) {
        <ap-estado-de-error titulo="No pudimos ver el estado de la invitación." mensaje="Probá de nuevo en un momento." (reintentar)="recurso.reload()" />
      } @else {
        <ap-esqueleto [lineas]="2" etiqueta="Revisando la invitación" />
      }
    </section>
    <ap-dialogo titulo="Mandar otra invitación" [textoDeConfirmar]="enviando() ? 'Enviando…' : 'Mandar'" [cargando]="enviando()" [confirmarDeshabilitado]="enviando()" [puedeDescartar]="puedeCerrar" [(abierto)]="abierto" (confirmar)="reenviar()" (cancelar)="abierto.set(false)">
      <p>Va al correo registrado de la persona. El enlace anterior deja de servir.</p>
      <ap-area-de-texto etiqueta="Motivo (queda en la auditoría)" ayuda="Entre 5 y 200 caracteres." [maximo]="200" [(valor)]="motivo" [error]="errorMotivo()" [deshabilitado]="enviando()" />
      @if (error(); as e) { <ap-alerta tono="error">{{ e }}</ap-alerta> }
    </ap-dialogo>
  `,
  styles: `
    section { display: grid; gap: var(--s2); justify-items: start; min-width: 0; }
    .linea { display: flex; flex-wrap: wrap; align-items: center; gap: var(--s2) var(--s4); font: var(--t-cuerpo-chico); color: var(--text-2); overflow-wrap: anywhere; }
    p { margin: 0; font: var(--t-cuerpo-chico); color: var(--text-2); }
    .sub { color: var(--text-3); }
  `,
})
export class EstadoDeInvitacion {
  private readonly mandar = reenviadorDeInvitacion()
  readonly usuarioId = input.required<string>()
  readonly gestiona = input(false)

  protected readonly recurso = invitacionDeOperador(this.usuarioId)
  /** Lo último que dijo el servidor: la lectura o la respuesta del reenvío. */
  protected readonly estado = linkedSignal(() => (this.recurso.hasValue() ? this.recurso.value() : undefined))
  protected readonly vista = computed(() => (this.estado() ? PRESENTACION[this.estado()!.estado] : undefined))
  protected readonly abierto = signal(false)
  protected readonly motivo = signal('')
  protected readonly enviando = signal(false)
  protected readonly error = signal<string | null>(null)
  protected readonly errorMotivo = signal<string | undefined>(undefined)
  protected readonly puedeCerrar = () => !this.enviando()

  protected abrir(): void {
    this.motivo.set('')
    this.error.set(null)
    this.errorMotivo.set(undefined)
    this.abierto.set(true)
  }

  protected reenviar(): void {
    if (this.enviando()) return
    const motivo = this.motivo().trim()
    this.errorMotivo.set(motivo.length < 5 ? 'Escribí el motivo: al menos 5 caracteres.' : undefined)
    if (this.errorMotivo()) return
    this.enviando.set(true)
    this.error.set(null)
    this.mandar(this.usuarioId(), motivo).pipe(finalize(() => this.enviando.set(false))).subscribe({
      next: (e) => { this.estado.set(e); this.abierto.set(false) },
      error: (e: ErrorTraducido) => this.error.set(e.mensaje),
    })
  }
}
