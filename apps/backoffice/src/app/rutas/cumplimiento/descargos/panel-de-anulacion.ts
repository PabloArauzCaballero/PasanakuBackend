import { ChangeDetectionStrategy, Component, computed, effect, input, output, signal, untracked } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { Boton } from '@aportaya/ui/boton/boton'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import { Esqueleto } from '@aportaya/ui/esqueleto/esqueleto'
import { EstadoDeError } from '@aportaya/ui/estado-de-error/estado-de-error'
import { formatearFecha } from '@aportaya/ui/fecha/fecha'
import type { Observable } from 'rxjs'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { senalDeRed } from '../../../nucleo/senal-de-red'
import { CampoDeFirma } from '../../sistemas/compartido/campo-de-firma'
import { FirmaAtada } from '../../sistemas/dominio/firma-atada'
import type { AtaduraDeDinero, MonedaDeStepUp } from '../../sistemas/dominio/paso-de-seguridad-v2'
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
  imports: [Alerta, AreaDeTexto, Boton, CampoDeFirma, Dialogo, Esqueleto, EstadoDeError],
  styleUrl: './descargos.css',
  template: `
    <section class="tarjeta" aria-labelledby="t-anular">
      <h2 id="t-anular">{{ t.titulo }}</h2>
      <p class="aviso">{{ t.panel.consecuencia }}</p>
      <ap-alerta tono="aviso">{{ t.panel.cuota }}</ap-alerta>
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
                  <ap-boton variante="peligro" [deshabilitado]="enviando()" (click)="abrirConfirmacion()">{{ t.panel.confirmar }}</ap-boton>
                }
                <ap-boton [deshabilitado]="enviando()" (click)="rechazar(p.propuestaId)">{{ p.esMia ? t.panel.retirar : t.panel.rechazar }}</ap-boton>
              </div>
              @if (!p.esMia && !c.estado.impedimento) {
                <ap-dialogo [titulo]="t.panel.pregunta" [textoDeConfirmar]="t.panel.confirmar" [textoDeCancelar]="t.panel.cancelar" [destructivo]="true" [cargando]="enviando()" [abierto]="confirmando()" (abiertoChange)="$event || confirmando.set(false)" (cancelar)="confirmando.set(false)" (confirmar)="confirmar(p.propuestaId)">
                  <p>{{ t.panel.consecuencia }}</p>
                  <p><strong>{{ t.panel.cuota }}</strong></p>
                  <ap-campo-de-firma [firma]="firma" [deshabilitado]="enviando()" [ayuda]="t.panel.firmaAyuda" (pedir)="firma.pedir(atadura())" />
                  @if (errorDelDialogo(); as e) { <ap-alerta tono="error" role="alert">{{ e }}</ap-alerta> }
                </ap-dialogo>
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
  /** El importe del expediente: lo que firma el segundo factor al confirmar. */
  readonly monto = input.required<{ monto: string; moneda: string }>()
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
  protected readonly errorDelDialogo = signal('')
  protected readonly firma = new FirmaAtada()
  protected readonly atadura = computed<AtaduraDeDinero>(() => ({
    acto: 'CONFIRMAR_ANULACION_DE_EXPEDIENTE',
    recurso: this.expedienteId(),
    monto: this.monto().monto,
    moneda: this.monto().moneda as MonedaDeStepUp,
  }))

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

  protected abrirConfirmacion(): void {
    this.firma.limpiar()
    this.errorDelDialogo.set('')
    this.confirmando.set(true)
  }

  /** Con el segundo factor. Un código rechazado o una respuesta que no llegó dejan el diálogo abierto para reintentar. */
  protected confirmar(propuestaId: string): void {
    if (this.enviando() || !this.firma.validar(this.t.errores.faltaCodigo)) return
    this.enviando.set(true)
    this.aviso.set('')
    this.errorDelDialogo.set('')
    const id = this.expedienteId()
    this.firma.firmar(this.atadura(), (evidencia) => this.anulacion.confirmar(id, propuestaId, evidencia)).subscribe({
      next: () => {
        this.firma.confirmada()
        this.enviando.set(false)
        this.confirmando.set(false)
        this.decidido.emit(this.t.panel.confirmado)
      },
      error: (x: unknown) => this.falloAlConfirmar(x),
    })
  }

  private falloAlConfirmar(x: unknown): void {
    this.enviando.set(false)
    const fin = this.firma.fallo(x, (e) => {
      const r = rechazoDeAnulacion(e)
      return { mensaje: r.mensaje, campo: r.campo === 'codigo' ? 'codigo' : undefined }
    }, this.t.errores.firmaLocal)
    if (fin.tipo === 'sinConfirmar') {
      this.errorDelDialogo.set(this.t.errores.sinConfirmar)
      return
    }
    if (this.firma.error() || this.firma.pidiendo()) return
    this.confirmando.set(false)
    this.aviso.set(fin.aviso ?? '')
    if (rechazoDeAnulacion(traducirError(x)).releer) this.cargar()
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
