import { ChangeDetectionStrategy, Component, computed, input, model, signal } from '@angular/core'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { Boton } from '@aportaya/ui/boton/boton'
import { traducir } from '../dominio/cu161-tickets'

/**
 * Escribir y enviar, para la respuesta y para la nota (cada una con su propio redactor y su propio rótulo). Lo escrito se
 * conserva si falla, el botón se bloquea mientras va, y reintentar el mismo texto usa el mismo `idCliente`: no se duplica.
 */
@Component({
  selector: 'ap-redactor-de-soporte',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AreaDeTexto, Boton],
  template: `
    <ap-area-de-texto [etiqueta]="etiqueta()" [ayuda]="ayuda()" [maximo]="maximo()" [(valor)]="texto" [deshabilitado]="enviando()" [error]="error()" />
    <ap-boton [variante]="variante()" [icono]="variante() === 'primario' ? 'enviar' : 'guardar'" [cargando]="enviando()" (pulsado)="mandar()">{{ textoDelBoton() }}</ap-boton>
  `,
  styles: `:host { display: grid; gap: var(--s3); justify-items: start; } ap-area-de-texto { width: 100%; }`,
})
export class Redactor {
  readonly etiqueta = input.required<string>()
  readonly ayuda = input<string>()
  readonly textoDelBoton = input.required<string>()
  readonly falta = input.required<string>()
  readonly maximo = input.required<number>()
  readonly variante = input<'primario' | 'secundario'>('primario')
  /** Llama al servicio; rechaza con el error del contrato. */
  readonly enviar = input.required<(texto: string, idCliente: string) => Promise<unknown>>()
  readonly texto = model('')
  protected readonly enviando = signal(false)
  private readonly vacio = signal(false)
  private readonly fallo = signal<string | undefined>(undefined)
  protected readonly error = computed(() => (this.vacio() && !this.texto().trim() ? this.falta() : this.fallo()))
  private intento: { texto: string; id: string } | null = null

  protected async mandar(): Promise<void> {
    if (this.enviando()) return
    const texto = this.texto().trim()
    this.vacio.set(!texto)
    if (!texto) return
    if (this.intento?.texto !== texto) this.intento = { texto, id: crypto.randomUUID() }
    this.enviando.set(true)
    this.fallo.set(undefined)
    try {
      await this.enviar()(texto, this.intento!.id)
      this.intento = null
      this.texto.set('')
    } catch (e) {
      this.fallo.set(traducir(e).mensaje)
    } finally {
      this.enviando.set(false)
    }
  }
}
