import { ChangeDetectionStrategy, Component, computed, input, linkedSignal, output } from '@angular/core'
import { Boton } from '@aportaya/ui/boton/boton'
import { Campo } from '@aportaya/ui/campo/campo'
import { ListaDeOpciones } from '@aportaya/ui/lista-de-opciones/lista-de-opciones'
import type { Filtros } from '../dominio/cu192-libro'
import { opcionesDe } from '../listado/listado-por-cursor'
import { SITUACIONES, textosDelLibro, TIPOS_DE_OPERACION } from '../textos-del-libro'

/** Los filtros del libro. Se aplican juntos, con el botón: cada consulta del libro queda registrada y no vale una por tecla. */
@Component({
  selector: 'ap-filtros-del-libro',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Boton, Campo, ListaDeOpciones],
  template: `
    <form role="search" [attr.aria-label]="t.etiqueta" (submit)="enviar($event)">
      <ap-campo [etiqueta]="t.desde" tipo="date" [valor]="de('desde')" (valorChange)="poner('desde', $event)" />
      <ap-campo [etiqueta]="t.hasta" tipo="date" [valor]="de('hasta')" [error]="alReves() ? t.alReves : undefined" (valorChange)="poner('hasta', $event)" />
      <ap-lista-de-opciones [etiqueta]="t.operacion" [opciones]="operaciones" [textoVacio]="t.todos" [valor]="de('operacion')" (valorChange)="poner('operacion', $event)" />
      <ap-campo [etiqueta]="t.cuenta" [tooltip]="t.cuentaAyuda" autocompletar="off" [valor]="de('cuentaCodigo')" (valorChange)="poner('cuentaCodigo', $event)" />
      <ap-lista-de-opciones [etiqueta]="t.moneda" [opciones]="monedas" [textoVacio]="t.todos" [valor]="de('moneda')" (valorChange)="poner('moneda', $event)" />
      <ap-lista-de-opciones [etiqueta]="t.situacion" [opciones]="situaciones" [textoVacio]="t.todos" [valor]="de('situacion')" (valorChange)="poner('situacion', $event)" />
      <div class="acciones">
        <ap-boton tipo="submit" variante="secundario" [deshabilitado]="alReves()">{{ t.aplicar }}</ap-boton>
        @if (hay()) { <ap-boton variante="fantasma" (pulsado)="aplicar.emit({})">{{ t.limpiar }}</ap-boton> }
      </div>
    </form>
  `,
  styles: `
    form { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(100%, 11rem), 1fr)); gap: var(--s3); align-items: start; }
    .acciones { display: flex; flex-wrap: wrap; gap: var(--s2); grid-column: 1 / -1; }
  `,
})
export class FiltrosDelLibro {
  readonly vigentes = input.required<Filtros>()
  readonly aplicar = output<Filtros>()
  protected readonly t = textosDelLibro.filtros
  protected readonly operaciones = opcionesDe(TIPOS_DE_OPERACION)
  protected readonly monedas = [{ valor: 'BOB', texto: 'Bolivianos (BOB)' }, { valor: 'USD', texto: 'Dólares (USD)' }]
  protected readonly situaciones = Object.entries(SITUACIONES).map(([valor, s]) => ({ valor, texto: s.texto }))
  /** Lo que se está armando; si la dirección cambia (Atrás, un enlace), vuelve a lo vigente. */
  private readonly borrador = linkedSignal<Filtros>(() => ({ ...this.vigentes() }))
  protected readonly hay = computed(() => Object.keys(this.vigentes()).length > 0)
  protected readonly alReves = computed(() => {
    const { desde, hasta } = this.borrador()
    return !!desde && !!hasta && hasta < desde
  })

  protected de(nombre: string): string {
    return this.borrador()[nombre] ?? ''
  }

  protected poner(nombre: string, valor: string): void {
    this.borrador.update((b) => ({ ...b, [nombre]: valor.trim() }))
  }

  protected enviar(evento: Event): void {
    evento.preventDefault()
    if (!this.alReves()) this.aplicar.emit(this.borrador())
  }
}
