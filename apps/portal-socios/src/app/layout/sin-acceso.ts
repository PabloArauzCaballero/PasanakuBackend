import { ChangeDetectionStrategy, Component } from '@angular/core'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { EstadoVacio } from '@aportaya/ui/estado-vacio/estado-vacio'

/** Una ruta que el rol no puede abrir: se explica sin confirmar qué hay detrás (regla 95.6.1, 403/404 neutros). */
@Component({
  selector: 'ap-sin-acceso',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [CabeceraDePagina, EstadoVacio],
  template: `
    <ap-cabecera-de-pagina titulo="Sin acceso" />
    <ap-estado-vacio motivo="porPermiso" icono="candado" titulo="Esta sección no está disponible para tu rol" explicacion="Si necesitás usarla, pedile a quien administra tu negocio en AportaYa que cambie tu rol. Mientras tanto, elegí otra sección del menú." />
  `,
  styles: `:host { display: grid; gap: var(--s4); }`,
})
export class SinAcceso {}
