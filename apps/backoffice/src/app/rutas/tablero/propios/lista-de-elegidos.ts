import { ChangeDetectionStrategy, Component, input, output } from '@angular/core'
import { Boton } from '@aportaya/ui/boton/boton'
import { ListaDeOpciones } from '@aportaya/ui/lista-de-opciones/lista-de-opciones'
import { FORMAS, nombreDe, type Borrador, type Forma } from './armado'
import { textosPropios } from './textos'

/** Lo que ya está en el tablero, en su orden. Presentacional: avisa y no guarda nada. */
@Component({
  selector: 'ap-lista-de-elegidos',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Boton, ListaDeOpciones],
  template: `
    <section aria-labelledby="armador-elegidos">
      <h2 id="armador-elegidos" tabindex="-1">{{ t.elegidos }}</h2>
      @if (error()) { <p class="error" role="alert">{{ error() }}</p> }
      @if (tarjetas().length === 0) {
        <p class="vacio">{{ t.sinElegidos }}</p>
      } @else {
        <ol>
          @for (c of tarjetas(); track c.codigo; let primera = $first; let ultima = $last) {
            <li [attr.data-indicador]="c.codigo">
              <h3>{{ nombreDe(c.codigo) }}</h3>
              <ap-lista-de-opciones [compacta]="true" [etiqueta]="t.grafico" [opciones]="formas" [valor]="c.forma" (valorChange)="elegir(c.codigo, $event)" />
              <div class="acciones">
                <ap-boton data-accion="subir" variante="fantasma" tamano="sm" [deshabilitado]="primera" (pulsado)="mover.emit({ codigo: c.codigo, pasos: -1 })">{{ t.subir }}<span class="oculto"> {{ nombreDe(c.codigo) }}</span></ap-boton>
                <ap-boton data-accion="bajar" variante="fantasma" tamano="sm" [deshabilitado]="ultima" (pulsado)="mover.emit({ codigo: c.codigo, pasos: 1 })">{{ t.bajar }}<span class="oculto"> {{ nombreDe(c.codigo) }}</span></ap-boton>
                <ap-boton data-accion="quitar" variante="fantasma" tamano="sm" (pulsado)="quitar.emit(c.codigo)">{{ t.quitar }}<span class="oculto"> {{ nombreDe(c.codigo) }}</span></ap-boton>
              </div>
            </li>
          }
        </ol>
      }
    </section>
  `,
  styles: `
    section { display: grid; gap: var(--s3); }
    h2, h3, p { margin: 0; }
    h2 { font-size: 1.15em; }
    h2:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
    h3 { font-size: 1em; overflow-wrap: anywhere; }
    ol { list-style: none; margin: 0; padding: 0; display: grid; gap: var(--s3); }
    li { display: grid; gap: var(--s2); padding: var(--s4); border: var(--borde-fino) solid var(--border); border-radius: var(--r-lg); background: var(--surface); }
    .acciones { display: flex; flex-wrap: wrap; gap: var(--s2); }
    .vacio { padding: var(--s4); border: var(--borde-fino) dashed var(--border); border-radius: var(--r-lg); color: var(--text-2); }
    .error { color: var(--text); font-weight: 600; }
    .oculto { position: absolute; width: var(--borde-fino); height: var(--borde-fino); overflow: hidden; clip-path: inset(50%); }
  `,
})
export class ListaDeElegidos {
  protected readonly t = textosPropios.armar
  protected readonly formas = [...FORMAS]
  protected readonly nombreDe = nombreDe
  readonly tarjetas = input.required<Borrador['tarjetas']>()
  readonly error = input<string>()
  readonly mover = output<{ codigo: string; pasos: -1 | 1 }>()
  readonly quitar = output<string>()
  readonly forma = output<{ codigo: string; forma: Forma }>()

  /** La opción vacía de la lista no es una forma. */
  protected elegir(codigo: string, valor: string): void {
    const forma = FORMAS.find((f) => f.valor === valor)?.valor
    if (forma) this.forma.emit({ codigo, forma })
  }
}
