import { ChangeDetectionStrategy, Component, computed, input, model } from '@angular/core'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { Campo } from '@aportaya/ui/campo/campo'
import { ListaDeOpciones } from '@aportaya/ui/lista-de-opciones/lista-de-opciones'
import { TIPOS_DE_VARIABLE, marcasDe, type TipoDeVariable } from './formulario-de-version'

let secuencia = 0

/**
 * Presentacional · los campos de una versión de plantilla (idioma, asunto, cuerpo y el tipo de cada variable). Las
 * variables NO se escriben: salen de las marcas `{{nombre}}` del texto, así nunca quedan desalineadas con él. Los
 * errores llegan por campo (los de formato y los del servidor) y cada control los anuncia con `aria-describedby`.
 */
@Component({
  selector: 'ap-campos-de-version',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AreaDeTexto, Campo, ListaDeOpciones],
  template: `
    <div class="fila">
      <ap-campo etiqueta="Idioma" [(valor)]="idioma" [deshabilitado]="deshabilitado()" ayuda="Código de idioma, por ejemplo es o es-BO." [error]="errores()['idioma']" />
      <ap-campo etiqueta="Asunto (opcional)" [(valor)]="asunto" [deshabilitado]="deshabilitado()" ayuda="Lo usa el correo; hasta 160 caracteres." [error]="errores()['asunto']" />
    </div>
    <ap-area-de-texto etiqueta="Cuerpo del mensaje" [(valor)]="cuerpo" [maximo]="4000" [deshabilitado]="deshabilitado()" ayuda="Marcá cada dato variable con llaves dobles, por ejemplo {{ ejemplo }}." [error]="errores()['cuerpo']" />
    <fieldset class="variables" [attr.aria-describedby]="errores()['variables'] ? idVariables : null">
      <legend>Variables del texto</legend>
      @if (nombres().length === 0) {
        <p class="nota">Sin variables: el texto es fijo. Si necesitás un dato de la persona o del grupo, escribilo como {{ ejemplo }}.</p>
      } @else {
        <div class="tipos">
          @for (n of nombres(); track n) {
            <ap-lista-de-opciones [etiqueta]="'Tipo de ' + n" [opciones]="opciones" [valor]="tipos()[n] ?? 'string'" (valorChange)="fijarTipo(n, $event)" [deshabilitado]="deshabilitado()" />
          }
        </div>
      }
      @if (errores()['variables']; as e) { <p class="error" [id]="idVariables" role="alert">{{ e }}</p> }
    </fieldset>
  `,
  styles: `
    :host { display: grid; gap: var(--s3); }
    .fila, .tipos { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(100%, 14rem), 1fr)); gap: var(--s3); }
    .variables { display: grid; gap: var(--s2); margin: 0; padding: var(--s3); border: var(--borde-fino) solid var(--border); border-radius: var(--r-md); min-width: 0; }
    legend { padding: 0 var(--s1); font-weight: 600; color: var(--text-2); }
    .nota { margin: 0; font: var(--t-cuerpo-chico); color: var(--text-3); }
    .error { margin: 0; font: var(--t-cuerpo-chico); color: var(--err-texto); }
  `,
})
export class CamposDeVersion {
  readonly idioma = model('')
  readonly asunto = model('')
  readonly cuerpo = model('')
  readonly tipos = model<Readonly<Record<string, TipoDeVariable>>>({})
  readonly errores = input<Readonly<Record<string, string | undefined>>>({})
  readonly deshabilitado = input(false)
  protected readonly ejemplo = '{{nombre}}'
  protected readonly opciones = TIPOS_DE_VARIABLE
  protected readonly idVariables = `ap-variables-${++secuencia}`
  protected readonly nombres = computed(() => marcasDe(this.asunto(), this.cuerpo()))

  protected fijarTipo(nombre: string, tipo: string): void {
    this.tipos.update((t) => ({ ...t, [nombre]: tipo as TipoDeVariable }))
  }
}
