import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core'
import { RouterLink } from '@angular/router'
import { Boton } from '@aportaya/ui/boton/boton'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { formatearDia } from '@aportaya/ui/fecha/fecha'
import { TablaDeDatos, type Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import type { Tono } from '@aportaya/ui/tono/tono'
import type { SolicitudDeAdmision } from './dominio/cu68-admision'
import { textosAdmisiones } from './textos'

type FilaAdmision = SolicitudDeAdmision & { acciones?: string }

@Component({
  selector: 'ap-tabla-de-admisiones',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Boton, ChipEstado, RouterLink, TablaDeDatos],
  template: `
    <ap-tabla-de-datos
      [titulo]="titulo()"
      [columnas]="columnas()"
      [filas]="filas()"
      [identidad]="identidad"
      densidad="compacta"
      [cabecera]="true"
      [textoRegistros]="t.registros"
      [totalDeRegistros]="total()"
    >
      <ng-template #celda let-fila let-columna="columna">
        @switch (columna.clave) {
          @case ('solicitudId') {
            @if (conExpediente()) {
            <a [routerLink]="['/admisiones', fila.solicitudId]" class="enlace-mono" [title]="fila.solicitudId" [attr.aria-label]="'Abrir solicitud ' + fila.solicitudId">
              <code>{{ acortarUuid(fila.solicitudId) }}</code>
            </a>
            } @else { <code [title]="fila.solicitudId">{{ acortarUuid(fila.solicitudId) }}</code> }
          }
          @case ('postulante') { <strong>{{ fila.postulante }}</strong> }
          @case ('grupoCodigo') { <span class="chip-grupo">{{ fila.grupoCodigo }}</span> }
          @case ('cuposSolicitados') { <span class="cupos">{{ fila.cuposSolicitados }}</span> }
          @case ('puntaje') { <span class="puntaje">{{ puntaje(fila.puntaje) }}</span> }
          @case ('fechaSolicitud') { <time [attr.datetime]="fila.fechaSolicitud">{{ dia(fila.fechaSolicitud) }}</time> }
          @case ('estado') { <ap-chip-estado [tono]="tonoEstado(fila.escaladaEn ? 'ESCALADA' : fila.estado)">{{ estadoLegible(fila.escaladaEn && fila.estado === 'PENDIENTE' ? 'ESCALADA' : fila.estado) }}</ap-chip-estado> }
          @case ('acciones') {
            <ap-boton variante="fantasma" tamano="sm" icono="ojo" [routerLink]="['/admisiones', fila.solicitudId]">
              {{ t.verExpediente }}
            </ap-boton>
          }
          @default { {{ fila[columna.clave] }} }
        }
      </ng-template>
    </ap-tabla-de-datos>
  `,
  styles: `
    .enlace-mono { color: var(--color-primario); text-decoration: none; font-weight: 600; }
    .enlace-mono:hover { text-decoration: underline; }
    .chip-grupo { font-family: var(--f-mono, monospace); font-size: 0.85em; padding: var(--s1) var(--s2); border-radius: var(--r-sm); background: var(--surface-2); border: var(--borde-fino) solid var(--border); color: var(--text); }
    .cupos, .puntaje { font-variant-numeric: tabular-nums; font-weight: 500; }
    /* «20 oct 2026» en un renglón: la regla global parte el texto de las celdas y la fecha corta quedaba en dos. */
    time { white-space: nowrap; }
  `,
})
export class TablaDeAdmisiones {
  readonly filas = input.required<SolicitudDeAdmision[]>()
  readonly total = input.required<number>()
  readonly titulo = input<string>(textosAdmisiones.bandejaTitulo)
  /** `false`: sin enlaces al expediente, para quien puede ver la cola pero no entrar a Admisiones. */
  readonly conExpediente = input(true)

  protected readonly t = textosAdmisiones
  protected readonly identidad = (s: SolicitudDeAdmision) => s.solicitudId

  protected readonly columnas = computed(() => (this.conExpediente() ? this.todas : this.todas.filter((c) => c.clave !== 'acciones')))
  private readonly todas: Columna<FilaAdmision>[] = [
    { clave: 'solicitudId', titulo: 'Identificador', mono: true },
    { clave: 'postulante', titulo: 'Postulante', ordenable: true },
    { clave: 'grupoCodigo', titulo: 'Grupo', mono: true },
    { clave: 'cuposSolicitados', titulo: 'Cupos', numerica: true },
    { clave: 'puntaje', titulo: 'Puntaje', numerica: true },
    { clave: 'fechaSolicitud', titulo: 'Fecha', ordenable: true },
    { clave: 'estado', titulo: 'Estado' },
    { clave: 'acciones', titulo: 'Acción', fijaDerecha: true },
  ]

  /** El estado en palabras («Pendiente»), nunca el código del contrato en mayúsculas. */
  protected estadoLegible(estado: string): string {
    const texto = (estado ?? '').toLowerCase().replace(/_/g, ' ')
    return texto.charAt(0).toUpperCase() + texto.slice(1)
  }

  /** El puntaje con coma decimal, como el resto de las cifras («0,82»). */
  protected puntaje(valor: number | string | null | undefined): string {
    if (valor === null || valor === undefined || valor === '') return '—'
    const n = Number(valor)
    return Number.isFinite(n) ? n.toLocaleString('es-BO', { maximumFractionDigits: 2 }) : String(valor)
  }

  protected tonoEstado(estado: string): Tono {
    const est = estado.toUpperCase()
    if (est === 'ACEPTADA' || est === 'ACTIVO') return 'ok'
    if (est === 'RECHAZADA' || est === 'CANCELADA') return 'error'
    if (est === 'PENDIENTE' || est === 'ESCALADA') return 'aviso'
    return 'neutro'
  }

  protected dia(iso: string): string {
    if (!iso) return '—'
    return formatearDia(iso.slice(0, 10))
  }

  protected acortarUuid(uuid: string): string {
    if (!uuid || uuid.length <= 12) return uuid
    return `${uuid.slice(0, 8)}…`
  }
}
