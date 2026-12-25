import { ChangeDetectionStrategy, Component, input, model } from '@angular/core'
import { Boton } from '@aportaya/ui/boton/boton'
import { Icono } from '@aportaya/ui/icono/icono'
import { Interruptor } from '@aportaya/ui/interruptor/interruptor'
import { cierreDelContrato, DIAS, paraElCampo, type Tramo } from './dominio/sucursales'

const POR_DIA = 3

/**
 * El horario de una sucursal (CU-161): cada día se abre o se cierra con un interruptor y admite hasta tres tramos (el
 * corte del mediodía). `@aportaya/ui` no tiene un campo de hora: usa el nativo, que ya trae teclado y lector.
 */
@Component({
  selector: 'ap-editor-de-horario',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Boton, Icono, Interruptor],
  template: `
    <fieldset [attr.aria-describedby]="error() ? 'horario-error' : 'horario-ayuda'">
      <legend>Horario de atención</legend>
      <p id="horario-ayuda" class="ayuda">Hora de Bolivia. Si no cargás ninguno, el cliente ve «Horario a consultar».</p>
      @for (dia of dias; track dia; let i = $index) {
        <div class="dia">
          <ap-interruptor [activo]="abierto(i + 1)" (activoChange)="alternar(i + 1, $event)">{{ dia }}</ap-interruptor>
          <div class="tramos">
            @for (t of delDia(i + 1); track $index; let k = $index) {
              <div class="tramo">
                <input type="time" [value]="t.abre" [attr.aria-label]="dia + ', abre' + sufijo(i + 1, k)" [attr.aria-invalid]="error() ? 'true' : null" (change)="cambiar(i + 1, k, 'abre', $event)" />
                <span aria-hidden="true">a</span>
                <input type="time" [value]="campo(t.cierra)" [attr.aria-label]="dia + ', cierra' + sufijo(i + 1, k)" [attr.aria-invalid]="error() ? 'true' : null" (change)="cambiar(i + 1, k, 'cierra', $event)" />
                @if (delDia(i + 1).length > 1) { <ap-boton tamano="sm" variante="fantasma" icono="eliminar" (pulsado)="quitar(i + 1, k)"><span class="oculto">Quitar el tramo {{ k + 1 }} del {{ dia.toLowerCase() }}</span></ap-boton> }
              </div>
            } @empty { <span class="ayuda">Cerrado</span> }
            @if (abierto(i + 1) && delDia(i + 1).length < maximo) { <ap-boton tamano="sm" variante="fantasma" icono="mas" (pulsado)="agregar(i + 1)">Otro tramo<span class="oculto"> el {{ dia.toLowerCase() }}</span></ap-boton> }
          </div>
        </div>
      }
      <ap-boton tamano="sm" variante="secundario" [deshabilitado]="!abierto(1)" (pulsado)="copiarLunes()">Copiar el lunes a martes–viernes</ap-boton>
      @if (error(); as e) { <p id="horario-error" class="error" role="alert"><ap-icono nombre="alerta" tamano="s4" />{{ e }}</p> }
    </fieldset>
  `,
  styles: `
    fieldset { display: grid; grid-template-columns: minmax(0, 1fr); justify-items: start; gap: var(--s3); margin: 0; padding: 0; border: 0; min-width: 0; }
    legend { padding: 0; margin-bottom: var(--s2); font: var(--t-campo-etiqueta); color: var(--text); }
    .ayuda { margin: 0; font: var(--t-ayuda); color: var(--text-3); }
    .dia { display: flex; flex-wrap: wrap; align-items: flex-start; justify-content: space-between; gap: var(--s2) var(--s4); width: 100%; padding-bottom: var(--s2); border-bottom: var(--borde-fino) solid var(--border); }
    .tramos { display: grid; justify-items: start; align-content: center; gap: var(--s2); min-height: var(--area-tactil); }
    .tramo { display: flex; flex-wrap: wrap; align-items: center; gap: var(--s2); color: var(--text-2); }
    input { min-height: var(--area-tactil); padding: 0 var(--s2); border: var(--borde-fino) solid var(--borde-control); border-radius: var(--r-md); background: var(--field); color: var(--text); font: inherit; }
    input:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
    input[aria-invalid='true'] { border-color: var(--err); }
    .error { display: flex; align-items: center; gap: var(--s2); margin: 0; font: var(--t-ayuda); color: var(--err-texto); }
    .oculto { position: absolute; width: var(--borde-fino); height: var(--borde-fino); overflow: hidden; clip: rect(0 0 0 0); white-space: nowrap; }
  `,
})
export class EditorDeHorario {
  readonly tramos = model<Tramo[]>([])
  readonly error = input<string>()
  protected readonly dias = DIAS
  protected readonly maximo = POR_DIA
  protected readonly campo = paraElCampo

  protected delDia(dia: number): Tramo[] {
    return this.tramos().filter((t) => t.dia === dia)
  }
  protected abierto(dia: number): boolean {
    return this.tramos().some((t) => t.dia === dia)
  }
  protected sufijo(dia: number, k: number): string {
    return this.delDia(dia).length > 1 ? `, tramo ${k + 1}` : ''
  }
  protected alternar(dia: number, abre: boolean): void {
    this.fijar(dia, abre ? [{ dia, abre: '09:00', cierra: '18:00' }] : [])
  }
  protected agregar(dia: number): void {
    this.fijar(dia, [...this.delDia(dia), { dia, abre: '', cierra: '' }])
  }
  protected quitar(dia: number, k: number): void {
    this.fijar(dia, this.delDia(dia).filter((_, i) => i !== k))
  }
  protected cambiar(dia: number, k: number, cual: 'abre' | 'cierra', evento: Event): void {
    const hora = (evento.target as HTMLInputElement).value
    this.fijar(dia, this.delDia(dia).map((t, i) => (i === k ? { ...t, [cual]: cual === 'cierra' ? cierreDelContrato(hora) : hora } : t)))
  }
  protected copiarLunes(): void {
    const lunes = this.delDia(1)
    this.tramos.set([...lunes, ...[2, 3, 4, 5].flatMap((dia) => lunes.map((t) => ({ ...t, dia }))), ...this.tramos().filter((t) => t.dia > 5)])
  }
  private fijar(dia: number, tramos: Tramo[]): void {
    this.tramos.set([...this.tramos().filter((t) => t.dia !== dia), ...tramos].sort((a, b) => a.dia - b.dia))
  }
}
