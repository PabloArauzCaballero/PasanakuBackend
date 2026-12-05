import { ChangeDetectionStrategy, Component, input, output, signal } from '@angular/core'
import { Icono } from '@aportaya/ui/icono/icono'

/**
 * Elegir un archivo con la anatomía de `ap-campo`: etiqueta visible, ayuda o error vinculados por `aria-describedby`,
 * `aria-invalid` y el nombre del archivo elegido. `@aportaya/ui` no tiene un campo de archivo: vive acá y la brecha
 * queda registrada en el REPORTE para extraerlo (packages/ui no es de L4).
 */
@Component({
  selector: 'ap-campo-de-archivo',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Icono],
  template: `
    <label [for]="id">{{ etiqueta() }} @if (opcional()) { <span class="opcional">(opcional)</span> }</label>
    <div class="caja" [class.invalida]="!!error()">
      <ap-icono [nombre]="icono()" tamano="s5" />
      <input [id]="id" type="file" [accept]="aceptar()" [attr.aria-invalid]="error() ? 'true' : null" [attr.aria-describedby]="id + (error() ? '-error' : '-ayuda')" (change)="elegir($event)" />
    </div>
    @if (nombre(); as n) { <p class="elegido"><ap-icono nombre="archivo" tamano="s4" />{{ n }}</p> }
    @if (error(); as e) { <p [id]="id + '-error'" class="error"><ap-icono nombre="alerta" tamano="s4" />{{ e }}</p> }
    @else if (ayuda()) { <p [id]="id + '-ayuda'" class="ayuda">{{ ayuda() }}</p> }
  `,
  styles: `
    :host { display: grid; gap: var(--s2); min-width: 0; }
    label { font: var(--t-campo-etiqueta); color: var(--text); }
    .opcional, .ayuda { font: var(--t-ayuda); color: var(--text-3); margin: 0; }
    .caja { display: flex; align-items: center; gap: var(--s3); min-height: var(--area-tactil); padding: var(--s2) var(--s3); border: var(--borde-fino) dashed var(--borde-control); border-radius: var(--r-md); background: var(--surface); color: var(--text-3); }
    .caja.invalida { border-color: var(--err); border-style: solid; }
    .caja:focus-within { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
    input { flex: 1; width: 100%; min-width: 0; font: var(--t-cuerpo-chico); color: var(--text-2); }
    input::file-selector-button { margin-right: var(--s3); min-height: calc(var(--area-tactil) - var(--s3)); padding: 0 var(--s3); border: var(--borde-fino) solid var(--field-border); border-radius: var(--r-sm); background: var(--surface-2); color: var(--text); font: var(--t-cuerpo-chico); cursor: pointer; }
    input:focus-visible { outline: none; }
    .elegido, .error { display: flex; align-items: center; gap: var(--s2); margin: 0; font: var(--t-ayuda); }
    .elegido { color: var(--text-2); overflow-wrap: anywhere; }
    .error { color: var(--err-texto); }
  `,
})
export class CampoDeArchivo {
  private static secuencia = 0
  protected readonly id = `ap-archivo-${++CampoDeArchivo.secuencia}`
  readonly etiqueta = input.required<string>()
  readonly aceptar = input('')
  readonly ayuda = input<string>()
  readonly error = input<string>()
  readonly opcional = input(false)
  readonly icono = input<'subir' | 'imagen' | 'archivoCsv' | 'carpeta'>('subir')
  readonly elegido = output<File | null>()
  protected readonly nombre = signal<string | null>(null)

  protected elegir(evento: Event): void {
    const archivo = (evento.target as HTMLInputElement).files?.[0] ?? null
    this.nombre.set(archivo?.name ?? null)
    this.elegido.emit(archivo)
  }
}
