import { ChangeDetectionStrategy, Component, input, output } from '@angular/core'
import { Boton } from '@aportaya/ui/boton/boton'
import { Icono } from '@aportaya/ui/icono/icono'
import { Tooltip } from '@aportaya/ui/tooltip/tooltip'
import type { Carpeta, FiltroDeCarpeta } from '../dominio/modelo'
import { MAXIMO_DE_CARPETAS } from '../dominio/modelo'
import { textoDeNoLeidos } from './formato'

/**
 * Columna de carpetas de la bandeja (CU-155): «Todas», «Sin carpeta» y las propias del socio con su
 * cantidad de no leídas. Presentacional: no sabe de HTTP; emite la intención y la decide el contenedor.
 * El filtro activo se anuncia con `aria-current`, no solo con color (regla 95.4.6).
 */
@Component({
  selector: 'ap-chat-lista-de-carpetas',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Boton, Icono, Tooltip],
  template: `
    <h2 class="titulo" [id]="id + '-titulo'">Carpetas</h2>
    <ul class="lista" [attr.aria-labelledby]="id + '-titulo'">
      <li>
        <button type="button" class="filtro" [attr.aria-current]="filtro().tipo === 'TODAS' ? 'true' : null" (click)="elegir.emit({ tipo: 'TODAS' })">
          <ap-icono nombre="bandeja" tamano="s4" /><span class="nombre">Todas</span>
          @if (noLeidosTotales() > 0) { <span class="contador"><span aria-hidden="true">{{ noLeidosTotales() }}</span><span class="sr">{{ textoDeNoLeidos(noLeidosTotales()) }}</span></span> }
        </button>
      </li>
      <li>
        <button type="button" class="filtro" [attr.aria-current]="filtro().tipo === 'SIN_CARPETA' ? 'true' : null" (click)="elegir.emit({ tipo: 'SIN_CARPETA' })">
          <ap-icono nombre="lista" tamano="s4" /><span class="nombre">Sin carpeta</span>
        </button>
      </li>
      @for (c of carpetas(); track c.carpetaId) {
        <li class="propia">
          <button type="button" class="filtro" [attr.aria-current]="activa(c) ? 'true' : null" (click)="elegir.emit({ tipo: 'CARPETA', carpetaId: c.carpetaId })">
            <ap-icono nombre="carpeta" tamano="s4" /><span class="nombre">{{ c.nombre }}</span>
            @if (c.noLeidas > 0) { <span class="contador"><span aria-hidden="true">{{ c.noLeidas }}</span><span class="sr">{{ textoDeNoLeidos(c.noLeidas) }}</span></span> }
          </button>
          <span class="acciones">
            <ap-tooltip texto="Renombrar"><button type="button" class="icono" [attr.aria-label]="'Renombrar la carpeta ' + c.nombre" (click)="renombrar.emit(c)"><ap-icono nombre="editar" tamano="s4" /></button></ap-tooltip>
            <ap-tooltip texto="Borrar"><button type="button" class="icono" [attr.aria-label]="'Borrar la carpeta ' + c.nombre" (click)="borrar.emit(c)"><ap-icono nombre="eliminar" tamano="s4" /></button></ap-tooltip>
          </span>
        </li>
      }
    </ul>
    <ap-boton variante="fantasma" icono="mas" [deshabilitado]="enElTope()" (pulsado)="crear.emit()">Nueva carpeta</ap-boton>
    @if (enElTope()) { <p class="tope">Llegaste a {{ maximo }} carpetas. Borrá una que no uses para crear otra.</p> }
  `,
  styles: `
    :host { display: flex; flex-direction: column; gap: var(--s2); min-width: 0; }
    .titulo { font: var(--t-eyebrow); letter-spacing: var(--t-eyebrow-track); text-transform: uppercase; color: var(--text-3); margin: 0; padding: 0 var(--s2); }
    .lista { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: var(--s1); }
    li { display: flex; align-items: center; gap: var(--s1); min-width: 0; }
    .filtro { flex: 1; min-width: 0; display: flex; align-items: center; gap: var(--s2); min-height: var(--area-tactil); padding: 0 var(--s2); border: var(--borde-fino) solid transparent; border-radius: var(--r-md); background: transparent; color: var(--text-2); font: var(--t-cuerpo); text-align: start; cursor: pointer; }
    .filtro:hover { background: var(--surface-2); }
    .filtro[aria-current='true'] { background: var(--brand-bg); color: var(--brand-texto); border-color: var(--brand); font: var(--t-cuerpo-fuerte); }
    .filtro:focus-visible, .icono:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
    .nombre { flex: 1; min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
    .contador { min-width: var(--s5); padding: 0 var(--s1); border-radius: var(--r-pill); background: var(--accent); color: var(--accent-ink); font: var(--t-etiqueta); text-align: center; }
    .acciones { display: inline-flex; }
    .icono { display: inline-flex; align-items: center; justify-content: center; width: var(--area-tactil); height: var(--area-tactil); padding: 0; border: 0; border-radius: var(--r-pill); background: transparent; color: var(--text-3); cursor: pointer; }
    .icono:hover { background: var(--surface-2); color: var(--text); }
    /* Solo para lector de pantalla: el número visible es aria-hidden y esto lo dice con palabras. */
    .sr { position: absolute; width: var(--borde-fino); height: var(--borde-fino); margin: calc(var(--borde-fino) * -1); overflow: hidden; clip-path: inset(50%); white-space: nowrap; }
    .tope { margin: 0; padding: 0 var(--s2); font: var(--t-ayuda); color: var(--text-2); }
  `,
})
export class ListaDeCarpetas {
  private static secuencia = 0
  readonly id = `ap-chat-carpetas-${++ListaDeCarpetas.secuencia}`
  protected readonly maximo = MAXIMO_DE_CARPETAS
  protected readonly textoDeNoLeidos = textoDeNoLeidos

  readonly carpetas = input.required<readonly Carpeta[]>()
  readonly filtro = input.required<FiltroDeCarpeta>()
  readonly noLeidosTotales = input(0)
  readonly enElTope = input(false)

  readonly elegir = output<FiltroDeCarpeta>()
  readonly crear = output<void>()
  readonly renombrar = output<Carpeta>()
  readonly borrar = output<Carpeta>()

  protected activa(c: Carpeta): boolean {
    const f = this.filtro()
    return f.tipo === 'CARPETA' && f.carpetaId === c.carpetaId
  }
}
