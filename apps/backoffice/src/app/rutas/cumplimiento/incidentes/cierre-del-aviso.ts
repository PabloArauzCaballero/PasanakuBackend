import { ChangeDetectionStrategy, Component, computed, effect, input, output, signal, untracked } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { Boton } from '@aportaya/ui/boton/boton'
import { formatearFecha } from '@aportaya/ui/fecha/fecha'
import type { AvisoALosAfectados } from 'clientes/angular/cumplimiento'
import { traducirError } from '../compartido/errores-de-cumplimiento'
import { crearAvisoALosAfectados } from './dominio/afectados'
import { textosDeIncidente } from './textos'

const MINIMO = 10
const MAXIMO = 500

/**
 * CU-55 · cuando los números no cierran solos: una persona lo pide con motivo y otra lo confirma, las dos viendo los
 * declarados y los de las listas (R-SEG-21). Confirmar y descartar los pregunta la pantalla.
 */
@Component({
  selector: 'ap-cierre-del-aviso',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, AreaDeTexto, Boton],
  styleUrl: '../descargos/descargos.css',
  template: `
    <section class="tarjeta" aria-labelledby="t-cierre">
      @let a = estado();
      <h2 id="t-cierre">{{ a.notificadoEn ? t.hechoTitulo : t.titulo }}</h2>
      @if (a.cierre; as c) {
        <p class="texto">{{ t.numeros(c.declarados, c.afectados, c.avisados, c.sinAvisar) }}</p>
        <p class="texto"><strong>{{ t.motivoLeido }}</strong> {{ c.motivo }}</p>
        <p class="aviso">{{ t.pedidoEl(fecha(c.pedidoEn)) }}</p>
        @if (!a.notificadoEn) {
          @if (!c.loPuedeConfirmar) { <ap-alerta tono="info">{{ t.propio }}</ap-alerta> }
          @if (cambio()) { <ap-alerta tono="aviso">{{ t.cambio }}</ap-alerta> }
          <div class="acciones">
            @if (c.loPuedeConfirmar && !cambio()) { <ap-boton variante="primario" [deshabilitado]="ocupado()" (pulsado)="decidir.emit('CONFIRMAR')">{{ t.confirmar }}</ap-boton> }
            <ap-boton [deshabilitado]="ocupado()" (pulsado)="decidir.emit('DESCARTAR')">{{ t.descartar }}</ap-boton>
          </div>
        }
      } @else {
        <p class="texto">{{ t.numeros(a.declarados, a.afectados, a.avisados + a.avisadosPorOtroMedio, a.sinEntregar) }}</p>
        <p class="aviso">{{ t.explicacion }}</p>
        @if (aviso(); as m) { <ap-alerta tono="error" role="alert">{{ m }}</ap-alerta> }
        <form (submit)="$event.preventDefault(); enviar()" novalidate>
          <ap-area-de-texto [etiqueta]="t.motivo" [ayuda]="t.motivoAyuda" [error]="error()" [deshabilitado]="enviando()" [(valor)]="motivo" />
          <div class="acciones">
            <ap-boton variante="primario" tipo="submit" [cargando]="enviando()" [deshabilitado]="enviando()">{{ enviando() ? t.pidiendo : t.pedir }}</ap-boton>
          </div>
        </form>
      }
    </section>
  `,
  styles: `p { margin: 0; overflow-wrap: anywhere; }`,
})
export class CierreDelAviso {
  readonly estado = input.required<AvisoALosAfectados>()
  readonly ocupado = input(false)
  readonly pedido = output<void>()
  readonly decidir = output<'CONFIRMAR' | 'DESCARTAR'>()
  /** Cuántas veces releyó la pantalla. */
  readonly lectura = input(0)
  protected readonly t = textosDeIncidente.cierre
  protected readonly fecha = (iso: string) => formatearFecha(iso)
  private readonly api = crearAvisoALosAfectados()
  protected readonly motivo = signal('')
  protected readonly error = signal<string | undefined>(undefined)
  protected readonly aviso = signal('')
  protected readonly enviando = signal(false)
  /** El servidor lo rechazaría: se dice antes de que alguien lo intente. */
  protected readonly cambio = computed(() => {
    const a = this.estado()
    const c = a.cierre
    return !!c && (!a.sePuedeCerrar || c.declarados !== a.declarados || c.afectados !== a.afectados || c.avisados !== a.avisados + a.avisadosPorOtroMedio)
  })

  constructor() {
    // Ya se leyó lo que quedó: «no sabemos si quedó guardado» dejó de ser cierto.
    effect(() => {
      this.lectura()
      untracked(() => this.aviso.set(''))
    })
  }

  protected enviar(): void {
    if (this.enviando()) return
    const motivo = this.motivo().trim()
    this.aviso.set('')
    this.error.set(motivo.length < MINIMO ? this.t.motivoCorto : motivo.length > MAXIMO ? this.t.motivoLargo(motivo.length) : undefined)
    if (this.error()) return
    this.enviando.set(true)
    this.api.pedirCierre(this.estado().incidenteId, motivo).subscribe({
      next: () => {
        this.enviando.set(false)
        this.motivo.set('')
        this.pedido.emit()
      },
      error: (x: unknown) => {
        const e = traducirError(x)
        this.enviando.set(false)
        this.aviso.set(e.sinConexion || e.tiempoAgotado ? textosDeIncidente.sinConfirmar : e.mensaje)
      },
    })
  }
}
