import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core'
import { AccionesDeFila } from '@aportaya/ui/acciones-de-fila/acciones-de-fila'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { CampoBusqueda } from '@aportaya/ui/campo-busqueda/campo-busqueda'
import { Esqueleto } from '@aportaya/ui/esqueleto/esqueleto'
import { EstadoDeError } from '@aportaya/ui/estado-de-error/estado-de-error'
import { EstadoVacio } from '@aportaya/ui/estado-vacio/estado-vacio'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import { traducir } from '../dominio/cu161-tickets'
import { buscarRespuestas, respuestasDelEquipo, type BorradorDeRespuesta, type Respuesta } from '../dominio/respuestas'
import { CATEGORIAS, textosDeSoporte } from '../textos'
import { DialogoDeRespuesta } from './dialogo-de-respuesta'

/** CU-161 · Las respuestas guardadas: son de todo el equipo y las cambia cualquiera que atienda tickets. */
@Component({
  selector: 'ap-pantalla-de-respuestas',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AccionesDeFila, Alerta, Boton, CabeceraDePagina, CampoBusqueda, DialogoDeRespuesta, Esqueleto, EstadoDeError, EstadoVacio, Fecha],
  template: `
    <section class="pantalla">
      <ap-cabecera-de-pagina [eyebrow]="eyebrow" [titulo]="t.titulo" [descripcion]="t.proposito">
        <div acciones><ap-boton variante="primario" icono="mas" (pulsado)="dialogo.abrir()">{{ t.nueva }}</ap-boton></div>
      </ap-cabecera-de-pagina>
      @if (fallo(); as f) { <ap-alerta tono="error" role="alert">{{ f }}</ap-alerta> }
      @if (r.error(); as e) {
        <ap-estado-de-error [titulo]="t.noCargo" [mensaje]="e.mensaje" [trazaId]="e.trazaId" (reintentar)="r.cargar()" />
      } @else if (r.cargando()) {
        <ap-esqueleto forma="filas" [lineas]="4" [etiqueta]="t.cargando" />
      } @else if (!r.todas().length) {
        <ap-estado-vacio [titulo]="t.vacio" [explicacion]="t.explicacionVacio" [accionPropia]="t.nueva" (actuar)="dialogo.abrir()" />
      } @else {
        <ap-campo-busqueda [etiqueta]="t.buscar" [(valor)]="buscado" />
        <p class="suave" role="status">{{ t.cuantas(visibles().length) }}</p>
        <ul>
          @for (x of visibles(); track x.respuestaId) {
            <li>
              <div class="encabezado">
                <h2>{{ x.titulo }}</h2>
                <ap-acciones-de-fila [fila]="x.titulo" [editar]="true" [eliminar]="true" [ocupada]="archivando() === x.respuestaId" [textoEliminar]="t.archivar" [textoEliminando]="t.archivando" [descripcionEliminar]="t.descripcionArchivar" (editarPulsado)="dialogo.abrir(x)" (eliminarConfirmado)="archivar(x)" />
              </div>
              <p class="cuerpo">{{ x.texto }}</p>
              <p class="suave">{{ x.categoria ? temas[x.categoria] : t.cualquierTema }} · {{ t.cambio(x.actualizadaPor.alias, x.actualizadaPor.soyYo) }} <ap-fecha [iso]="x.actualizadaEn" /></p>
            </li>
          } @empty { <li class="suave">{{ t.sinResultados }}</li> }
        </ul>
      }
      <ap-dialogo-de-respuesta #dialogo [guardar]="guardar" />
    </section>
  `,
  styles: `
    .pantalla { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); min-width: 0; }
    ul { display: grid; gap: var(--s3); margin: 0; padding: 0; list-style: none; }
    li { display: grid; gap: var(--s2); padding: var(--s4); border: var(--borde-fino) solid var(--border); border-radius: var(--r-lg); background: var(--surface); }
    .encabezado { display: flex; justify-content: space-between; align-items: flex-start; gap: var(--s3); }
    h2 { margin: 0; font: var(--t-cuerpo-fuerte); color: var(--text); overflow-wrap: anywhere; }
    p { margin: 0; }
    .cuerpo { white-space: pre-line; overflow-wrap: anywhere; }
    .suave { color: var(--text-2); font: var(--t-cuerpo-chico); }
  `,
})
export class PantallaDeRespuestas {
  protected readonly t = textosDeSoporte.respuestas
  protected readonly eyebrow = textosDeSoporte.eyebrow
  protected readonly temas = CATEGORIAS
  protected readonly r = respuestasDelEquipo()
  protected readonly buscado = signal('')
  protected readonly visibles = computed(() => buscarRespuestas(this.r.todas(), this.buscado()))
  protected readonly archivando = signal<string | null>(null)
  protected readonly fallo = signal<string | null>(null)
  protected readonly guardar = (b: BorradorDeRespuesta) => this.r.guardar(b)

  constructor() {
    inject(ExplicadorDeVista).fijar(textosDeSoporte.respuestas.proposito)
    void this.r.cargar()
  }

  protected async archivar(x: Respuesta): Promise<void> {
    if (this.archivando()) return
    this.archivando.set(x.respuestaId)
    this.fallo.set(null)
    try {
      await this.r.archivar(x.respuestaId)
    } catch (e) {
      this.fallo.set(traducir(e).mensaje)
    } finally {
      this.archivando.set(null)
    }
  }
}
