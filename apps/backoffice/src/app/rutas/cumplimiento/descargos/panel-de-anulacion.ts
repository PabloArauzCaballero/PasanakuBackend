import { ChangeDetectionStrategy, Component, effect, input, output, signal, untracked } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { Boton } from '@aportaya/ui/boton/boton'
import { DialogoDeConfirmacion } from '@aportaya/ui/dialogo-de-confirmacion/dialogo-de-confirmacion'
import { Esqueleto } from '@aportaya/ui/esqueleto/esqueleto'
import { EstadoDeError } from '@aportaya/ui/estado-de-error/estado-de-error'
import { formatearFecha } from '@aportaya/ui/fecha/fecha'
import type { Observable } from 'rxjs'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { senalDeRed } from '../../../nucleo/senal-de-red'
import { traducirError } from '../compartido/errores-de-cumplimiento'
import { crearAnulacion, MAX_MOTIVO_DE_ANULACION, rechazoDeAnulacion, type EstadoDeAnulacion } from './dominio/anulaciones'
import { textosDescargos } from './textos'
import { textosAnulacion } from './textos-anulacion'

type Carga = { tipo: 'cargando' } | { tipo: 'lista'; estado: EstadoDeAnulacion } | { tipo: 'error'; error: ErrorTraducido }

/**
 * R-GAR-32 · proponer, confirmar o descartar la anulación de un expediente ya leído. «Confirmar» solo se ofrece sobre la
 * propuesta de otra persona; los botones se bloquean mientras viaja y el motivo escrito se conserva ante un fallo.
 */
@Component({
  selector: 'ap-panel-de-anulacion',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, AreaDeTexto, Boton, DialogoDeConfirmacion, Esqueleto, EstadoDeError],
  styleUrl: './descargos.css',
  template: `
    <section class="tarjeta" aria-labelledby="t-anular">
      <h2 id="t-anular">{{ t.titulo }}</h2>
      <p class="aviso">{{ t.panel.consecuencia }}</p>
      @if (sinRed()) { <ap-alerta tono="aviso">{{ sinConexion }}</ap-alerta> }
      @if (aviso(); as a) { <ap-alerta tono="error" role="alert">{{ a }}</ap-alerta> }
      @let c = carga();
      @switch (c.tipo) {
        @case ('cargando') { <ap-esqueleto [lineas]="3" [etiqueta]="t.panel.cargando" /> }
        @case ('error') { <ap-estado-de-error [titulo]="t.panel.errorTitulo" [mensaje]="c.error.mensaje" [trazaId]="c.error.trazaId" (reintentar)="cargar()" /> }
        @case ('lista') {
          @if (c.estado.anulado) {
            <ap-alerta tono="info">{{ t.panel.anulado }}</ap-alerta>
          } @else {
            @if (c.estado.impedimento; as i) { <ap-alerta tono="info">{{ t.panel.impedimentos[i] }}</ap-alerta> }
            @if (c.estado.propuesta; as p) {
              <h3>{{ t.panel.propuesta }}</h3>
              <p class="texto">{{ p.motivo }}</p>
              <p class="aviso">{{ t.panel.propuestaEl(fecha(p.propuestaEn)) }} @if (p.esMia) { {{ t.panel.esMia }} }</p>
              <div class="acciones">
                @if (!p.esMia && !c.estado.impedimento) {
                  <ap-boton variante="peligro" [deshabilitado]="enviando()" (click)="confirmando.set(true)">{{ t.panel.confirmar }}</ap-boton>
                }
                <ap-boton [deshabilitado]="enviando()" (click)="rechazar(p.propuestaId)">{{ p.esMia ? t.panel.retirar : t.panel.rechazar }}</ap-boton>
              </div>
              @if (!p.esMia && !c.estado.impedimento) {
                <ap-dialogo-de-confirmacion [titulo]="t.panel.pregunta" [descripcion]="t.panel.consecuencia" [textoDeConfirmar]="t.panel.confirmar" [textoDeCancelar]="t.panel.cancelar" [destructivo]="true" [cargando]="enviando()" [abierto]="confirmando()" (abiertoChange)="$event || confirmando.set(false)" (confirmar)="confirmar(p.propuestaId)" />
              }
            } @else if (!c.estado.impedimento) {
              <form (submit)="$event.preventDefault(); proponer()" novalidate>
                <ap-area-de-texto [etiqueta]="t.panel.motivo" [ayuda]="t.panel.motivoAyuda" [maximo]="maximo" [error]="errorDeMotivo()" [deshabilitado]="enviando()" [(valor)]="motivo" />
                <div class="acciones">
                  <ap-boton variante="primario" tipo="submit" icono="enviar" [cargando]="enviando()" [deshabilitado]="enviando()">{{ enviando() ? t.panel.proponiendo : t.panel.proponer }}</ap-boton>
                </div>
              </form>
            }
          }
        }
      }
    </section>
  `,
})
export class PanelDeAnulacion {
  readonly expedienteId = input.required<string>()
  /** Lo que hay que decir: ya quedó guardado. */
  readonly decidido = output<string>()
  protected readonly t = textosAnulacion
  protected readonly sinConexion = textosDescargos.detalle.sinConexion
  protected readonly maximo = MAX_MOTIVO_DE_ANULACION
  protected readonly fecha = (iso: string) => formatearFecha(iso)
  protected readonly sinRed = senalDeRed()
  private readonly anulacion = crearAnulacion()
  protected readonly carga = signal<Carga>({ tipo: 'cargando' })
  protected readonly motivo = signal('')
  protected readonly errorDeMotivo = signal<string | undefined>(undefined)
  protected readonly aviso = signal('')
  protected readonly enviando = signal(false)
  protected readonly confirmando = signal(false)

  constructor() {
    effect(() => {
      this.expedienteId()
      untracked(() => this.cargar())
    })
  }

  protected cargar(): void {
    this.carga.set({ tipo: 'cargando' })
    this.anulacion.consultar(this.expedienteId()).subscribe({
      next: (estado) => this.carga.set({ tipo: 'lista', estado }),
      error: (x: unknown) => this.carga.set({ tipo: 'error', error: traducirError(x) }),
    })
  }

  protected proponer(): void {
    const largo = this.motivo().trim().length
    this.errorDeMotivo.set(largo < 1 || largo > this.maximo ? this.t.errores.motivo : undefined)
    if (this.errorDeMotivo()) return
    this.enviar(this.anulacion.proponer(this.expedienteId(), this.motivo()), this.t.panel.propuesto)
  }

  protected confirmar(propuestaId: string): void {
    this.enviar(this.anulacion.confirmar(this.expedienteId(), propuestaId), this.t.panel.confirmado)
  }

  protected rechazar(propuestaId: string): void {
    this.enviar(this.anulacion.rechazar(this.expedienteId(), propuestaId), this.t.panel.rechazado)
  }

  private enviar(pedido: Observable<EstadoDeAnulacion>, recibo: string): void {
    if (this.enviando()) return
    this.enviando.set(true)
    this.aviso.set('')
    pedido.subscribe({
      next: () => {
        this.enviando.set(false)
        this.confirmando.set(false)
        this.decidido.emit(recibo)
      },
      error: (x: unknown) => {
        this.enviando.set(false)
        this.confirmando.set(false)
        const r = rechazoDeAnulacion(traducirError(x))
        if (r.campo) this.errorDeMotivo.set(r.mensaje)
        else this.aviso.set(r.mensaje)
        if (r.releer) this.cargar()
      },
    })
  }
}
