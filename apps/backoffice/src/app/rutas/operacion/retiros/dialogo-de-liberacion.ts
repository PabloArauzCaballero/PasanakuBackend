import { ChangeDetectionStrategy, Component, computed, input, linkedSignal, model, output } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { Casilla } from '@aportaya/ui/casilla/casilla'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import type { Firma } from './dominio/cu149-liberar-retiros'
import { textosRetiros } from './textos'

/** Una firma. La declaración arranca sin marcar cada vez que se abre, y un fallo no la borra (regla 95.3.3). */
@Component({
  selector: 'ap-dialogo-de-liberacion',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, Casilla, Dialogo],
  template: `
    <ap-dialogo [titulo]="textos().titulo" [textoDeConfirmar]="cargando() ? t.firmando : t.firmar" [textoDeCancelar]="t.cancelar" [cargando]="cargando()" [puedeDescartar]="sePuedeCerrar" [confirmarDeshabilitado]="cargando() || !titular() || !declara()" [(abierto)]="abierto" (confirmar)="enviar()" (cancelar)="cancelar.emit()">
      <div class="cuerpo">
        <dl>
          <dt>{{ columnas.titular }}</dt><dd aria-live="polite">{{ titular() === null ? t.buscandoTitular : titular() || t.sinTitular }}</dd>
          <dt>{{ columnas.ordenId }}</dt><dd class="id">{{ ordenId() }}</dd>
          <dt>{{ columnas.neto }}</dt><dd>{{ neto() }}</dd>
          <dt>{{ columnas.solicitadoEn }}</dt><dd>{{ pedidoEl() }}</dd>
        </dl>
        <p>{{ textos().descripcion }}</p>
        @if (error()) { <ap-alerta tono="error" role="alert">{{ error() }}</ap-alerta> }
        @if (hecho()) { <ap-alerta tono="ok" role="status">{{ hecho() }}</ap-alerta> }
        @if (faltaDeclarar()) {
          <ap-boton variante="fantasma" [cargando]="declarando()" (pulsado)="declarar.emit()">{{ declarando() ? t.sinRelacion.declarando : t.sinRelacion.accion }}</ap-boton>
        }
        <ap-casilla [(marcada)]="declara" [deshabilitada]="cargando()">{{ t.declaracion }}</ap-casilla>
      </div>
    </ap-dialogo>
  `,
  styles: `
    .cuerpo { display: grid; gap: var(--s3); }
    p { margin: 0; overflow-wrap: anywhere; }
    dl { display: grid; grid-template-columns: auto minmax(0, 1fr); gap: var(--s1) var(--s3); margin: 0; }
    dt { color: var(--text-2); }
    dd { margin: 0; overflow-wrap: anywhere; }
    .id { font-family: var(--mono); font-size: .92em; }
  `,
})
export class DialogoDeLiberacion {
  protected readonly t = textosRetiros.liberacion
  protected readonly columnas = textosRetiros.columnas
  readonly firma = input<Firma>('proponer')
  /** Cuál es: con varias filas parecidas es fácil firmar otra. */
  readonly ordenId = input('')
  /** Sobre qué negocio se declara. `null`: todavía se está pidiendo. */
  readonly titular = input<string | null>(null)
  readonly neto = input('')
  readonly pedidoEl = input('')
  readonly cargando = input(false)
  readonly error = input('')
  /** Falta la declaración de no tener relación: se ofrece hacerla acá mismo. */
  readonly faltaDeclarar = input(false)
  readonly declarando = input(false)
  readonly hecho = input('')
  readonly declarar = output<void>()
  readonly abierto = model(false)
  readonly confirmar = output<void>()
  readonly cancelar = output<void>()
  protected readonly declara = linkedSignal({ source: this.abierto, computation: () => false })
  /** Mientras envía, ni `Escape`, ni el fondo, ni «Cancelar»: el rechazo se tiene que ver. */
  protected readonly sePuedeCerrar = () => !this.cargando()
  protected readonly textos = computed(() => this.t[this.firma()])

  protected enviar(): void {
    if (!this.cargando() && this.titular() && this.declara()) this.confirmar.emit()
  }
}
