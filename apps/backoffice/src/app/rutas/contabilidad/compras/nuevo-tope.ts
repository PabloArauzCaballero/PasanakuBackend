import { ChangeDetectionStrategy, Component, computed, input, output, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { Campo } from '@aportaya/ui/campo/campo'
import { aCadenaDelContrato, CampoMonto } from '@aportaya/ui/campo-monto/campo-monto'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import { vacios } from '../dominio/cu102-altas'
import { crearPropuestaDeTope, type TopeDeCompra } from '../dominio/cu211-tope'
import { crearFormulario } from './formulario'

/** CU-211 · Proponer desde qué importe una compra lleva dos aprobaciones. No rige hasta que otra persona lo confirme. */
@Component({
  selector: 'ap-nuevo-tope',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, AreaDeTexto, Campo, CampoMonto, Dialogo, ErrorDeEnvio],
  template: `
    <ap-dialogo titulo="Proponer desde qué importe" textoDeConfirmar="Proponer" [cargando]="f.enviando()" [abierto]="true" [hayCambiosSinGuardar]="sucio()" (abiertoChange)="cerrar($event)" (confirmar)="enviar()" (cancelar)="cerrar(false)">
      <p>Desde este importe, una compra necesita que la apruebe otra persona más. Empieza a regir cuando alguien distinto de vos lo confirme, y no cambia las compras que ya están en curso.</p>
      @if (textoDeLoQueCancela(); as texto) { <ap-alerta tono="aviso" titulo="Cancela lo programado">Al confirmarse, esto cancela {{ texto }}.</ap-alerta> }
      <ap-error-de-envio [error]="f.errorDeEnvio()" />
      <div class="campos">
        <ap-campo-monto etiqueta="Desde qué importe" [(valor)]="monto" [error]="f.errores()['monto']" />
        <ap-campo etiqueta="Desde qué día" tipo="date" [(valor)]="desde" [error]="f.errores()['desde']" />
        <ap-area-de-texto etiqueta="Motivo" [(valor)]="motivo" [error]="f.errores()['motivo']" [maximo]="300" />
      </div>
    </ap-dialogo>
  `,
  styles: `.campos { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s3); margin-top: var(--s3); }`,
})
export class NuevoTope {
  /** El programado que se cancela, tal como lo ve quien propone: el servidor rechaza si ya no es ese. */
  readonly cancela = input<TopeDeCompra | null>(null)
  readonly textoDeLoQueCancela = input<string | null>(null)
  /** Solo tras el 2xx del servidor. */
  readonly propuesto = output<void>()
  readonly cerrado = output<void>()
  protected readonly monto = signal('')
  protected readonly desde = signal('')
  protected readonly motivo = signal('')
  private readonly montoDelContrato = computed(() => aCadenaDelContrato(this.monto()))
  protected readonly sucio = computed(() => [this.monto(), this.desde(), this.motivo()].some((v) => v.trim() !== ''))
  private readonly proponer = crearPropuestaDeTope()
  protected readonly f = crearFormulario(() => {
    const monto = this.montoDelContrato()
    return {
      ...vacios({ desde: this.desde(), motivo: this.motivo() }, { desde: 'Elegí desde qué día.', motivo: 'Escribí por qué se cambia.' }),
      ...(!monto || /^[0.]+$/.test(monto) ? { monto: 'Escribí un importe mayor que cero, como 5.000,00.' } : {}),
    }
  })

  protected cerrar(abierto: boolean): void {
    if (!abierto && !this.f.enviando()) this.cerrado.emit()
  }

  protected enviar(): void {
    const cancela = this.cancela()
    this.f.enviar(
      () => this.proponer({ monto: this.montoDelContrato()!, vigenteDesde: this.desde(), motivo: this.motivo().trim(), ...(cancela ? { cancelaTopeId: cancela.topeId } : {}) }),
      () => this.propuesto.emit(),
    )
  }
}
