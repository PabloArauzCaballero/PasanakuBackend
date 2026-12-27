import { ChangeDetectionStrategy, Component, computed, model, output, signal } from '@angular/core'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { Campo } from '@aportaya/ui/campo/campo'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import { GrupoRadio } from '@aportaya/ui/grupo-radio/grupo-radio'
import { EntradaEnlaceSinAppEnum as SinApp } from 'clientes/angular/publicidad/model/entradaEnlace'
import { accionesDeEnlace, finDelDia, repartirRechazo, type Enlace, type RechazoDeEnlace } from '../dominio/cu185-enlaces'
import { textosEnlaces } from '../textos'

const t = textosEnlaces

/** CU-185 · Alta de un enlace: nombre, destino, último día y motivo. Cada rechazo del servidor sale en su campo y no se borra nada. */
@Component({
  selector: 'ap-formulario-de-enlace',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AreaDeTexto, Campo, Dialogo, ErrorDeEnvio, GrupoRadio],
  template: `
    <ap-dialogo [titulo]="t.nuevo" [textoDeConfirmar]="t.crear" [(abierto)]="abierto" [cargando]="guardando()" [hayCambiosSinGuardar]="sucio()" (confirmar)="guardar()" (cancelar)="abierto.set(false)">
      <div class="formulario">
        <ap-campo [etiqueta]="t.nombre" [ayuda]="t.ayudaNombre" [(valor)]="nombre" [error]="errorDeNombre()" />
        <ap-campo [etiqueta]="t.destino" [ayuda]="t.ayudaDestino" marcador="https://" modoDeEntrada="url" autocompletar="off" [(valor)]="destino" [error]="rechazo().destino" />
        <ap-campo tipo="date" [etiqueta]="t.ultimoDia" [ayuda]="t.ayudaUltimoDia" [(valor)]="dia" [error]="rechazo().vence" />
        <ap-grupo-radio [etiqueta]="t.sinApp" [opciones]="t.opcionesSinApp" [(elegido)]="sinApp" />
        <ap-area-de-texto [etiqueta]="t.motivo" [ayuda]="t.ayudaMotivoDestino" [maximo]="300" [(valor)]="motivo" />
        <ap-error-de-envio [error]="rechazo().general ?? null" />
      </div>
    </ap-dialogo>
  `,
  styles: `.formulario { display: grid; gap: var(--s4); }`,
})
export class FormularioDeEnlace {
  private readonly acciones = accionesDeEnlace()
  protected readonly t = t
  readonly abierto = model(false)
  readonly creado = output<Enlace>()

  protected readonly nombre = signal('')
  protected readonly destino = signal('')
  protected readonly dia = signal('')
  protected readonly motivo = signal('')
  protected readonly sinApp = signal<string | null>(SinApp.Web)
  protected readonly intentado = signal(false)
  protected readonly guardando = signal(false)
  protected readonly rechazo = signal<RechazoDeEnlace>({})
  protected readonly sucio = computed(() => !!(this.nombre() || this.destino() || this.dia() || this.motivo()))
  protected readonly errorDeNombre = computed(() => (this.intentado() && this.nombre().trim().length < 3 ? t.nombreCorto : undefined))

  abrir(): void {
    for (const s of [this.nombre, this.destino, this.dia, this.motivo]) s.set('')
    this.sinApp.set(SinApp.Web)
    this.intentado.set(false)
    this.rechazo.set({})
    this.abierto.set(true)
  }

  protected async guardar(): Promise<void> {
    if (this.guardando()) return
    this.intentado.set(true)
    this.rechazo.set(this.destino().trim() ? {} : { destino: t.razones['VACIO'] })
    if (this.errorDeNombre() || this.rechazo().destino) return
    this.guardando.set(true)
    try {
      const enlace = await this.acciones.crear({
        nombre: this.nombre().trim(),
        destino: this.destino().trim(),
        venceEn: finDelDia(this.dia()),
        ...(this.sinApp() === SinApp.Tienda ? { sinApp: SinApp.Tienda } : {}),
        ...(this.motivo().trim() ? { motivo: this.motivo().trim() } : {}),
      })
      this.abierto.set(false)
      this.creado.emit(enlace)
    } catch (e) {
      this.rechazo.set(repartirRechazo(e))
    } finally {
      this.guardando.set(false)
    }
  }
}
