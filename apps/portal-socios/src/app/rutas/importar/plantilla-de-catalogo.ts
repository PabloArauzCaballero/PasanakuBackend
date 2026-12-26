import { ChangeDetectionStrategy, Component, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { crearApiDelSocio } from '../../nucleo/api-del-socio'
import type { ErrorTraducido } from '../../nucleo/errores'

type Formato = 'XLSX' | 'CSV'

/** CU-144 · bajar la plantilla que entiende el servidor: sin ella, un encabezado fuera de lugar rechaza la planilla entera. */
@Component({
  selector: 'ap-plantilla-de-catalogo',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton],
  template: `
    <p>¿Es la primera vez? Bajá la plantilla, completá una fila por producto y subila acá.</p>
    <div class="acciones">
      <ap-boton variante="secundario" icono="descargar" [cargando]="bajando() === 'XLSX'" [deshabilitado]="!!bajando()" (pulsado)="bajar('XLSX')">Bajar plantilla para Excel</ap-boton>
      <ap-boton variante="fantasma" icono="descargar" [cargando]="bajando() === 'CSV'" [deshabilitado]="!!bajando()" (pulsado)="bajar('CSV')">Bajar en CSV</ap-boton>
    </div>
    @if (error(); as e) { <ap-alerta tono="error">{{ e }}</ap-alerta> }
  `,
  styles: `
    :host { display: grid; gap: var(--s3); }
    p { margin: 0; color: var(--text-2); }
    .acciones { display: flex; flex-wrap: wrap; gap: var(--s3); }
  `,
})
export class PlantillaDeCatalogo {
  private readonly api = crearApiDelSocio()
  protected readonly bajando = signal<Formato | null>(null)
  protected readonly error = signal<string | null>(null)

  protected bajar(formato: Formato): void {
    if (this.bajando()) return
    this.bajando.set(formato)
    this.error.set(null)
    this.api.plantillaDeCatalogo(formato).subscribe({
      next: (datos) => {
        this.bajando.set(null)
        const url = URL.createObjectURL(datos)
        const enlace = document.createElement('a')
        enlace.href = url
        enlace.download = `plantilla-de-catalogo.${formato.toLowerCase()}`
        enlace.click()
        URL.revokeObjectURL(url)
      },
      error: (e: ErrorTraducido) => {
        this.bajando.set(null)
        this.error.set(e.mensaje)
      },
    })
  }
}
