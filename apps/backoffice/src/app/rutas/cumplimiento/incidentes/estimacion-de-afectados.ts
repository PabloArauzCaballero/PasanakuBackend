import { ChangeDetectionStrategy, Component, computed, effect, input, output, signal, untracked } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { Boton } from '@aportaya/ui/boton/boton'
import { Campo } from '@aportaya/ui/campo/campo'
import { formatearFecha } from '@aportaya/ui/fecha/fecha'
import type { AvisoALosAfectados } from 'clientes/angular/cumplimiento'
import { traducirError } from '../compartido/errores-de-cumplimiento'
import { crearAvisoALosAfectados } from './dominio/afectados'
import { textosDeIncidente } from './textos'

/** CU-55 · la cantidad de afectados cambia mientras se investiga: no se pisa, y bajarla la confirma otra persona (R-SEG-21). */
@Component({
  selector: 'ap-estimacion-de-afectados',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, AreaDeTexto, Boton, Campo],
  styleUrl: '../descargos/descargos.css',
  template: `
    <section class="tarjeta" aria-labelledby="t-estimacion">
      @let a = estado();
      <h2 id="t-estimacion">{{ t.titulo }}</h2>
      <p class="texto">{{ t.actual(a.declarados) }}</p>
      @if (pedida(); as p) {
        <ap-alerta tono="aviso">{{ t.porConfirmar(p.anterior, p.cantidad) }} {{ p.motivo }}</ap-alerta>
        @if (!p.laPuedeConfirmar) { <p class="aviso">{{ t.propia }}</p> }
        <div class="acciones">
          @if (p.laPuedeConfirmar) { <ap-boton variante="primario" [deshabilitado]="ocupado()" (pulsado)="decidir.emit('CONFIRMAR')">{{ t.confirmar }}</ap-boton> }
          <ap-boton [deshabilitado]="ocupado()" (pulsado)="decidir.emit('DESCARTAR')">{{ t.descartar }}</ap-boton>
        </div>
      }
      @if (abierto()) {
        <form (submit)="$event.preventDefault(); enviar()" novalidate>
          @if (aviso(); as m) { <ap-alerta tono="error" role="alert">{{ m }}</ap-alerta> }
          <ap-campo [etiqueta]="t.cantidad" modoDeEntrada="numeric" [ayuda]="t.cantidadAyuda" [error]="error().cantidad" [deshabilitado]="enviando()" [(valor)]="cantidad" />
          <ap-area-de-texto [etiqueta]="t.motivo" [ayuda]="t.motivoAyuda" [error]="error().motivo" [deshabilitado]="enviando()" [(valor)]="motivo" />
          <div class="acciones">
            <ap-boton variante="primario" tipo="submit" [cargando]="enviando()" [deshabilitado]="enviando()">{{ enviando() ? t.guardando : t.guardar }}</ap-boton>
            <ap-boton [deshabilitado]="enviando()" (pulsado)="abierto.set(false)">{{ textoCancelar }}</ap-boton>
          </div>
        </form>
      } @else {
        <div class="acciones"><ap-boton (pulsado)="abierto.set(true)">{{ t.cambiar }}</ap-boton></div>
      }
      @if (a.estimaciones.length > 0) {
        <details>
          <summary>{{ t.historial }}</summary>
          <ul>
            @for (e of a.estimaciones; track e.estimacionId) { <li>{{ t.renglon(fecha(e.pedidaEn), e.anterior, e.cantidad, t.estados[e.estado]) }} <span class="aviso">{{ e.motivo }}</span></li> }
          </ul>
        </details>
      }
    </section>
  `,
  styles: `p { margin: 0; } p, li { overflow-wrap: anywhere; } summary { cursor: pointer; min-height: var(--area-tactil); display: list-item; align-content: center; } ul { margin: 0; padding-left: var(--s5); display: grid; gap: var(--s2); }`,
})
export class EstimacionDeAfectados {
  readonly estado = input.required<AvisoALosAfectados>()
  readonly ocupado = input(false)
  readonly guardada = output<string>()
  readonly decidir = output<'CONFIRMAR' | 'DESCARTAR'>()
  /** Cuántas veces releyó la pantalla. */
  readonly lectura = input(0)
  protected readonly t = textosDeIncidente.estimacion
  protected readonly textoCancelar = textosDeIncidente.cancelar
  protected readonly fecha = (iso: string) => formatearFecha(iso)
  private readonly api = crearAvisoALosAfectados()
  protected readonly abierto = signal(false)
  protected readonly cantidad = signal('')
  protected readonly motivo = signal('')
  protected readonly error = signal<{ cantidad?: string; motivo?: string }>({})
  protected readonly aviso = signal('')
  protected readonly enviando = signal(false)
  protected readonly pedida = computed(() => this.estado().estimaciones.find((e) => e.estado === 'PEDIDA'))

  constructor() {
    // Ya se leyó lo que quedó: «no sabemos si quedó guardado» dejó de ser cierto.
    effect(() => {
      this.lectura()
      untracked(() => this.aviso.set(''))
    })
  }

  protected enviar(): void {
    if (this.enviando()) return
    const cantidad = /^[1-9]\d{0,6}$/.test(this.cantidad().trim()) ? Number(this.cantidad().trim()) : 0
    const motivo = this.motivo().trim()
    const actual = this.estado().declarados
    this.aviso.set('')
    this.error.set({
      ...(cantidad === 0 ? { cantidad: this.t.cantidadInvalida } : cantidad === actual ? { cantidad: this.t.misma } : {}),
      ...(motivo.length < 10 ? { motivo: textosDeIncidente.cierre.motivoCorto } : motivo.length > 500 ? { motivo: textosDeIncidente.cierre.motivoLargo(motivo.length) } : {}),
    })
    if (this.error().cantidad || this.error().motivo) return
    this.enviando.set(true)
    this.api.estimar(this.estado().incidenteId, cantidad, motivo).subscribe({
      next: () => {
        this.enviando.set(false)
        this.abierto.set(false)
        this.cantidad.set('')
        this.motivo.set('')
        this.guardada.emit(cantidad < actual ? this.t.bajaPedida : this.t.guardadaTexto)
      },
      error: (x: unknown) => {
        const e = traducirError(x)
        this.enviando.set(false)
        this.aviso.set(e.sinConexion || e.tiempoAgotado ? textosDeIncidente.sinConfirmar : e.mensaje)
      },
    })
  }
}
