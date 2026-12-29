import { ChangeDetectionStrategy, Component, input, signal } from '@angular/core'
import { Boton } from '@aportaya/ui/boton/boton'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import { guardarArchivo } from '../../contabilidad/estados/guardar-archivo'
import { AperturaDeDocumento } from './apertura-de-documento'
import { EXTENSION, FORMATO, nombreDeDocumento } from './dominio/documentos'
import { aperturaDeDocumento } from './dominio/expedientes'
import type { DocumentoDeSocio } from './dominio/tipos'
import { textosSocios } from './textos'

const t = textosSocios.documentos

/** CU-143 · Los documentos del alta para Cumplimiento: abre cualquiera, siempre con motivo. El servidor lo vuelve a exigir. */
@Component({
  selector: 'ap-documentos-para-cumplimiento',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AperturaDeDocumento, Boton, ChipEstado, Fecha],
  template: `
    <h2 class="titulo">{{ t.titulo }}</h2>
    @if (documentos().length === 0) {
      <p class="vacio">{{ t.vacio }}</p>
    } @else {
      <ul class="lista">
        @for (d of documentos(); track d.documentoId) {
          <li [class.reemplazado]="d.estado === 'REEMPLAZADO'">
            <span class="nombre">{{ tipos[d.tipo] }}</span>
            <span>{{ formato[d.tipoContenido] }} · {{ kb(d.tamanoBytes) }} KB</span>
            <ap-fecha [iso]="d.creadoEn" />
            <ap-chip-estado [tono]="d.estado === 'VIGENTE' ? 'ok' : 'apagado'">{{ d.estado === 'VIGENTE' ? t.vigente : t.reemplazado }}</ap-chip-estado>
            <ap-boton variante="fantasma" tamano="sm" icono="candado" [deshabilitado]="bajando() !== null" (pulsado)="noSeBajo.set(''); pidiendo.set(d)">{{ t.abrir(nombre(d)) }}</ap-boton>
          </li>
        }
      </ul>
    }
    @if (noSeBajo() && !pidiendo()) { <p class="error" role="alert">{{ t.noSeBajo(noSeBajo()) }}</p> }
    <ap-apertura-de-documento [documento]="pidiendo()" [abriendo]="bajando() !== null" [error]="noSeBajo() ? t.noSeBajo(noSeBajo()) : ''" (cerrado)="pidiendo.set(null)" (conMotivo)="abrir($event)" />
  `,
  styles: `
    :host { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s3); }
    .titulo { font: var(--t-titulo-3); margin: 0; }
    .vacio { color: var(--text-2); margin: 0; }
    .lista { list-style: none; margin: 0; padding: 0; display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s2); }
    .lista li { display: flex; flex-wrap: wrap; align-items: center; gap: var(--s2) var(--s3); padding: var(--s2) 0; border-bottom: var(--borde-fino) solid var(--border); }
    .reemplazado { color: var(--text-3); }
    .nombre { font-weight: 600; min-width: 12rem; }
    .error { color: var(--err-texto); margin: 0; font: var(--t-cuerpo-chico); }
  `,
})
export class DocumentosParaCumplimiento {
  readonly socioId = input.required<string>()
  readonly documentos = input.required<DocumentoDeSocio[]>()
  private readonly pedir = aperturaDeDocumento()
  protected readonly t = t
  protected readonly tipos = textosSocios.tiposDeDocumento
  protected readonly formato = FORMATO
  protected readonly kb = (bytes: number) => Math.max(1, Math.round(bytes / 1024))
  protected readonly bajando = signal<string | null>(null)
  /** El nombre del que no se pudo bajar; vacío si no falló ninguno. */
  protected readonly noSeBajo = signal('')
  protected readonly pidiendo = signal<DocumentoDeSocio | null>(null)

  protected nombre(d: DocumentoDeSocio): string {
    return nombreDeDocumento(d, this.documentos())
  }

  protected async abrir(motivo: string): Promise<void> {
    const d = this.pidiendo()
    if (!d || this.bajando()) return
    this.bajando.set(d.documentoId)
    this.noSeBajo.set('')
    try {
      if (!guardarArchivo(await this.pedir(this.socioId(), d.documentoId, motivo), `${d.tipo.toLowerCase()}.${EXTENSION[d.tipoContenido]}`)) this.noSeBajo.set(this.nombre(d))
    } catch {
      this.noSeBajo.set(this.nombre(d))
    } finally {
      this.bajando.set(null)
    }
    if (!this.noSeBajo()) this.pidiendo.set(null)
  }
}
