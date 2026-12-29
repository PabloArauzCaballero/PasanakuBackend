import { ChangeDetectionStrategy, Component, computed, input, output, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { Boton } from '@aportaya/ui/boton/boton'
import { Campo } from '@aportaya/ui/campo/campo'
import { DialogoDeConfirmacion } from '@aportaya/ui/dialogo-de-confirmacion/dialogo-de-confirmacion'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import { conNombreLegible, validarBorrado, type DetalleDeDerecho, type EntradaBorradoDeDatos, type ErroresDeBorrado } from '../dominio/cu07-derechos'
import { textosDerechos } from './textos'

const T = textosDerechos.borrado
/** Hoy en La Paz: la última actividad no puede ser posterior. */
const hoyEnLaPaz = () => new Intl.DateTimeFormat('en-CA', { timeZone: 'America/La_Paz' }).format(new Date())

/** Presentacional · las dos firmas de un borrado: una persona lo propone, otra lo confirma o lo descarta (R-SEG-23). */
@Component({
  selector: 'ap-borrado-de-datos',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, AreaDeTexto, Boton, Campo, DialogoDeConfirmacion, Fecha],
  styleUrl: './derechos.css',
  template: `
    @let d = pedido();
    @if (d.borradoAprobado) {
      <ap-alerta tono="info">{{ t.aprobado }}</ap-alerta>
    } @else if (d.motivoDelBorrado) {
      <ap-alerta tono="aviso">{{ d.propuestoPorVos ? t.espera : t.revisar }}</ap-alerta>
    } @else {
      <p class="detalle">{{ t.explicacion }} {{ t.verificar }}</p>
      <form novalidate (submit)="$event.preventDefault(); enviarPropuesta()">
        <div class="fecha"><ap-campo tipo="date" [etiqueta]="t.fecha" [ayuda]="t.fechaAyuda" [valor]="fecha()" (valorChange)="fecha.set($event)" [error]="errores().fecha" [deshabilitado]="enviando()" /></div>
        <ap-area-de-texto [etiqueta]="t.motivo" [ayuda]="t.motivoAyuda" [maximo]="500" [error]="errores().motivo" [deshabilitado]="enviando()" [(valor)]="motivo" />
        <div class="acciones"><ap-boton variante="primario" tipo="submit" [cargando]="enviando()" [deshabilitado]="enviando()">{{ t.proponer }}</ap-boton></div>
      </form>
    }
    @if (d.motivoDelBorrado) {
      <p class="texto">«{{ d.motivoDelBorrado }}»</p>
      @if (d.ultimaActividad) { <p class="detalle">{{ t.fecha }}: <ap-fecha [iso]="d.ultimaActividad" [conHora]="false" /></p> }
      <h3 id="t-guardados">{{ t.seGuarda }}</h3>
      @if (d.retenidoPorLey.length) {
        <ul class="guardados" aria-labelledby="t-guardados">@for (r of d.retenidoPorLey; track r) { <li>{{ legible(r) }}</li> }</ul>
      } @else { <p class="detalle">{{ t.nadaQueGuardar }}</p> }
    }
    @if (!d.borradoHabilitado && !d.borradoAprobado) { <ap-alerta tono="aviso">{{ t.apagado }}</ap-alerta> }
    @if (porConfirmar()) {
      <div class="acciones">
        @if (d.borradoHabilitado) { <ap-boton variante="peligro" [cargando]="enviando()" [deshabilitado]="enviando()" (pulsado)="preguntando.set(true)">{{ t.confirmar }}</ap-boton> }
        <ap-boton [deshabilitado]="enviando()" (pulsado)="descartar.emit()">{{ t.descartar }}</ap-boton>
      </div>
      @if (d.borradoHabilitado) { <ap-dialogo-de-confirmacion [titulo]="t.pregunta" [descripcion]="t.consecuencia" [textoDeConfirmar]="t.confirmar" [destructivo]="true" [cargando]="enviando()" [(abierto)]="preguntando" (confirmar)="preguntando.set(false); confirmar.emit()" /> }
    }
  `,
})
export class BorradoDeDatos {
  readonly pedido = input.required<DetalleDeDerecho>()
  readonly enviando = input(false)
  readonly proponer = output<EntradaBorradoDeDatos>()
  readonly confirmar = output<void>()
  readonly descartar = output<void>()
  protected readonly t = T
  protected readonly legible = conNombreLegible
  protected readonly fecha = signal('')
  protected readonly motivo = signal('')
  protected readonly errores = signal<ErroresDeBorrado>({})
  protected readonly preguntando = signal(false)
  protected readonly porConfirmar = computed(() => {
    const d = this.pedido()
    return Boolean(d.motivoDelBorrado) && !d.borradoAprobado && !d.propuestoPorVos
  })

  protected enviarPropuesta(): void {
    if (this.enviando()) return
    this.errores.set(validarBorrado(this.fecha(), this.motivo(), hoyEnLaPaz()))
    if (Object.keys(this.errores()).length === 0) this.proponer.emit({ ultimaActividad: this.fecha(), motivo: this.motivo().trim() })
  }
}
