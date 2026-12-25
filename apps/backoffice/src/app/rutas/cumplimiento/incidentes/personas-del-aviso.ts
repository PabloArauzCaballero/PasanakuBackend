import { ChangeDetectionStrategy, Component, effect, input, output, signal, untracked } from '@angular/core'
import { Boton } from '@aportaya/ui/boton/boton'
import { Esqueleto } from '@aportaya/ui/esqueleto/esqueleto'
import { EstadoDeError } from '@aportaya/ui/estado-de-error/estado-de-error'
import { formatearFecha } from '@aportaya/ui/fecha/fecha'
import type { AfectadoEnLista } from 'clientes/angular/cumplimiento'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { traducirError } from '../compartido/errores-de-cumplimiento'
import { crearAvisoALosAfectados, type SituacionDePersona } from './dominio/afectados'
import { medios, textosDeIncidente } from './textos'

/** CU-55 · los identificadores en una situación. No se piden solos: mirarlos deja rastro, así que lo decide quien mira. */
@Component({
  selector: 'ap-personas-del-aviso',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Boton, Esqueleto, EstadoDeError],
  styleUrl: '../descargos/descargos.css',
  template: `
    @if (ids(); as lista) {
      @if (lista.length === 0 && !cargando() && !error()) { <p class="aviso" role="status">{{ t.vacio }}</p> }
      <ul class="referencias" [attr.aria-label]="titulo()">
        @for (p of lista; track p.usuarioId) { 
          <li class="persona">
            <span class="mono">{{ p.usuarioId }}</span>
            @if (p.porOtroMedio; as m) { <span>{{ medio(m.medio) }} · {{ fecha(m.cuando) }}</span> }
            @if (conRegistro()) { <ap-boton tamano="sm" (pulsado)="registrar.emit(p.usuarioId)"><span aria-hidden="true">{{ otro.registrar }}</span><span class="solo-lector">{{ otro.registrar + ', ' + otro.persona(p.usuarioId) }}</span></ap-boton> }
          </li>
        }
      </ul>
    } @else {
      <p class="aviso">{{ t.rastro }}</p>
    }
    @if (cargando()) { <ap-esqueleto [lineas]="3" [etiqueta]="t.cargando" /> }
    @else if (error(); as e) { <ap-estado-de-error [titulo]="t.error" [mensaje]="e.mensaje" [trazaId]="e.trazaId" (reintentar)="pedir()" /> }
    @else if (!ids() || siguiente()) {
      <div class="acciones"><ap-boton icono="ojo" (pulsado)="pedir()">{{ ids() ? t.mas : t.ver }}</ap-boton></div>
    }
  `,
  styles: `.persona { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: var(--s2); } .solo-lector { position: absolute; width: var(--borde-fino); height: var(--borde-fino); overflow: hidden; clip-path: inset(50%); white-space: nowrap; }
    :host { display: flex; flex-direction: column; gap: var(--s3); min-width: 0; }`,
})
export class PersonasDelAviso {
  readonly incidenteId = input.required<string>()
  readonly situacion = input.required<SituacionDePersona>()
  readonly titulo = input.required<string>()
  readonly conRegistro = input(false)
  /** Cuántas veces releyó la pantalla: lo que se había pedido quedó viejo y se cierra. */
  readonly lectura = input(0)
  readonly registrar = output<string>()
  protected readonly otro = textosDeIncidente.otroMedio
  protected readonly fecha = (iso: string) => formatearFecha(iso)
  protected readonly medio = (m: string) => medios.find((x) => x.valor === m)?.texto ?? m
  protected readonly t = textosDeIncidente.personas
  private readonly api = crearAvisoALosAfectados()
  protected readonly ids = signal<AfectadoEnLista[] | undefined>(undefined)
  protected readonly siguiente = signal<string | undefined>(undefined)
  protected readonly cargando = signal(false)
  protected readonly error = signal<ErrorTraducido | undefined>(undefined)

  constructor() {
    effect(() => {
      this.lectura()
      untracked(() => {
        this.ids.set(undefined)
        this.siguiente.set(undefined)
        this.error.set(undefined)
      })
    })
  }

  protected pedir(): void {
    if (this.cargando()) return
    this.cargando.set(true)
    this.error.set(undefined)
    this.api.personas(this.incidenteId(), this.situacion(), this.siguiente()).subscribe({
      next: (p) => {
        this.ids.update((antes) => [...(antes ?? []), ...p.items])
        this.siguiente.set(p.proximoDespuesDe)
        this.cargando.set(false)
      },
      error: (x: unknown) => {
        this.error.set(traducirError(x))
        this.cargando.set(false)
      },
    })
  }
}
