import { ChangeDetectionStrategy, Component, input, model, signal } from '@angular/core'
import { sha256 } from '../../../nucleo/sha256'
import { textosUif } from '../textos-uif'

let secuencia = 0

export async function huellaDeArchivo(archivo: Blob): Promise<string> {
  return Array.from(sha256(new Uint8Array(await archivo.arrayBuffer())), (b) => b.toString(16).padStart(2, '0')).join('')
}

/** R-UIF-15 · el archivo de la respuesta no se sube: su huella SHA-256 se calcula acá, en el navegador. */
@Component({
  selector: 'ap-huella-de-archivo',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="archivo">
      <label [for]="id">{{ etiqueta() }}</label>
      <div class="selector">
        <input class="nativo" type="file" [id]="id" [attr.aria-invalid]="!!error()" [attr.aria-describedby]="id + '-huella' + (error() ? ' ' + id + '-error' : '')" (change)="elegir($event)" />
        <span class="boton" aria-hidden="true">{{ t.elegir }}</span>
        <span class="nombre">{{ nombre() || t.sinArchivo }}</span>
      </div>
      <p class="huella" [id]="id + '-huella'" role="status">{{ huella() ? t.huella(huella()) : t.ayuda }}</p>
      @if (error()) { <p class="error" [id]="id + '-error'" role="alert">{{ error() }}</p> }
    </div>
  `,
  styles: `
    .archivo { display: grid; gap: var(--s1); }
    label { font: var(--t-etiqueta); }
    .selector { position: relative; display: flex; flex-wrap: wrap; align-items: center; gap: var(--s2) var(--s3); }
    .nativo { position: absolute; inset: 0; inline-size: 100%; block-size: 100%; opacity: 0; cursor: pointer; }
    .boton { font: var(--t-etiqueta); display: inline-flex; align-items: center; min-height: var(--area-tactil); padding: 0 var(--s4); border: var(--borde-fino) solid var(--border); border-radius: var(--r-md); background: var(--surface); color: var(--text); }
    .nombre { color: var(--text-2); overflow-wrap: anywhere; }
    .nativo:focus-visible ~ .boton { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
    .huella { margin: 0; color: var(--text-2); font: var(--t-ayuda); overflow-wrap: anywhere; }
    .error { color: var(--err-texto); margin: 0; font: var(--t-cuerpo-chico); }
  `,
})
export class HuellaDeArchivo {
  readonly etiqueta = input.required<string>()
  readonly error = input<string | undefined>(undefined)
  /** Vacío mientras no hay archivo o no se pudo leer. */
  readonly huella = model('')

  protected readonly t = textosUif.huella
  protected readonly id = `huella-de-archivo-${++secuencia}`
  protected readonly nombre = signal('')

  async elegir(evento: Event): Promise<void> {
    const archivo = (evento.target as HTMLInputElement).files?.[0]
    this.huella.set('')
    this.nombre.set(archivo?.name ?? '')
    if (!archivo) return
    try {
      const calculada = await huellaDeArchivo(archivo)
      if (this.nombre() === archivo.name) this.huella.set(calculada)
    } catch {
      this.nombre.set('')
    }
  }
}
