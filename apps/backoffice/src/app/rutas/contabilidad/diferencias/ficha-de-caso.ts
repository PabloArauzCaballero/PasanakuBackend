import { ChangeDetectionStrategy, Component, computed, inject, input, linkedSignal, output, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import { GrupoRadio } from '@aportaya/ui/grupo-radio/grupo-radio'
import { Monto } from '@aportaya/ui/monto/monto'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { Sesion } from '../../../nucleo/sesion'
import { crearPasoDelCaso, pasosPosibles, type CasoContable, type PasoDelCaso } from '../dominio/cu230-diferencias'
import { nombreDeLaClave, textosDeDiferencias } from './textos-de-diferencias'

const t = textosDeDiferencias
const MINIMO = 10

/** CU-230 · un caso con su recorrido y el paso que toca. Lo escrito se conserva si el servidor lo rechaza. */
@Component({
  selector: 'ap-ficha-de-caso',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, AreaDeTexto, Dialogo, ErrorDeEnvio, Fecha, GrupoRadio, Monto],
  template: `
    <ap-dialogo
      [titulo]="nombre()"
      [textoDeConfirmar]="paso() ? t.acciones[paso()!] : t.entendido"
      [textoDeCancelar]="paso() ? 'Cancelar' : 'Volver'"
      [cargando]="enviando()"
      [abierto]="abierto()"
      [hayCambiosSinGuardar]="nota().trim() !== ''"
      (abiertoChange)="cambiarApertura($event)"
      (confirmar)="confirmar()"
      (cancelar)="cambiarApertura(false)"
    >
      <p class="dato">
        {{ t.diferencia }}: <ap-monto [monto]="caso().diferenciaAlAbrir" [moneda]="caso().moneda" [etiqueta]="t.diferencia" />
        <small>{{ t.diferenciaAyuda }}</small>
      </p>
      <h3>{{ t.recorrido }}</h3>
      <ol>
        @for (p of caso().pasos; track $index) {
          <li>
            <strong>{{ t.pasos[p.paso] }}</strong> · <ap-fecha [iso]="p.ocurridoEn" />
            @if (p.nota) { <span class="nota">{{ p.nota }}</span> }
          </li>
        }
      </ol>
      @if (posibles().motivo; as m) { <ap-alerta tono="info">{{ t.sinAccion[m] }}</ap-alerta> }
      <ap-error-de-envio [error]="errorDeEnvio()" />
      @if (posibles().pasos.length > 1) {
        <ap-grupo-radio nombre="paso-del-caso" [etiqueta]="t.queHacer" [opciones]="opciones" [elegido]="paso()!" (elegidoChange)="elegir($event)" />
      }
      @if (paso() === 'explicar' || paso() === 'devolver') {
        <ap-area-de-texto [etiqueta]="paso() === 'explicar' ? t.explicacion : t.motivo" [ayuda]="t.explicacionAyuda" [maximo]="500" [(valor)]="nota" [error]="errorDeNota()" />
      }
    </ap-dialogo>
  `,
  styles: `
    .dato, h3 { margin: 0; }
    h3 { font-size: 1em; }
    small, .nota { display: block; color: var(--text-2); }
    .nota { overflow-wrap: anywhere; white-space: pre-line; }
    ol { display: grid; gap: var(--s2); margin: 0; padding-inline-start: var(--s5); }
  `,
})
export class FichaDeCaso {
  protected readonly t = t
  readonly caso = input.required<CasoContable>()
  readonly cerrada = output<void>()
  /** Solo tras el 2xx del servidor. */
  readonly hecho = output<PasoDelCaso>()
  protected readonly abierto = signal(true)
  protected readonly enviando = signal(false)
  protected readonly intentado = signal(false)
  protected readonly errorDeEnvio = signal<ErrorTraducido | null>(null)
  protected readonly nota = signal('')
  protected readonly nombre = computed(() => nombreDeLaClave(this.caso().comparacion, this.caso().clave))
  private readonly sesion = inject(Sesion)
  protected readonly posibles = computed(() => pasosPosibles(this.caso(), { sujeto: this.sesion.sujeto(), puede: (p) => this.sesion.puede(p) }))
  protected readonly paso = linkedSignal<PasoDelCaso | null>(() => this.posibles().pasos[0] ?? null)
  protected readonly opciones = (['cerrar', 'devolver'] as const).map((valor) => ({ valor, texto: t.acciones[valor] }))
  private readonly faltaNota = computed(() => this.paso() !== 'cerrar' && this.nota().trim().length < MINIMO)
  protected readonly errorDeNota = computed(() => (this.intentado() && this.faltaNota() ? t.cortito : undefined))
  private readonly enviar = crearPasoDelCaso()

  protected elegir(valor: string | null): void {
    if (!valor) return
    this.paso.set(valor as PasoDelCaso)
    this.errorDeEnvio.set(null)
  }

  protected cambiarApertura(abierto: boolean): void {
    this.abierto.set(abierto)
    if (!abierto) this.cerrada.emit()
  }

  protected confirmar(): void {
    const paso = this.paso()
    if (!paso) return this.cambiarApertura(false)
    this.intentado.set(true)
    if (this.enviando() || this.faltaNota()) return
    this.enviando.set(true)
    this.errorDeEnvio.set(null)
    this.enviar(this.caso().casoId, paso, this.nota().trim()).subscribe({
      next: () => {
        this.enviando.set(false)
        this.hecho.emit(paso)
        this.cambiarApertura(false)
      },
      error: (e: ErrorTraducido) => {
        this.errorDeEnvio.set(e)
        this.enviando.set(false)
      },
    })
  }
}
