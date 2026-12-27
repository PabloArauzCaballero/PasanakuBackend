import { ChangeDetectionStrategy, Component, computed, effect, input, model, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { Campo } from '@aportaya/ui/campo/campo'
import { ListaDeOpciones } from '@aportaya/ui/lista-de-opciones/lista-de-opciones'
import { nombreDeProveedor, proveedoresParaElegir } from '../dominio/cu102-altas'

/** Elegir un proveedor activo por su nombre: se busca en el servidor y se elige de una lista nativa. */
@Component({
  selector: 'ap-elegir-proveedor',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, Campo, ListaDeOpciones],
  template: `
    <ap-campo etiqueta="Buscar proveedor" tipo="search" [(valor)]="texto" ayuda="Con dos letras alcanza. No se busca por documento." />
    @if (proveedores.error()) {
      <ap-alerta tono="error" titulo="No se pudieron traer los proveedores">Lo que escribiste sigue acá. <ap-boton tamano="sm" icono="recarga" (pulsado)="proveedores.reload()">Volver a intentar</ap-boton></ap-alerta>
    } @else {
      <ap-lista-de-opciones etiqueta="Proveedor" [opciones]="opciones()" [(valor)]="valor" [textoVacio]="proveedores.isLoading() ? 'Buscando…' : 'Elegí un proveedor'" [error]="error()" [ayuda]="ayuda()" />
    }
  `,
  styles: `
    :host { display: grid; gap: var(--s3); min-width: 0; }
  `,
})
export class ElegirProveedor {
  readonly valor = model('')
  readonly error = input<string>()
  protected readonly texto = signal('')
  private readonly buscado = signal('')
  protected readonly proveedores = proveedoresParaElegir(this.buscado)
  protected readonly opciones = computed(() => (this.proveedores.error() ? [] : (this.proveedores.value()?.items ?? [])).map((p) => ({ valor: p.terceroId, texto: nombreDeProveedor(p) })))
  protected readonly ayuda = computed(() => (!this.proveedores.isLoading() && this.opciones().length === 0 ? 'Ningún proveedor activo coincide. Dalo de alta en la pestaña «Proveedores».' : undefined))

  constructor() {
    // Se busca cuando la persona deja de escribir, no en cada letra.
    effect((limpiar) => {
      const escrito = this.texto()
      const espera = setTimeout(() => this.buscado.set(escrito), 300)
      limpiar(() => clearTimeout(espera))
    })
    // Lo elegido que ya no está en la lista no se envía sin que se vea.
    effect(() => {
      if (!this.proveedores.isLoading() && this.valor() && !this.opciones().some((o) => o.valor === this.valor())) this.valor.set('')
    })
  }
}
