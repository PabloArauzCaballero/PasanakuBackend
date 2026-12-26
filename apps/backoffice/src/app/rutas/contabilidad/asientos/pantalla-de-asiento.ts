import { ChangeDetectionStrategy, Component, computed, effect, inject, input, untracked } from '@angular/core'
import { RouterLink } from '@angular/router'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { Esqueleto } from '@aportaya/ui/esqueleto/esqueleto'
import { EstadoDeError } from '@aportaya/ui/estado-de-error/estado-de-error'
import { EstadoVacio } from '@aportaya/ui/estado-vacio/estado-vacio'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import { SeccionClaveValor } from '@aportaya/ui/seccion-clave-valor/seccion-clave-valor'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import { libroContable, type AsientoDelMayor } from '../dominio/cu192-libro'
import { crearFicha } from '../dominio/ficha-por-id'
import { nombreDelTipo, SITUACIONES, textosDelLibro } from '../textos-del-libro'
import { LineasDelAsiento } from './lineas-del-asiento'

/** CU-192 · un asiento: sus líneas, la operación que lo originó y su reversa, enlazada en los dos sentidos. Solo lectura. */
@Component({
  selector: 'ap-pantalla-de-asiento',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [CabeceraDePagina, ChipEstado, Esqueleto, EstadoDeError, EstadoVacio, Fecha, LineasDelAsiento, RouterLink, SeccionClaveValor],
  template: `
    <section class="pantalla">
      <ap-cabecera-de-pagina [eyebrow]="seccion" [titulo]="titulo()" [descripcion]="t.proposito">
        <a acciones class="enlace" routerLink="/contabilidad/asientos">{{ t.volver }}</a>
      </ap-cabecera-de-pagina>
      @switch (ficha.estado()) {
        @case ('cargando') { <ap-esqueleto [lineas]="6" [etiqueta]="t.cargando" /> }
        @case ('noEsta') { <ap-estado-vacio [titulo]="t.noEsta" [explicacion]="t.noEstaAyuda" /> }
        @case ('sinAcceso') { <ap-estado-vacio motivo="porPermiso" titulo="No tenés acceso a esto." [explicacion]="denegado" /> }
        @case ('error') { <ap-estado-de-error [titulo]="t.error" [mensaje]="ficha.error()?.mensaje" [trazaId]="ficha.error()?.trazaId" (reintentar)="cargar()" /> }
        @default {
          @if (ficha.vista(); as a) {
            <p class="linea">
              <ap-chip-estado [tono]="situaciones[a.situacion]!.tono">{{ situaciones[a.situacion]!.texto }}</ap-chip-estado>
              <span>{{ t.fecha }}: <ap-fecha [iso]="a.fecha" /></span>
            </p>
            @if (a.reversaDe) { <p class="linea aviso">{{ t.reversaDe }} <a class="enlace" [routerLink]="['/contabilidad/asientos', a.reversaDe]">{{ t.verCorregido }}</a></p> }
            @if (a.reversadoPor) { <p class="linea aviso">{{ t.reversadoPor }} <a class="enlace" [routerLink]="['/contabilidad/asientos', a.reversadoPor]">{{ t.verReversa }}</a></p> }
            <div class="cuerpo">
              <ap-lineas-del-asiento [asiento]="a" />
              <div class="columna">
                <section class="operacion" [attr.aria-label]="t.operacion">
                  <h2>{{ t.operacion }}</h2>
                  <p>{{ tipoDe(a) }}</p>
                  @if (a.operacion; as o) { <a class="enlace" [routerLink]="['/contabilidad/operaciones', o.clase, o.operacionId]">{{ t.verOperacion }}</a> }
                  @else { <p class="nota">{{ t.sinOperacion }}</p> }
                </section>
                <ap-seccion-clave-valor [titulo]="t.datos" [items]="datos(a)" />
              </div>
            </div>
          }
        }
      }
    </section>
  `,
  styleUrl: './enlace.css',
  styles: `
    .pantalla { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); min-width: 0; }
    .linea { display: flex; flex-wrap: wrap; align-items: center; gap: var(--s2) var(--s3); margin: 0; }
    .aviso { padding: var(--s2) var(--s4); border: var(--borde-fino) solid var(--border); border-radius: var(--r-md); background: var(--surface-2); }
    .cuerpo { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(100%, 24rem), 1fr)); gap: var(--s4); align-items: start; }
    .columna { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); min-width: 0; }
    .operacion { padding: var(--s4); background: var(--surface); border: var(--borde-fino) solid var(--border); border-radius: var(--r-lg); }
    h2 { margin: 0 0 var(--s2); font: var(--t-cuerpo-fuerte); }
    .operacion p { margin: 0; }
    .nota { color: var(--text-2); font: var(--t-cuerpo-chico); }
  `,
})
export class PantallaDeAsiento {
  /** `asientos/:asientoId`: seguir el enlace a la reversa cambia este valor sin volver a montar la pantalla. */
  readonly asientoId = input.required<string>()
  protected readonly seccion = textosDelLibro.seccion
  protected readonly t = textosDelLibro.asiento
  protected readonly denegado = textosDelLibro.libro.denegado
  protected readonly situaciones = SITUACIONES
  protected readonly ficha = crearFicha<AsientoDelMayor>()
  protected readonly titulo = computed(() => {
    const a = this.ficha.vista()
    return a ? this.t.titulo(a.numero) : this.t.generico
  })
  protected readonly tipoDe = (a: AsientoDelMayor) => nombreDelTipo(a.operacion?.tipoDeMovimiento ?? a.origenTipo)
  private readonly libro = libroContable()

  constructor() {
    inject(ExplicadorDeVista).fijar(this.t.proposito)
    effect(() => {
      this.asientoId()
      untracked(() => this.cargar())
    })
  }

  protected cargar(): void {
    void this.ficha.cargar(() => this.libro.asiento(this.asientoId()))
  }

  protected datos(a: AsientoDelMayor) {
    return [
      { etiqueta: this.t.detalle, valor: a.glosa },
      { etiqueta: this.t.identificador, valor: a.asientoId, mono: true },
      { etiqueta: this.t.origen, valor: a.origenId, mono: true },
      ...(a.grupoId ? [{ etiqueta: this.t.grupo, valor: a.grupoId, mono: true }] : []),
    ]
  }
}
