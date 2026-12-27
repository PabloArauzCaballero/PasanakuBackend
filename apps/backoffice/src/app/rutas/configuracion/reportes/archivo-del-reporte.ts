import { ChangeDetectionStrategy, Component, input, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { guardarArchivo } from '../../contabilidad/estados/guardar-archivo'
import { crearBajarArchivo } from '../dominio/cu58-reportes'
import { textosConfiguracion } from '../textos'

/** CU-58 · el botón que baja el archivo de una exportación recién ejecutada. */
@Component({
  selector: 'ap-archivo-del-reporte',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton],
  template: `
    <ap-boton variante="secundario" [cargando]="bajando()" [deshabilitado]="bajando()" (pulsado)="bajar()">{{ t.bajar }}</ap-boton>
    @if (fallo()) { <ap-alerta tono="error">{{ t.falloArchivo }}</ap-alerta> }
  `,
  styles: `:host { display: grid; gap: var(--s2); justify-items: start; }`,
})
export class ArchivoDelReporte {
  readonly exportacionId = input.required<string>()
  readonly formato = input.required<string>()

  protected readonly t = textosConfiguracion.reportes
  protected readonly bajando = signal(false)
  protected readonly fallo = signal(false)
  private readonly pedir = crearBajarArchivo()

  protected bajar(): void {
    if (this.bajando()) return
    this.bajando.set(true)
    this.fallo.set(false)
    this.pedir(this.exportacionId()).subscribe({
      next: (archivo) => {
        this.bajando.set(false)
        this.fallo.set(!guardarArchivo(archivo, `reporte.${this.formato().toLowerCase()}`))
      },
      error: () => {
        this.bajando.set(false)
        this.fallo.set(true)
      },
    })
  }
}
