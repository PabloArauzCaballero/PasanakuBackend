import { ChangeDetectionStrategy, Component, computed, input, output, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { BotonCopiar } from '@aportaya/ui/boton-copiar/boton-copiar'
import { Casilla } from '@aportaya/ui/casilla/casilla'

/**
 * CU-195 · Los códigos de respaldo, que el servidor entrega una sola vez. Presentacional: viven en la memoria de quien lo
 * aloja, que los suelta al seguir. Para seguir hay que decir que se guardaron: salir sin ellos es quedarse sin salida el
 * día que se pierda el teléfono.
 */
@Component({
  selector: 'ap-codigos-de-respaldo',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, BotonCopiar, Casilla],
  template: `
    <section aria-labelledby="titulo-respaldo">
      <h2 id="titulo-respaldo">Guardá tus códigos de respaldo</h2>
      <p class="texto">Si perdés el teléfono, cada uno te deja entrar una vez en lugar del código de tu aplicación.</p>
      <ul>@for (c of codigos(); track c) { <li><code>{{ c }}</code></li> }</ul>
      <div class="acciones">
        <ap-boton variante="secundario" icono="descargar" (pulsado)="descargar()">Descargar</ap-boton>
        <span class="copiar"><ap-boton-copiar [valor]="todos()" etiqueta="Copiar los códigos de respaldo" />Copiar todos</span>
      </div>
      <ap-alerta tono="aviso">Se muestran una sola vez. Guardalos fuera del teléfono, por ejemplo en tu gestor de contraseñas. No los compartas: nadie de AportaYa te los va a pedir.</ap-alerta>
      <ap-casilla [(marcada)]="guardados">Ya guardé mis códigos en un lugar seguro</ap-casilla>
      <ap-boton variante="primario" icono="flechaDerecha" [ancho]="true" [deshabilitado]="!guardados()" (pulsado)="seguir.emit()">{{ textoDeSeguir() }}</ap-boton>
    </section>
  `,
  styles: `
    section { display: grid; gap: var(--s4); min-width: 0; }
    h2 { margin: 0; font: var(--t-titulo-3); color: var(--text); }
    .texto { margin: 0; font: var(--t-cuerpo); color: var(--text-2); }
    ul { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(100%, 15.5rem), 1fr)); gap: var(--s2); margin: 0; padding: var(--s3); list-style: none; border: var(--borde-fino) solid var(--border); border-radius: var(--r-md); background: var(--surface-2); }
    code { font-family: var(--mono); font-size: .85em; color: var(--text); overflow-wrap: anywhere; }
    .acciones, .copiar { display: flex; flex-wrap: wrap; align-items: center; gap: var(--s2); }
    .copiar { font: var(--t-cuerpo-chico); color: var(--text-2); }
  `,
})
export class CodigosDeRespaldo {
  readonly codigos = input.required<readonly string[]>()
  readonly textoDeSeguir = input('Seguir')
  readonly seguir = output<void>()
  protected readonly guardados = signal(false)
  protected readonly todos = computed(() => this.codigos().join('\n'))

  protected descargar(): void {
    const url = URL.createObjectURL(new Blob([`Códigos de respaldo de AportaYa. Cada uno sirve una sola vez.\n\n${this.todos()}\n`], { type: 'text/plain;charset=utf-8' }))
    const enlace = document.createElement('a')
    enlace.href = url
    enlace.download = 'aportaya-codigos-de-respaldo.txt'
    enlace.click()
    URL.revokeObjectURL(url)
  }
}
