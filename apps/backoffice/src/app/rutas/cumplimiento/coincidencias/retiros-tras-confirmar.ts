import { ChangeDetectionStrategy, Component, effect, input, signal, untracked } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { Esqueleto } from '@aportaya/ui/esqueleto/esqueleto'
import { EstadoDeError } from '@aportaya/ui/estado-de-error/estado-de-error'
import { formatearFecha } from '@aportaya/ui/fecha/fecha'
import { Monto } from '@aportaya/ui/monto/monto'
import type { Tono } from '@aportaya/ui/tono/tono'
import { consultaDeRetiros, type RetiroEnviado, type Retiros } from './dominio/retiros'
import { textosCoincidencias } from './textos'

const TONO: Record<RetiroEnviado['estado'], Tono> = { EN_PROCESO: 'aviso', PAGADA: 'error', RECHAZADA: 'neutro', REVERSADA: 'info' }

/** CU-143 · en un negocio frenado, qué retiros pudieron salir después de que Cumplimiento confirmó la coincidencia. */
@Component({
  selector: 'ap-retiros-tras-confirmar',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, ChipEstado, Esqueleto, EstadoDeError, Monto],
  styleUrl: './coincidencias.css',
  template: `
    <section class="tarjeta" aria-labelledby="t-retiros" [attr.aria-busy]="retiros().tipo === 'cargando'">
      <h2 id="t-retiros">{{ t.titulo }}</h2>
      @let r = retiros();
      @switch (r.tipo) {
        @case ('cargando') { <ap-esqueleto [lineas]="3" [etiqueta]="t.cargando" /> }
        @case ('sinPermiso') { <ap-alerta tono="info">{{ t.sinPermiso }}</ap-alerta> }
        @case ('error') { <ap-estado-de-error [titulo]="t.errorTitulo" [mensaje]="t.error" (reintentar)="cargar()" /> }
        @case ('lista') {
          <p class="nota">{{ t.desde }} {{ fecha(r.desde) }}.</p>
          @if (!r.items.length) { <p>{{ t.ninguno }}</p> }
          @else {
            <ul class="retiros">
              @for (x of r.items; track x.ordenId) {
                <li>
                  <ap-monto [monto]="x.neto.monto" [moneda]="x.neto.moneda" />
                  <ap-chip-estado [tono]="tono[x.estado]">{{ t.estados[x.estado] }}</ap-chip-estado>
                  <span class="nota">{{ t.pedido }} {{ fecha(x.pedidoEn) }} · {{ x.enviadoEn ? t.enviado + ' ' + fecha(x.enviadoEn) : t.sinHoraDeEnvio }}@if (x.pagadoEn) { · {{ t.pagado }} {{ fecha(x.pagadoEn) }} }</span>
                </li>
              }
            </ul>
            @if (r.siguiente) { <ap-boton variante="secundario" [cargando]="pidiendoMas()" [deshabilitado]="pidiendoMas()" (pulsado)="mas(r)">{{ t.verMas }}</ap-boton> }
          }
        }
      }
    </section>
  `,
})
export class RetirosTrasConfirmar {
  readonly socioId = input.required<string>()
  readonly cribadoId = input.required<string>()
  protected readonly t = textosCoincidencias.retiros
  protected readonly tono = TONO
  protected readonly fecha = (iso: string) => formatearFecha(iso)
  private readonly consulta = consultaDeRetiros()
  protected readonly retiros = signal<Retiros>({ tipo: 'cargando' })
  protected readonly pidiendoMas = signal(false)
  private ultima = 0

  constructor() {
    effect(() => {
      this.socioId()
      this.cribadoId()
      untracked(() => void this.cargar())
    })
  }

  protected async cargar(): Promise<void> {
    const esta = ++this.ultima
    this.retiros.set({ tipo: 'cargando' })
    const r = await this.consulta.desdeLaConfirmacion(this.socioId(), this.cribadoId())
    if (esta === this.ultima) this.retiros.set(r)
  }

  protected async mas(antes: Extract<Retiros, { tipo: 'lista' }>): Promise<void> {
    if (this.pidiendoMas()) return
    const esta = this.ultima
    this.pidiendoMas.set(true)
    const r = await this.consulta.mas(this.socioId(), antes)
    if (esta === this.ultima) this.retiros.set(r)
    this.pidiendoMas.set(false)
  }
}
