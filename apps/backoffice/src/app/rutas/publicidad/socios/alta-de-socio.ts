import { ChangeDetectionStrategy, Component, inject } from '@angular/core'
import { Router, RouterLink } from '@angular/router'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { PASOS } from './dominio/pasos'
import type { ExpedienteDeSocio } from './dominio/tipos'
import { FormularioDeDatos } from './formulario-de-datos'
import { textosSocios } from './textos'

/** CU-143 · El primer paso del alta: abre el expediente y sigue, en el mismo asistente, con los documentos. */
@Component({
  selector: 'ap-alta-de-socio',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [CabeceraDePagina, FormularioDeDatos, RouterLink],
  template: `
    <section class="pantalla">
      <a class="volver" routerLink="/publicidad/socios">← {{ t.ficha.volver }}</a>
      <ap-cabecera-de-pagina [eyebrow]="donde" [titulo]="t.datos.tituloNuevo" [descripcion]="t.datos.propositoNuevo" />
      <ap-formulario-de-datos class="tarjeta" (listo)="seguir($event)" />
    </section>
  `,
  styles: `
    .pantalla { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); min-width: 0; max-width: 56rem; }
    .volver { color: var(--brand-texto); font: var(--t-cuerpo-fuerte); text-decoration: none; min-height: var(--area-tactil); display: inline-flex; align-items: center; justify-self: start; }
    .volver:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
    .tarjeta { padding: var(--s5); border: var(--borde-fino) solid var(--border); border-radius: var(--r-lg); background: var(--surface); }
  `,
})
export class AltaDeSocio {
  private readonly router = inject(Router)
  protected readonly t = textosSocios
  protected readonly donde = textosSocios.pasos.posicion(1, PASOS.length)

  protected seguir(e: ExpedienteDeSocio): void {
    void this.router.navigate(['/publicidad', 'socios', e.socioId], { queryParams: { paso: 'documentos' }, replaceUrl: true })
  }
}
