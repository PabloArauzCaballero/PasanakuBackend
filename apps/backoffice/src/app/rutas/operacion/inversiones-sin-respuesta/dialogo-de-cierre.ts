import { ChangeDetectionStrategy, Component, computed, input, linkedSignal, model, output } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { Campo } from '@aportaya/ui/campo/campo'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import { GrupoRadio } from '@aportaya/ui/grupo-radio/grupo-radio'
import { Monto } from '@aportaya/ui/monto/monto'
import type { EntradaCierreDeOrden, OrdenSinRespuesta } from './dominio/cu122-sin-respuesta'
import { CIERRE_VACIO, cuerpoDeCierre, erroresDeCierre, type CampoDeCierre, type DatosDeCierre } from './dominio/formulario-de-cierre'
import { textosSinRespuesta } from './textos'

/** Lo que dice el comprobante del aliado. Los datos viven acá mientras está abierto: un fallo no los borra (regla 95.3.3). */
@Component({
  selector: 'ap-dialogo-de-cierre',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, AreaDeTexto, Campo, Dialogo, GrupoRadio, Monto],
  template: `
    <ap-dialogo [titulo]="d.titulo" [textoDeConfirmar]="cargando() ? d.enviando : d.accion" [textoDeCancelar]="t.cancelar" [cargando]="cargando()" [confirmarDeshabilitado]="cargando()" [(abierto)]="abierto" (confirmar)="enviar()" (cancelar)="cancelar.emit()">
      @if (orden(); as o) {
        <div class="cuerpo">
          <dl>
            <dt>{{ t.detalle.orden }}</dt><dd class="id">{{ o.ordenId }}</dd>
            <dt>{{ t.detalle.producto }}</dt><dd>{{ o.productoCodigo }}</dd>
            <dt>{{ t.detalle.monto }}</dt><dd><ap-monto [monto]="o.monto.monto" [moneda]="o.monto.moneda" /></dd>
          </dl>
          <p>{{ d.descripcion }}</p>
          @if (error()) { <ap-alerta tono="error" role="alert">{{ error() }}</ap-alerta> }
          <div>
            <ap-grupo-radio [etiqueta]="d.desenlace" [opciones]="opciones()" [elegido]="datos().desenlace || null" (elegidoChange)="poner('desenlace', $event ?? '')" />
            @if (falta().desenlace; as e) { <p class="falta" role="alert">{{ e }}</p> }
          </div>
          <ap-campo [etiqueta]="d.comprobante" [ayuda]="d.ayudaComprobante" [error]="falta().comprobante" [deshabilitado]="cargando()" [valor]="datos().comprobante" (valorChange)="poner('comprobante', $event)" />
          @if (datos().desenlace === 'CONFIRMADA') {
            <div class="dos">
              <ap-campo [etiqueta]="d.transaccion" [error]="falta().transaccion" [deshabilitado]="cargando()" [valor]="datos().transaccion" (valorChange)="poner('transaccion', $event)" />
              <ap-campo [etiqueta]="d.posicionExterna" [error]="falta().posicionExterna" [deshabilitado]="cargando()" [valor]="datos().posicionExterna" (valorChange)="poner('posicionExterna', $event)" />
              <ap-campo tipo="date" [etiqueta]="d.constitucion" [error]="falta().constitucion" [deshabilitado]="cargando()" [valor]="datos().constitucion" (valorChange)="poner('constitucion', $event)" />
              @if (o.tipoDeProducto === 'DPF') {
                <ap-campo tipo="date" [etiqueta]="d.vencimiento" [error]="falta().vencimiento" [deshabilitado]="cargando()" [valor]="datos().vencimiento" (valorChange)="poner('vencimiento', $event)" />
              } @else {
                <ap-campo modoDeEntrada="decimal" [etiqueta]="d.cuotas" [ayuda]="d.ayudaCuotas" [error]="falta().cuotas" [deshabilitado]="cargando()" [valor]="datos().cuotas" (valorChange)="poner('cuotas', $event)" />
                <ap-campo modoDeEntrada="decimal" [etiqueta]="d.valorCuota" [ayuda]="d.ayudaCuotas" [error]="falta().valorCuota" [deshabilitado]="cargando()" [valor]="datos().valorCuota" (valorChange)="poner('valorCuota', $event)" />
              }
            </div>
          }
          <ap-area-de-texto [etiqueta]="d.motivo" [ayuda]="d.ayudaMotivo" [maximo]="300" [error]="falta().motivo ?? ''" [deshabilitado]="cargando()" [valor]="datos().motivo" (valorChange)="poner('motivo', $event)" />
        </div>
      }
    </ap-dialogo>
  `,
  styles: `
    .cuerpo { display: grid; gap: var(--s4); }
    .dos { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(100%, 14rem), 1fr)); gap: var(--s4); }
    p { margin: 0; overflow-wrap: anywhere; }
    .falta { margin-top: var(--s2); color: var(--err-texto); }
    dl { display: grid; grid-template-columns: minmax(0, 2fr) minmax(0, 3fr); gap: var(--s1) var(--s3); margin: 0; }
    dt { color: var(--text-2); }
    dd { margin: 0; overflow-wrap: anywhere; }
    .id { font-family: var(--mono); font-size: .92em; }
  `,
})
export class DialogoDeCierre {
  protected readonly t = textosSinRespuesta
  protected readonly d = textosSinRespuesta.dialogoPedir
  readonly orden = input<OrdenSinRespuesta | null>(null)
  readonly cargando = input(false)
  readonly error = input('')
  readonly abierto = model(false)
  readonly confirmar = output<EntradaCierreDeOrden>()
  readonly cancelar = output<void>()
  /** Cada vez que se abre arranca vacío; mientras sigue abierto, un fallo no lo toca. */
  protected readonly datos = linkedSignal<boolean, DatosDeCierre>({ source: this.abierto, computation: () => CIERRE_VACIO })
  private readonly intento = linkedSignal({ source: this.abierto, computation: () => false })
  /** Una orden que nunca se envió no pudo invertirse: solo se devuelve. */
  protected readonly opciones = computed(() =>
    (this.orden()?.estado === 'RETENIDA' ? ['NO_INVERTIDA'] : ['CONFIRMADA', 'NO_INVERTIDA']).map((valor) => ({ valor, texto: this.t.desenlaces[valor]!, detalle: this.d.opciones[valor]! })),
  )
  private readonly errores = computed(() => erroresDeCierre(this.datos(), this.orden()?.tipoDeProducto ?? 'DPF'))
  protected readonly falta = computed(() => (this.intento() ? this.errores() : {}) as Partial<Record<CampoDeCierre, string>>)

  protected poner(campo: CampoDeCierre, valor: string): void {
    this.datos.update((x) => ({ ...x, [campo]: valor }))
  }

  protected enviar(): void {
    this.intento.set(true)
    const o = this.orden()
    if (!o || this.cargando() || Object.keys(this.errores()).length > 0) return
    this.confirmar.emit(cuerpoDeCierre(this.datos(), o))
  }
}
