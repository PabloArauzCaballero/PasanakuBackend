import { ChangeDetectionStrategy, Component, model, output, signal } from '@angular/core'
import { DialogoDeMotivo } from '../../operacion/por-autorizar/dialogo-de-motivo'
import { textosPorAutorizar as T } from '../../operacion/por-autorizar/textos'
import { retiroDeReverso } from '../dominio/cu14-devoluciones'
import { errorLeido } from '../listado/paginas-por-numero'

/** Retirar un reverso que pidió quien mira: un envío por vez; si falla, se dice por qué sin perder lo escrito. */
@Component({
  selector: 'ap-retirar-pedido',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [DialogoDeMotivo],
  template: `<ap-dialogo-de-motivo [titulo]="t.retiro.titulo" [boton]="t.retiro.boton" [etiqueta]="t.retiro.motivo" [explica]="t.clases.reversos.alRechazar" [ocupado]="enviando()" [error]="error()" [abierto]="solicitud() !== null" (abiertoChange)="alCambiar($event)" (confirmar)="retirar($event)" />`,
})
export class RetirarPedido {
  /** La solicitud que se quiere retirar; `null` cierra. */
  readonly solicitud = model<string | null>(null)
  readonly retirado = output<void>()
  /** Se cerró después de un intento fallido: la lista puede estar vieja. */
  readonly abandonado = output<void>()
  private readonly enviar = retiroDeReverso()
  protected readonly t = T
  protected readonly enviando = signal(false)
  protected readonly error = signal<string | undefined>(undefined)

  protected alCambiar(abierto: boolean): void {
    if (abierto) return
    this.solicitud.set(null)
    if (this.error()) this.abandonado.emit()
    this.error.set(undefined)
  }

  protected async retirar(motivo: string): Promise<void> {
    const id = this.solicitud()
    if (!id || this.enviando()) return
    this.enviando.set(true)
    this.error.set(undefined)
    try {
      await this.enviar(id, motivo)
      if (this.solicitud() === id) this.solicitud.set(null)
      this.retirado.emit()
    } catch (e) {
      // Si se cerró mientras enviaba, ese error no es del pedido que se abra después: solo se refresca la lista.
      if (this.solicitud() === id) this.error.set(errorLeido(e).mensaje)
      else this.abandonado.emit()
    } finally {
      this.enviando.set(false)
    }
  }
}
