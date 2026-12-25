import { afterNextRender, ChangeDetectionStrategy, Component, computed, ElementRef, inject, input, output } from '@angular/core'
import type { RetiroDeSocio } from 'clientes/angular/nucleo-financiero'
import { Boton } from '@aportaya/ui/boton/boton'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { DesgloseDeCobro, type LineaDeCobro } from '@aportaya/ui/desglose-de-cobro/desglose-de-cobro'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import type { Plano } from '../../nucleo/plano'
import { ESTADO_DE_RETIRO, rotuloDe } from '../comun/estados'

/**
 * El comprobante de un retiro recién pedido: lo que devolvió el servidor, tal cual (monto, costo y neto vienen del
 * contrato; acá no se calcula nada, 91.1.5). Mientras el proveedor no confirme, el estado dice «Procesando».
 */
@Component({
  selector: 'ap-comprobante-de-retiro',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Boton, ChipEstado, DesgloseDeCobro, Fecha],
  template: `
    <section class="tarjeta" aria-labelledby="titulo-comprobante" tabindex="-1">
      <div class="cabeza">
        <h2 id="titulo-comprobante">Pedimos tu retiro</h2>
        <ap-chip-estado [tono]="rotulo().tono" [icono]="rotulo().icono" [vivo]="enCurso()">{{ rotulo().texto }}</ap-chip-estado>
      </div>
      <p class="sub">El dinero quedó apartado de tu saldo y llega a {{ retiro().destinoEnmascarado || 'la cuenta del negocio' }} cuando el banco confirma la transferencia. Pedido el <ap-fecha [iso]="retiro().solicitadoEn" />.</p>
      <ap-desglose-de-cobro titulo="Detalle del retiro" [lineas]="lineas()" [total]="retiro().montoNeto.monto" [moneda]="retiro().montoNeto.moneda" nombreDelTotal="Llega a tu cuenta" />
      <div class="acciones"><ap-boton variante="fantasma" icono="retiro" (pulsado)="otro.emit()">Hacer otro retiro</ap-boton></div>
    </section>
  `,
  styles: `
    .tarjeta { display: grid; gap: var(--s4); max-width: calc(var(--s7) * 9); padding: var(--s5); border: var(--borde-fino) solid var(--border); border-radius: var(--r-lg); background: var(--surface); }
    .cabeza { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: var(--s3); }
    h2 { margin: 0; font: var(--t-titulo-3); color: var(--text); }
    .sub { margin: 0; color: var(--text-2); }
    .acciones { display: flex; gap: var(--s3); }
  `,
})
export class ComprobanteDeRetiro {
  readonly retiro = input.required<Plano<RetiroDeSocio>>()
  readonly otro = output<void>()

  constructor() {
    // El paso cambia sin navegar: el foco va al comprobante para que el lector de pantalla lo anuncie.
    const host = inject<ElementRef<HTMLElement>>(ElementRef).nativeElement
    afterNextRender(() => host.querySelector<HTMLElement>('section')?.focus())
  }
  protected readonly rotulo = computed(() => rotuloDe(ESTADO_DE_RETIRO, this.retiro().estado === 'PAGADA' ? 'PAGADA' : this.retiro().estado === 'RECHAZADA' || this.retiro().estado === 'REVERSADA' ? this.retiro().estado : 'EN_PROCESO'))
  protected readonly enCurso = computed(() => !['PAGADA', 'RECHAZADA', 'REVERSADA'].includes(this.retiro().estado))
  protected readonly lineas = computed<LineaDeCobro[]>(() => [
    { concepto: 'Monto pedido', monto: this.retiro().monto.monto },
    { concepto: 'Costo del retiro', monto: this.retiro().costoRetiro.monto },
  ])
}
