import { ChangeDetectionStrategy, Component, input, model } from '@angular/core'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { Boton } from '@aportaya/ui/boton/boton'
import { Campo } from '@aportaya/ui/campo/campo'
import { EstadoVacio } from '@aportaya/ui/estado-vacio/estado-vacio'
import { BloqueDePaginaTipoEnum as Tipo } from 'clientes/angular/publicidad/model/bloqueDePagina'
import type { BloqueDePagina } from '../dominio/cu186-paginas'
import { textosPaginas } from './textos-de-paginas'

const MAXIMO_DE_BLOQUES = 40

/** CU-186 · Los bloques del borrador: agregar, escribir, ordenar y quitar. El error del servidor sale en su bloque. */
@Component({
  selector: 'ap-editor-de-bloques',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AreaDeTexto, Boton, Campo, EstadoVacio],
  template: `
    @for (b of bloques(); track $index; let i = $index) {
      <fieldset>
        <legend>{{ i + 1 }} · {{ t.tipos[b.tipo] }}</legend>
        @if (b.tipo === 'TEXTO') {
          <ap-area-de-texto [etiqueta]="t.textoDelBloque.TEXTO" [maximo]="500" [valor]="b.texto" (valorChange)="cambiar(i, { texto: $event })" [error]="errorEn()?.posicion === i ? errorEn()!.mensaje : undefined" />
        } @else {
          <ap-campo [etiqueta]="t.textoDelBloque[b.tipo]" [valor]="b.texto" (valorChange)="cambiar(i, { texto: $event })" [error]="errorEn()?.posicion === i && b.tipo === 'TITULO' ? errorEn()!.mensaje : undefined" />
        }
        @if (b.tipo === 'ENLACE') {
          <ap-campo [etiqueta]="t.destino" marcador="https://" modoDeEntrada="url" autocompletar="off" [valor]="b.destino ?? ''" (valorChange)="cambiar(i, { destino: $event })" [error]="errorEn()?.posicion === i ? errorEn()!.mensaje : undefined" />
        }
        <div class="acciones">
          <ap-boton variante="fantasma" [deshabilitado]="i === 0" (pulsado)="mover(i, -1)">{{ t.subir }}</ap-boton>
          <ap-boton variante="fantasma" [deshabilitado]="i === bloques().length - 1" (pulsado)="mover(i, 1)">{{ t.bajar }}</ap-boton>
          <ap-boton variante="fantasma" icono="cerrar" (pulsado)="quitar(i)">{{ t.quitar }}</ap-boton>
        </div>
      </fieldset>
    } @empty { <ap-estado-vacio [titulo]="t.sinBloques" [explicacion]="t.explicacionSinBloques" /> }
    <div class="acciones">
      @for (tipo of tipos; track tipo) { <ap-boton icono="mas" [deshabilitado]="bloques().length >= maximo" (pulsado)="agregar(tipo)">{{ t.agregar[tipo] }}</ap-boton> }
    </div>
  `,
  styles: `
    :host { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s3); min-width: 0; }
    fieldset { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s3); min-width: 0; margin: 0; padding: var(--s3); border: var(--borde-fino) solid var(--border); border-radius: var(--r-lg); }
    legend { font: var(--t-cuerpo-fuerte); }
    .acciones { display: flex; flex-wrap: wrap; gap: var(--s2); }
  `,
})
export class EditorDeBloques {
  readonly bloques = model.required<BloqueDePagina[]>()
  readonly errorEn = input<{ posicion: number; mensaje: string } | null>(null)
  protected readonly t = textosPaginas
  protected readonly tipos = Object.values(Tipo)
  protected readonly maximo = MAXIMO_DE_BLOQUES

  protected agregar(tipo: Tipo): void {
    this.bloques.update((b) => [...b, tipo === Tipo.Enlace ? { tipo, texto: '', destino: '' } : { tipo, texto: '' }])
  }

  protected cambiar(i: number, parte: Partial<BloqueDePagina>): void {
    this.bloques.update((b) => b.map((x, j) => (j === i ? { ...x, ...parte } : x)))
  }

  protected quitar(i: number): void {
    this.bloques.update((b) => b.filter((_, j) => j !== i))
  }

  protected mover(i: number, paso: number): void {
    this.bloques.update((b) => {
      const copia = [...b]
      ;[copia[i], copia[i + paso]] = [copia[i + paso]!, copia[i]!]
      return copia
    })
  }
}
