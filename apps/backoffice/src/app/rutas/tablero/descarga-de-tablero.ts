import { ChangeDetectionStrategy, Component, input, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { guardarArchivo } from '../contabilidad/estados/guardar-archivo'
import { descargaDelTablero, type FormatoDeDescarga } from './dominio/descarga-del-tablero'
import { textosTablero } from './textos'

/** Los botones «Bajar en CSV / PDF» de un tablero. Mientras baja, los dos quedan bloqueados (sin doble envío). */
@Component({
  selector: 'ap-descarga-de-tablero',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton],
  template: `
    <div class="botones">
      <ap-boton variante="secundario" [cargando]="bajando() === 'CSV'" [deshabilitado]="bajando() !== undefined" (pulsado)="bajar('CSV')">{{ t.csv }}</ap-boton>
      <ap-boton variante="secundario" [cargando]="bajando() === 'PDF'" [deshabilitado]="bajando() !== undefined" (pulsado)="bajar('PDF')">{{ t.pdf }}</ap-boton>
    </div>
    <p class="explicacion">{{ t.alcance }}</p>
    @if (fallo()) { <ap-alerta tono="error">{{ t.fallo }}</ap-alerta> }
  `,
  styles: `
    :host { display: grid; gap: var(--s2); }
    .botones { display: flex; flex-wrap: wrap; gap: var(--s3); }
    .explicacion { margin: 0; color: var(--text-2); font-size: .9em; }
  `,
})
export class DescargaDeTablero {
  readonly periodo = input.required<string>()

  protected readonly t = textosTablero.descarga
  protected readonly bajando = signal<FormatoDeDescarga | undefined>(undefined)
  protected readonly fallo = signal(false)
  private readonly traer = descargaDelTablero()

  protected async bajar(formato: FormatoDeDescarga): Promise<void> {
    if (this.bajando()) return
    this.bajando.set(formato)
    this.fallo.set(false)
    try {
      const archivo = await this.traer(this.periodo(), formato)
      this.fallo.set(!guardarArchivo(archivo, `tablero-${this.periodo()}.${formato.toLowerCase()}`))
    } catch {
      this.fallo.set(true)
    } finally {
      this.bajando.set(undefined)
    }
  }
}
