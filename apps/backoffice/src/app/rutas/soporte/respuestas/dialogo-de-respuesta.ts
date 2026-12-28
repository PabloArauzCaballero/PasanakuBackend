import { ChangeDetectionStrategy, Component, computed, input, signal } from '@angular/core'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { Campo } from '@aportaya/ui/campo/campo'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import { ListaDeOpciones } from '@aportaya/ui/lista-de-opciones/lista-de-opciones'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { TEXTO_MAXIMO, traducir, type Categoria } from '../dominio/cu161-tickets'
import { TITULO_MAXIMO, TITULO_MINIMO, type BorradorDeRespuesta, type Respuesta } from '../dominio/respuestas'
import { CATEGORIAS, textosDeSoporte } from '../textos'

/** Crear o cambiar una respuesta guardada. Ante un error queda abierto con lo escrito; se cierra solo tras el 2xx. */
@Component({
  selector: 'ap-dialogo-de-respuesta',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AreaDeTexto, Campo, Dialogo, ErrorDeEnvio, ListaDeOpciones],
  template: `
    <ap-dialogo [titulo]="version() ? t.cambiar : t.nueva" [textoDeConfirmar]="t.guardar" [(abierto)]="abierto" [cargando]="enviando()" [hayCambiosSinGuardar]="cambio()" (confirmar)="confirmar()" (cancelar)="abierto.set(false)">
      <div class="campos">
        <ap-campo [etiqueta]="t.campoTitulo" [ayuda]="t.ayudaTitulo" [(valor)]="titulo" [deshabilitado]="enviando()" [error]="errorDeTitulo()" />
        <ap-lista-de-opciones [etiqueta]="t.tema" [opciones]="temas" [(valor)]="categoria" [textoVacio]="t.cualquierTema" [deshabilitado]="enviando()" />
        <ap-area-de-texto [etiqueta]="t.campoTexto" [ayuda]="t.ayudaTexto" [maximo]="maximo" [(valor)]="texto" [deshabilitado]="enviando()" [error]="intento() && !texto().trim() ? t.faltaTexto : undefined" />
        <ap-error-de-envio [error]="error()" />
      </div>
    </ap-dialogo>
  `,
  styles: `.campos { display: grid; gap: var(--s4); }`,
})
export class DialogoDeRespuesta {
  protected readonly t = textosDeSoporte.respuestas
  protected readonly maximo = TEXTO_MAXIMO
  protected readonly temas = Object.entries(CATEGORIAS).map(([valor, texto]) => ({ valor, texto }))
  readonly guardar = input.required<(b: BorradorDeRespuesta) => Promise<unknown>>()
  protected readonly abierto = signal(false)
  protected readonly titulo = signal('')
  protected readonly texto = signal('')
  protected readonly categoria = signal('')
  protected readonly version = signal(0)
  protected readonly intento = signal(false)
  protected readonly enviando = signal(false)
  protected readonly error = signal<ErrorTraducido | null>(null)
  private id = ''
  private original = ''
  protected readonly cambio = computed(() => this.abierto() && this.huella() !== this.original)
  protected readonly errorDeTitulo = computed(() => {
    const largo = this.titulo().trim().length
    if (this.intento() && (largo < TITULO_MINIMO || largo > TITULO_MAXIMO)) return this.t.faltaTitulo
    return this.error()?.codigo === 'AP-CU161-05' ? this.error()!.mensaje : undefined
  })
  private readonly huella = () => JSON.stringify([this.titulo(), this.texto(), this.categoria()])

  abrir(r?: Respuesta): void {
    // El id lo elige quien crea: reintentar tras un corte no crea otra.
    this.id = r?.respuestaId ?? crypto.randomUUID()
    this.titulo.set(r?.titulo ?? '')
    this.texto.set(r?.texto ?? '')
    this.categoria.set(r?.categoria ?? '')
    this.version.set(r?.version ?? 0)
    this.intento.set(false)
    this.error.set(null)
    this.original = this.huella()
    this.abierto.set(true)
  }

  protected async confirmar(): Promise<void> {
    if (this.enviando()) return
    this.error.set(null)
    this.intento.set(true)
    if (this.errorDeTitulo() || !this.texto().trim()) return
    this.enviando.set(true)
    try {
      await this.guardar()({ id: this.id, titulo: this.titulo().trim(), texto: this.texto().trim(), categoria: this.categoria() as Categoria | '', version: this.version() })
      this.abierto.set(false)
    } catch (e) {
      this.error.set(traducir(e))
    } finally {
      this.enviando.set(false)
    }
  }
}
