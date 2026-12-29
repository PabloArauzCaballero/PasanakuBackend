import { ChangeDetectionStrategy, Component, DestroyRef, effect, inject, input, signal, untracked } from '@angular/core'
import { takeUntilDestroyed } from '@angular/core/rxjs-interop'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { Campo } from '@aportaya/ui/campo/campo'
import { ListaDeOpciones } from '@aportaya/ui/lista-de-opciones/lista-de-opciones'
import { SelectorSegmentado } from '@aportaya/ui/selector-segmentado/selector-segmentado'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { guardarArchivo } from '../../contabilidad/estados/guardar-archivo'
import { hoyEnLaPaz } from '../cierres/dominio/cu51-cierres-diarios'
import { MOTIVOS, crearPedirExtracto, errorDelPeriodo, nombreDelExtracto, type ErroresDelPeriodo, type FormatoDeExtracto, type MotivoDeExtracto } from '../dominio/cu15-descargar-extracto'
import { textosOperacion } from '../textos'

type Errores = ErroresDelPeriodo & { motivo?: string }

/** CU-15 · un operador baja el extracto de otra persona: siempre con motivo, y el servidor deja el rastro. */
@Component({
  selector: 'ap-descarga-del-extracto',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, Campo, ListaDeOpciones, SelectorSegmentado],
  template: `
    <h2 id="titulo-extracto">{{ t.titulo }}</h2>
    <p>{{ t.aviso }}</p>
    <form aria-labelledby="titulo-extracto" (submit)="$event.preventDefault(); bajar()" novalidate>
      <div class="periodo">
        <ap-campo tipo="date" [etiqueta]="t.desde" [error]="errores().desde" [deshabilitado]="bajando()" [(valor)]="desde" />
        <ap-campo tipo="date" [etiqueta]="t.hasta" [error]="errores().hasta" [deshabilitado]="bajando()" [(valor)]="hasta" />
      </div>
      <ap-lista-de-opciones [etiqueta]="t.motivo" [opciones]="motivos" textoVacio="Elegí una opción" [error]="errores().motivo" [deshabilitado]="bajando()" [(valor)]="motivo" />
      <ap-selector-segmentado [etiqueta]="t.formato" [segmentos]="formatos" [(elegido)]="formato" />
      @if (fallo(); as f) {
        <ap-alerta tono="error" [titulo]="t.fallo">{{ f.mensaje }}@if (f.trazaId) { <span class="traza">Código de seguimiento: {{ f.trazaId }}</span> }</ap-alerta>
      }
      <p class="listo" role="status">{{ listo() }}</p>
      <div><ap-boton variante="primario" tipo="submit" [cargando]="bajando()">{{ t.bajar }}</ap-boton></div>
    </form>
  `,
  styles: `
    :host { display: grid; gap: var(--s3); min-width: 0; }
    h2 { margin: 0; font: var(--t-titulo-3); color: var(--text); }
    p { margin: 0; color: var(--text-2); font: var(--t-cuerpo-chico); }
    form { display: grid; gap: var(--s4); grid-template-columns: minmax(0, 1fr); }
    .periodo { display: grid; gap: var(--s3); grid-template-columns: repeat(auto-fit, minmax(min(100%, 9rem), 1fr)); }
    .listo:empty { display: none; }
    .traza { display: block; margin-top: var(--s1); overflow-wrap: anywhere; }
  `,
})
export class DescargaDelExtracto {
  private readonly pedir = crearPedirExtracto()
  private readonly alDestruir = inject(DestroyRef)
  readonly cuentaId = input.required<string>()
  protected readonly t = textosOperacion.extracto
  protected readonly motivos = MOTIVOS.map((valor) => ({ valor, texto: this.t.motivos[valor] }))
  protected readonly formatos = [{ valor: 'PDF', texto: 'PDF' }, { valor: 'CSV', texto: 'Planilla (CSV)' }]
  protected readonly hasta = signal(hoyEnLaPaz())
  protected readonly desde = signal(`${hoyEnLaPaz().slice(0, 8)}01`)
  protected readonly motivo = signal('')
  protected readonly formato = signal('PDF')
  protected readonly errores = signal<Errores>({})
  protected readonly fallo = signal<ErrorTraducido | null>(null)
  protected readonly listo = signal('')
  protected readonly bajando = signal(false)

  constructor() {
    // Otra billetera: ni el motivo ni el resultado de la anterior valen para esta.
    effect(() => {
      this.cuentaId()
      untracked(() => {
        this.motivo.set('')
        this.listo.set('')
        this.fallo.set(null)
        this.errores.set({})
      })
    })
  }

  protected bajar(): void {
    if (this.bajando()) return
    const errores: Errores = errorDelPeriodo(this.desde(), this.hasta(), hoyEnLaPaz())
    if (!this.motivo()) errores.motivo = this.t.faltaMotivo
    this.errores.set(errores)
    this.fallo.set(null)
    this.listo.set('')
    if (Object.keys(errores).length > 0) return

    const pedido = {
      cuenta: this.cuentaId(),
      desde: this.desde(),
      hasta: this.hasta(),
      formato: this.formato() as FormatoDeExtracto,
      motivo: this.motivo() as MotivoDeExtracto,
    }
    this.bajando.set(true)
    this.pedir(pedido).pipe(takeUntilDestroyed(this.alDestruir)).subscribe({
      next: (archivo) => {
        this.bajando.set(false)
        // Si mientras bajaba se pasó a otra billetera, ni se guarda ni se anuncia en la de ahora.
        if (pedido.cuenta !== this.cuentaId()) return
        if (guardarArchivo(archivo, nombreDelExtracto(pedido))) this.listo.set(this.t.listo)
        else this.fallo.set({ mensaje: this.t.sinGuardar })
      },
      error: (e: ErrorTraducido) => {
        this.bajando.set(false)
        if (pedido.cuenta === this.cuentaId()) this.fallo.set(e)
      },
    })
  }
}
