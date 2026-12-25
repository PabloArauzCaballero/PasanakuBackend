import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { EstadoDePantalla } from '@aportaya/ui/estado-de-pantalla/estado-de-pantalla'
import { Paginacion } from '@aportaya/ui/paginacion/paginacion'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import { Sesion } from '../../../nucleo/sesion'
import { POR_PAGINA, nombresDeGrupos, recursoDeGruposTrabados, type PaginaDeGruposTrabados } from './dominio/grupos-trabados'
import { TarjetaDeGrupoTrabado } from './tarjeta-de-grupo-trabado'
import { textosGruposTrabados } from './textos'

/**
 * CU-66 y CU-67 · los grupos frenados por alguien que no paga, del que lleva más tiempo al más reciente. Solo lectura: si el
 * servidor tiene apagadas las acciones, la pantalla lo dice y no muestra ningún botón que no vaya a funcionar.
 */
@Component({
  selector: 'ap-pantalla-de-grupos-trabados',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, CabeceraDePagina, EstadoDePantalla, Paginacion, TarjetaDeGrupoTrabado],
  template: `
    <section class="pantalla">
      <ap-cabecera-de-pagina eyebrow="Operación" [titulo]="t.titulo" [descripcion]="t.proposito" />
      <ap-estado-de-pantalla [recurso]="grupos" [vacio]="esVacio" [mensajeVacio]="t.vacio" [explicacionVacio]="t.explicacionVacio" [etiquetaDeCarga]="t.cargando" (reintentar)="grupos.reload()">
        @if (grupos.hasValue() && grupos.value(); as p) {
          <div class="lista">
            @if (!p.accionesHabilitadas) { <ap-alerta tono="info">{{ t.apagado }}</ap-alerta> }
            @for (g of p.items; track g.grupoId) {
              <ap-tarjeta-de-grupo-trabado [grupo]="g" [nombre]="nombres().get(g.grupoId) ?? t.grupoSinNombre(g.grupoId)" [puedeVerExpediente]="verExpediente" [puedeVerCifras]="verCifras" />
            }
            @if (p.total > porPagina) { <ap-paginacion [(pagina)]="pagina" [porPagina]="porPagina" [totalDeFilas]="p.total" nombreDeRegistros="grupos" /> }
          </div>
        }
      </ap-estado-de-pantalla>
    </section>
  `,
  styles: `
    .pantalla, .lista { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); min-width: 0; }
  `,
})
export class PantallaDeGruposTrabados {
  private readonly sesion = inject(Sesion)
  protected readonly t = textosGruposTrabados
  protected readonly porPagina = POR_PAGINA
  protected readonly pagina = signal(1)
  protected readonly grupos = recursoDeGruposTrabados(this.pagina)
  protected readonly nombres = nombresDeGrupos()
  protected readonly verExpediente = this.sesion.puede('INCUMPLIMIENTO_RESOLVER')
  protected readonly verCifras = this.sesion.puede('BILLETERA_VER_TERCEROS')
  protected readonly esVacio = (p: PaginaDeGruposTrabados): boolean => p.items.length === 0

  constructor() {
    inject(ExplicadorDeVista).fijar(textosGruposTrabados.proposito)
  }
}
