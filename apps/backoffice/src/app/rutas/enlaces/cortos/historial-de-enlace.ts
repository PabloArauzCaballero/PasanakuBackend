import { ChangeDetectionStrategy, Component, effect, inject, input, untracked } from '@angular/core'
import { Boton } from '@aportaya/ui/boton/boton'
import { CabeceraDeSeccion } from '@aportaya/ui/cabecera-de-seccion/cabecera-de-seccion'
import { Esqueleto } from '@aportaya/ui/esqueleto/esqueleto'
import { EstadoDeError } from '@aportaya/ui/estado-de-error/estado-de-error'
import { EstadoVacio } from '@aportaya/ui/estado-vacio/estado-vacio'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import { Sesion } from '../../../nucleo/sesion'
import { crearNombresDeOperadores } from '../../configuracion/parametros/nombres-de-operadores'
import { historialDeEnlace } from '../dominio/cu185-enlaces'
import { textosEnlaces } from '../textos'

const t = textosEnlaces.historial

/** Quién cambió qué. Se vuelve a pedir cuando cambia la versión del enlace. */
@Component({
  selector: 'ap-historial-de-enlace',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Boton, CabeceraDeSeccion, Esqueleto, EstadoDeError, EstadoVacio, Fecha],
  template: `
    <ap-cabecera-de-seccion [titulo]="t.titulo" />
    @if (historial.error(); as e) { <ap-estado-de-error [mensaje]="e.mensaje" [trazaId]="e.trazaId" (reintentar)="historial.cargar(enlaceId())" /> }
    @if (historial.filas().length) {
      <ol>
        @for (c of historial.filas(); track c.cambioId) {
          <li>
            <p class="que"><strong>{{ t.acciones[c.accion] }}</strong> · {{ quien(c.hechoPor) }}</p>
            <ap-fecha [iso]="c.hechoEn" />
            @if (c.accion !== 'PAUSADO' && c.accion !== 'REANUDADO' && c.accion !== 'CREADO') {
              @if (c.antes) { <p>{{ t.antes }}: <span>{{ c.antes }}</span></p> }
              <p>{{ t.despues }}: <span>{{ c.despues }}</span></p>
            }
            @if (c.motivo) { <p>«{{ c.motivo }}»</p> }
          </li>
        }
      </ol>
      @if (historial.hayMas()) { <ap-boton variante="fantasma" [cargando]="historial.cargando()" (pulsado)="historial.mas(enlaceId())">{{ t.mas }}</ap-boton> }
    } @else if (historial.cargando()) {
      <ap-esqueleto [lineas]="4" etiqueta="Cargando el historial" />
    } @else if (!historial.error()) {
      <ap-estado-vacio [titulo]="t.vacio" [explicacion]="t.explicacionVacio" />
    }
  `,
  styles: `
    :host { display: grid; gap: var(--s3); min-width: 0; }
    ol { display: grid; gap: var(--s3); margin: 0; padding: 0; list-style: none; }
    li { display: grid; gap: var(--s1); padding-left: var(--s3); border-left: var(--borde-foco) solid var(--border); font: var(--t-cuerpo-chico); color: var(--text-2); }
    p { margin: 0; overflow-wrap: anywhere; }
    .que { color: var(--text); }
  `,
})
export class HistorialDeEnlace {
  private readonly yo = inject(Sesion).sujeto
  private readonly nombres = crearNombresDeOperadores(t)
  protected readonly t = t
  protected readonly historial = historialDeEnlace()
  readonly enlaceId = input.required<string>()
  readonly version = input.required<number>()

  constructor() {
    effect(() => {
      this.version()
      const id = this.enlaceId()
      untracked(() => this.historial.cargar(id))
    })
    effect(() => {
      const ids = [...new Set(this.historial.filas().map((c) => c.hechoPor))].filter((id) => id !== this.yo())
      untracked(() => this.nombres.resolver(ids))
    })
  }

  protected quien(id: string): string {
    return id === this.yo() ? t.vos : this.nombres.nombreDe(id)
  }
}
