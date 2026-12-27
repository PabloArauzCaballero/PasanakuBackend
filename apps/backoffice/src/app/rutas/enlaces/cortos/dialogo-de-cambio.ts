import { ChangeDetectionStrategy, Component, computed, input, output, signal } from '@angular/core'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { Campo } from '@aportaya/ui/campo/campo'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import { GrupoRadio } from '@aportaya/ui/grupo-radio/grupo-radio'
import { EntradaDatosDeEnlaceSinAppEnum as SinApp } from 'clientes/angular/publicidad/model/entradaDatosDeEnlace'
import { EntradaEstadoDeEnlaceEstadoEnum as Estado } from 'clientes/angular/publicidad/model/entradaEstadoDeEnlace'
import { accionesDeEnlace, finDelDia, repartirRechazo, ultimoDia, type Enlace, type RechazoDeEnlace } from '../dominio/cu185-enlaces'
import { textosEnlaces } from '../textos'

const t = textosEnlaces
export type Cambio = 'datos' | 'destino' | 'pausa'

/**
 * Los tres cambios que se escriben en un diálogo: nombre y vencimiento, destino, y pausa. Manda la versión que la persona
 * estaba mirando al abrirlo; si otra persona cambió el enlace mientras tanto, el servidor lo rechaza y lo escrito se queda.
 */
@Component({
  selector: 'ap-dialogo-de-cambio',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AreaDeTexto, Campo, Dialogo, ErrorDeEnvio, GrupoRadio],
  template: `
    <ap-dialogo [titulo]="titulo()" [textoDeConfirmar]="confirmar()" [(abierto)]="abierto" [cargando]="guardando()" [hayCambiosSinGuardar]="sucio()" (confirmar)="guardar()" (cancelar)="abierto.set(false)">
      <div class="formulario">
        @switch (cambio()) {
          @case ('datos') {
            <ap-campo [etiqueta]="t.nombre" [ayuda]="t.ayudaNombre" [(valor)]="nombre" [error]="errorDeNombre()" />
            <ap-campo tipo="date" [etiqueta]="t.ultimoDia" [ayuda]="t.ayudaUltimoDia" [(valor)]="dia" [error]="rechazo().vence" />
            <ap-grupo-radio [etiqueta]="t.sinApp" [opciones]="t.opcionesSinApp" [(elegido)]="sinApp" />
          }
          @case ('destino') {
            <ap-campo [etiqueta]="t.destino" [ayuda]="t.ayudaDestino" marcador="https://" modoDeEntrada="url" autocompletar="off" [(valor)]="destino" [error]="rechazo().destino" />
            <ap-area-de-texto [etiqueta]="t.motivo" [ayuda]="t.ayudaMotivoDestino" [maximo]="300" [(valor)]="motivo" />
          }
          @case ('pausa') {
            <p>{{ t.ficha.pausarExplica }}</p>
            <ap-area-de-texto [etiqueta]="t.motivo" [maximo]="300" [(valor)]="motivo" [error]="rechazo().motivo" />
          }
        }
        <ap-error-de-envio [error]="rechazo().general ?? null" />
      </div>
    </ap-dialogo>
  `,
  styles: `
    .formulario { display: grid; gap: var(--s4); }
    p { margin: 0; }
  `,
})
export class DialogoDeCambio {
  private readonly acciones = accionesDeEnlace()
  protected readonly t = t
  readonly enlace = input.required<Enlace>()
  readonly guardado = output<{ enlace: Enlace; cambio: Cambio }>()

  protected readonly abierto = signal(false)
  protected readonly cambio = signal<Cambio>('datos')
  protected readonly nombre = signal('')
  protected readonly dia = signal('')
  protected readonly destino = signal('')
  protected readonly motivo = signal('')
  protected readonly sinApp = signal<string | null>(SinApp.Web)
  protected readonly intentado = signal(false)
  protected readonly guardando = signal(false)
  protected readonly rechazo = signal<RechazoDeEnlace>({})
  private readonly inicial = signal('')
  private version = 0

  private readonly escrito = () => JSON.stringify([this.nombre(), this.dia(), this.destino(), this.motivo(), this.sinApp()])
  protected readonly sucio = computed(() => this.escrito() !== this.inicial())
  protected readonly errorDeNombre = computed(() => (this.intentado() && this.nombre().trim().length < 3 ? t.nombreCorto : undefined))
  protected readonly titulo = computed(() => ({ datos: t.ficha.editar, destino: t.ficha.cambiarDestino, pausa: t.ficha.pausarTitulo })[this.cambio()])
  protected readonly confirmar = computed(() => (this.cambio() === 'pausa' ? t.ficha.pausar : this.cambio() === 'destino' ? t.ficha.cambiarDestino : 'Guardar'))

  abrir(cambio: Cambio): void {
    const e = this.enlace()
    this.version = e.version
    this.cambio.set(cambio)
    this.nombre.set(e.nombre)
    this.dia.set(ultimoDia(e.venceEn))
    this.destino.set('')
    this.motivo.set('')
    this.sinApp.set(e.sinApp ?? SinApp.Web)
    this.inicial.set(this.escrito())
    this.intentado.set(false)
    this.rechazo.set({})
    this.abierto.set(true)
  }

  private falta(): RechazoDeEnlace {
    if (this.cambio() === 'destino' && !this.destino().trim()) return { destino: t.razones['VACIO'] }
    if (this.cambio() === 'pausa' && !this.motivo().trim()) return { motivo: t.motivoObligatorio }
    return {}
  }

  private enviar(): Promise<Enlace> {
    const { enlaceId, venceEn } = this.enlace()
    const version = this.version
    const motivo = this.motivo().trim() || undefined
    if (this.cambio() === 'destino') return this.acciones.proponerDestino(enlaceId, { destino: this.destino().trim(), motivo, version })
    if (this.cambio() === 'pausa') return this.acciones.cambiarEstado(enlaceId, { estado: Estado.Pausado, motivo, version })
    // Si el día no cambió se manda el instante original: puede tener una hora que el selector de día no muestra.
    const vence = this.dia() === ultimoDia(venceEn) ? (venceEn ?? null) : finDelDia(this.dia())
    return this.acciones.editar(enlaceId, { nombre: this.nombre().trim(), venceEn: vence, sinApp: this.sinApp() === SinApp.Tienda ? SinApp.Tienda : SinApp.Web, version })
  }

  protected async guardar(): Promise<void> {
    if (this.guardando()) return
    this.intentado.set(true)
    this.rechazo.set(this.falta())
    if (Object.keys(this.rechazo()).length || (this.cambio() === 'datos' && this.errorDeNombre())) return
    this.guardando.set(true)
    try {
      const enlace = await this.enviar()
      this.abierto.set(false)
      this.guardado.emit({ enlace, cambio: this.cambio() })
    } catch (e) {
      this.rechazo.set(repartirRechazo(e))
    } finally {
      this.guardando.set(false)
    }
  }
}
