import { ChangeDetectionStrategy, Component, input, model, output, signal } from '@angular/core'
import { Campo } from '@aportaya/ui/campo/campo'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { accionesDeAnuncios, errorDeAnuncio, type Imagen } from '../dominio/cu183-anuncios'
import { FALTA } from './borrador-de-anuncio'

const PESO_MAXIMO = 2 * 1024 * 1024
const TIPOS = ['image/jpeg', 'image/png']

/**
 * CU-183 · subir una imagen con lo que dice. Acá se avisa temprano del tipo y del peso; el que decide es el servidor,
 * mirando el contenido. Un error deja lo escrito y el archivo elegido.
 */
@Component({
  selector: 'ap-subir-imagen',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Campo, Dialogo, ErrorDeEnvio],
  template: `
    <ap-dialogo titulo="Subir una imagen" textoDeConfirmar="Subir y mandar a revisar" [(abierto)]="abierto" [cargando]="subiendo()" [hayCambiosSinGuardar]="!!(titulo() || texto() || archivo())" (confirmar)="subir()" (cancelar)="abierto.set(false)">
      <div class="formulario">
        <p>La revisa otra persona. Cuando esté aprobada, la vas a poder usar en un anuncio.</p>
        <div class="archivo">
          <label for="imagen-del-anuncio">Imagen</label>
          <div class="selector">
            <input class="nativo" id="imagen-del-anuncio" type="file" accept="image/jpeg,image/png" [attr.aria-invalid]="!!errorDeArchivo()" aria-describedby="imagen-nombre imagen-ayuda imagen-error" (change)="elegir($event)" />
            <span class="boton-archivo" aria-hidden="true">Elegir archivo</span>
            <span id="imagen-nombre" class="nombre-archivo">{{ archivo()?.name ?? 'Ninguno elegido' }}</span>
          </div>
          <small id="imagen-ayuda">JPG o PNG, hasta 2 MB. Queda mejor el doble de ancha que de alta, por ejemplo 1200 × 600.</small>
          <span id="imagen-error" class="error" role="alert">{{ errorDeArchivo() }}</span>
        </div>
        <ap-campo etiqueta="Título" ayuda="Hasta 60 letras. Se lee debajo de la imagen." [(valor)]="titulo" [error]="errorDeTitulo()" />
        <ap-campo etiqueta="Texto (opcional)" ayuda="Hasta 120 letras." [(valor)]="texto" [error]="texto().trim().length > 120 ? 'Usá hasta 120 letras.' : undefined" />
        <ap-error-de-envio [error]="error()" />
      </div>
    </ap-dialogo>
  `,
  styles: `
    .formulario, .archivo { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s3); min-width: 0; }
    .archivo { gap: var(--s1); }
    p { margin: 0; color: var(--text-2); }
    label { font-weight: 600; color: var(--text); }
    .selector { position: relative; display: flex; flex-wrap: wrap; align-items: center; gap: var(--s2); min-height: var(--area-tactil); }
    .nativo { position: absolute; inset: 0; width: 100%; height: 100%; opacity: 0; cursor: pointer; }
    .boton-archivo { display: inline-flex; align-items: center; min-height: var(--area-tactil); padding: 0 var(--s3); border: var(--borde-fino) solid var(--borde-control); border-radius: var(--r-md); color: var(--text); font-weight: 600; }
    .nativo:focus-visible ~ .boton-archivo { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
    .nombre-archivo { min-width: 0; color: var(--text-2); overflow-wrap: anywhere; }
    small { color: var(--text-2); }
    .error { color: var(--err-texto); font: var(--t-cuerpo-chico); }
    .error:empty { display: none; }
  `,
})
export class SubirImagen {
  private readonly acciones = accionesDeAnuncios()
  readonly anuncianteId = input.required<string>()
  readonly abierto = model(false)
  readonly subida = output<Imagen>()
  protected readonly titulo = signal('')
  protected readonly texto = signal('')
  protected readonly archivo = signal<File | null>(null)
  protected readonly intento = signal(false)
  protected readonly subiendo = signal(false)
  protected readonly error = signal<ErrorTraducido | null>(null)

  protected readonly errorDeArchivo = () => {
    const a = this.archivo()
    if (!a) return this.intento() ? 'Elegí una imagen.' : ''
    if (!TIPOS.includes(a.type)) return 'Tiene que ser JPG o PNG.'
    return a.size > PESO_MAXIMO ? 'Pesa más de 2 MB. Guardala más liviana.' : ''
  }
  protected readonly errorDeTitulo = () => {
    const largo = this.titulo().trim().length
    if (largo > 60) return 'Usá hasta 60 letras.'
    return this.intento() && !largo ? FALTA : undefined
  }

  protected elegir(e: Event): void {
    this.archivo.set((e.target as HTMLInputElement).files?.[0] ?? null)
    this.error.set(null)
  }

  protected async subir(): Promise<void> {
    this.intento.set(true)
    const archivo = this.archivo()
    if (this.subiendo() || !archivo || this.errorDeArchivo() || this.errorDeTitulo() || this.texto().trim().length > 120) return
    this.subiendo.set(true)
    this.error.set(null)
    try {
      const imagen = await this.acciones.subirImagen({ anuncianteId: this.anuncianteId(), titulo: this.titulo().trim(), texto: this.texto().trim(), archivo })
      this.abierto.set(false)
      this.titulo.set('')
      this.texto.set('')
      this.archivo.set(null)
      this.intento.set(false)
      this.subida.emit(imagen)
    } catch (e) {
      this.error.set(errorDeAnuncio(e))
    } finally {
      this.subiendo.set(false)
    }
  }
}
