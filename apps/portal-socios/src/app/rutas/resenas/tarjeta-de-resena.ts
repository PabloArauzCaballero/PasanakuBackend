import { ChangeDetectionStrategy, Component, input, output, signal } from '@angular/core'
import type { ResenaPublica } from 'clientes/angular/publicidad'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { Boton } from '@aportaya/ui/boton/boton'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { Estrellas } from '@aportaya/ui/estrellas/estrellas'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import { crearApiDelSocio } from '../../nucleo/api-del-socio'
import { ClaveDeOperacion } from '../../nucleo/clave-de-operacion'
import type { ErrorTraducido } from '../../nucleo/errores'
import { errorDeFormulario } from '../../nucleo/errores-de-campo'
import type { Plano } from '../../nucleo/plano'

export type Resena = Plano<ResenaPublica>

/**
 * Una reseña con su respuesta (CU-150 / CU-141). Responder se hace una sola vez y no se edita: se avisa antes de
 * publicar. El texto escrito se conserva ante un error, el error vuelve al campo, y el botón se bloquea al enviar.
 */
@Component({
  selector: 'ap-tarjeta-de-resena',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, AreaDeTexto, Boton, ChipEstado, Estrellas, Fecha],
  template: `
    <article [attr.aria-labelledby]="'autor-' + resena().resenaId">
      <header>
        <div class="quien">
          <h3 [id]="'autor-' + resena().resenaId">{{ resena().autor }}</h3>
          <span class="cuando"><ap-fecha [iso]="resena().creadaEn" /></span>
        </div>
        <div class="notas">
          <span class="nota">Negocio <ap-estrellas [valor]="resena().estrellasSocio" etiqueta="Calificación del negocio" /></span>
          <span class="nota">Producto <ap-estrellas [valor]="resena().estrellasProducto" etiqueta="Calificación del producto" /></span>
        </div>
      </header>
      @if (resena().estado === 'EN_REVISION') { <ap-chip-estado tono="info" icono="reloj">En revisión: todavía no se ve en la tienda</ap-chip-estado> }
      @if (resena().texto) { <p class="texto">{{ resena().texto }}</p> } @else { <p class="sin-texto">Calificó sin dejar comentario.</p> }
      @if (resena().textoFiltrado) { <p class="aviso">Ocultamos parte del texto por las normas de la tienda.</p> }

      @if (resena().respuestaSocio) {
        <blockquote>
          <p class="de">Tu respuesta · <ap-fecha [iso]="resena().respondidaEn!" /></p>
          <p>{{ resena().respuestaSocio }}</p>
        </blockquote>
      } @else if (puedeResponder()) {
        @if (abierta()) {
          <form novalidate (submit)="$event.preventDefault(); publicar()">
            <ap-area-de-texto etiqueta="Tu respuesta" [maximo]="1000" [(valor)]="texto" [error]="error()" (valorChange)="error.set(undefined)" ayuda="Se publica una sola vez y no se puede editar. Agradecé y, si hubo un problema, contá cómo lo resolvés." />
            @if (errorGeneral(); as e) { <ap-alerta tono="error">{{ e }}</ap-alerta> }
            <div class="acciones">
              <ap-boton tipo="submit" variante="primario" icono="enviar" [cargando]="enviando()">{{ enviando() ? 'Publicando…' : 'Publicar respuesta' }}</ap-boton>
              <ap-boton variante="fantasma" [deshabilitado]="enviando()" (pulsado)="abierta.set(false)">Cancelar</ap-boton>
            </div>
          </form>
        } @else {
          <ap-boton variante="secundario" tamano="sm" icono="mensaje" (pulsado)="abierta.set(true)">Responder<span class="oculto"> a {{ resena().autor }}</span></ap-boton>
        }
      }
    </article>
  `,
  styles: `
    article { display: grid; gap: var(--s3); padding: var(--s5); border: var(--borde-fino) solid var(--border); border-radius: var(--r-lg); background: var(--surface); }
    header { display: flex; flex-wrap: wrap; justify-content: space-between; gap: var(--s3); }
    .quien { display: grid; gap: var(--s1); }
    h3 { margin: 0; font: var(--t-cuerpo-fuerte); color: var(--text); }
    .cuando, .sin-texto, .aviso, .de { font: var(--t-ayuda); color: var(--text-3); margin: 0; }
    .notas { display: flex; flex-wrap: wrap; gap: var(--s4); }
    .nota { display: inline-flex; align-items: center; gap: var(--s2); font: var(--t-ayuda); color: var(--text-2); }
    .texto { margin: 0; font: var(--t-cuerpo); color: var(--text); white-space: pre-line; }
    blockquote { display: grid; gap: var(--s1); margin: 0; padding: var(--s3) var(--s4); border-left: var(--s1) solid var(--brand); border-radius: var(--r-sm); background: var(--surface-2); color: var(--text-2); }
    blockquote p { margin: 0; }
    form { display: grid; gap: var(--s3); }
    .acciones { display: flex; flex-wrap: wrap; gap: var(--s3); }
    .oculto { position: absolute; width: var(--borde-fino); height: var(--borde-fino); overflow: hidden; clip: rect(0 0 0 0); white-space: nowrap; }
  `,
})
export class TarjetaDeResena {
  private readonly api = crearApiDelSocio()
  private readonly clave = new ClaveDeOperacion()
  readonly resena = input.required<Resena>()
  readonly puedeResponder = input(false)
  readonly respondida = output<Resena>()
  protected readonly abierta = signal(false)
  protected readonly texto = signal('')
  protected readonly enviando = signal(false)
  protected readonly error = signal<string | undefined>(undefined)
  protected readonly errorGeneral = signal<string | undefined>(undefined)

  protected publicar(): void {
    if (this.enviando()) return
    const texto = this.texto().trim()
    if (!texto) return this.error.set('Escribí tu respuesta antes de publicarla.')
    this.enviando.set(true)
    this.errorGeneral.set(undefined)
    this.api.responderResena(this.resena().resenaId, texto, this.clave.valor()).subscribe({
      next: (r) => {
        this.clave.cerrar()
        this.enviando.set(false)
        this.abierta.set(false)
        this.respondida.emit(r)
      },
      error: (e: ErrorTraducido) => {
        this.clave.cerrar(e)
        this.enviando.set(false)
        const conRol = e.codigo === 'AP-CU150-02' ? { ...e, mensaje: 'Tu rol no puede responder reseñas. Pedíselo a Administración o Atención.' } : e
        const f = errorDeFormulario(conRol, { 'AP-CU141-03': 'texto' })
        if (f.campo) this.error.set(f.mensaje)
        else this.errorGeneral.set(f.mensaje)
      },
    })
  }
}
