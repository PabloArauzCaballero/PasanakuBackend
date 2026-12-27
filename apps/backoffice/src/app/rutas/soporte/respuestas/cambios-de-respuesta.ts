import { ChangeDetectionStrategy, Component, input, signal } from '@angular/core'
import { Boton } from '@aportaya/ui/boton/boton'
import { CajonLateral } from '@aportaya/ui/cajon-lateral/cajon-lateral'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import { Esqueleto } from '@aportaya/ui/esqueleto/esqueleto'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { traducir } from '../dominio/cu161-tickets'
import type { PaginaDeCambios, Respuesta, Version } from '../dominio/respuestas'
import { CATEGORIAS, textosDeSoporte } from '../textos'

/** CU-161 · Quién cambió qué en una respuesta guardada: cómo quedó después de cada cambio, lo último primero. */
@Component({
  selector: 'ap-cambios-de-respuesta',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Boton, CajonLateral, ErrorDeEnvio, Esqueleto, Fecha],
  template: `
    <ap-cajon-lateral [titulo]="t.cambiosDe(titulo())" [(abierto)]="abierto">
      <div class="contenido">
        <ol>
          @for (v of versiones(); track v.version) {
            <li>
              <p class="que">{{ v.activa ? (v.version === 1 ? t.creo : t.cambioAnterior) : t.archivo }} {{ v.autor.alias }}{{ v.autor.soyYo ? ' (vos)' : '' }} · <ap-fecha [iso]="v.ocurridoEn" /></p>
              @if (v.activa) {
                <p class="titulo">{{ v.titulo }}</p>
                <p class="cuerpo">{{ v.texto }}</p>
                <p class="que">{{ v.categoria ? temas[v.categoria] : t.cualquierTema }}</p>
              }
            </li>
          }
        </ol>
        @if (cargando()) { <ap-esqueleto forma="lineas" [lineas]="4" [etiqueta]="t.cargandoCambios" /> }
        @if (error(); as e) { <ap-error-de-envio [error]="e" /> <ap-boton (pulsado)="mas()">{{ t.reintentar }}</ap-boton> }
        @else if (hayMas() && !cargando()) { <ap-boton (pulsado)="mas()">{{ t.masCambios }}</ap-boton> }
      </div>
    </ap-cajon-lateral>
  `,
  styles: `
    .contenido { display: grid; gap: var(--s4); justify-items: start; }
    ol { display: grid; gap: var(--s4); margin: 0; padding: 0; list-style: none; justify-self: stretch; }
    li { display: grid; gap: var(--s1); padding-bottom: var(--s4); border-bottom: var(--borde-fino) solid var(--border); }
    p { margin: 0; overflow-wrap: anywhere; }
    .que { color: var(--text-2); font: var(--t-cuerpo-chico); }
    .titulo { font: var(--t-cuerpo-fuerte); }
    .cuerpo { white-space: pre-line; }
  `,
})
export class CambiosDeRespuesta {
  protected readonly t = textosDeSoporte.respuestas
  protected readonly temas = CATEGORIAS
  readonly traer = input.required<(id: string, antesDe?: number) => Promise<PaginaDeCambios>>()
  protected readonly abierto = signal(false)
  protected readonly titulo = signal('')
  protected readonly versiones = signal<readonly Version[]>([])
  protected readonly hayMas = signal(false)
  protected readonly cargando = signal(false)
  protected readonly error = signal<ErrorTraducido | null>(null)
  private id = ''

  abrir(r: Respuesta): void {
    this.id = r.respuestaId
    this.titulo.set(r.titulo)
    this.versiones.set([])
    this.hayMas.set(false)
    this.abierto.set(true)
    void this.mas()
  }

  protected async mas(): Promise<void> {
    const id = this.id
    this.cargando.set(true)
    this.error.set(null)
    try {
      const p = await this.traer()(id, this.versiones().at(-1)?.version)
      if (id !== this.id) return // se abrió otra mientras viajaba
      this.versiones.update((v) => [...v, ...p.elementos])
      this.hayMas.set(p.hayMas)
    } catch (e) {
      if (id === this.id) this.error.set(traducir(e))
    } finally {
      if (id === this.id) this.cargando.set(false)
    }
  }
}
