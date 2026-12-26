import { CabeceraDeSeccion } from '@aportaya/ui/cabecera-de-seccion/cabecera-de-seccion'
import { ChangeDetectionStrategy, Component, DestroyRef, ElementRef, afterNextRender, inject } from '@angular/core'
import { ActivatedRoute } from '@angular/router'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { modulosExplicaciones } from '../../../nucleo/explicaciones'
import { CATALOGO_DE_TUTORIALES } from '../catalogo/catalogo'
import { ProcedimientoVerificacion } from './procedimiento-verificacion'
import { guiaDeProcedimientos } from './guia'

/**
 * The single internal procedures guide: one section per module and, inside, one per view, each written once.
 * Screens do not carry their own «how it works» any more; they link here with the section in the fragment
 * («Ver procedimiento»), and this page scrolls to that section and moves focus to it.
 */
@Component({
  selector: 'ap-pantalla-guia-de-procedimientos',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [CabeceraDeSeccion, CabeceraDePagina, ProcedimientoVerificacion],
  template: `
    <ap-cabecera-de-pagina eyebrow="Ayuda" titulo="Guía de procedimientos" descripcion="Para qué sirve cada módulo y cada pantalla, sus procedimientos paso a paso y cómo funciona por dentro. Cada pantalla enlaza a su sección con «Ver procedimiento»." />
    <nav class="indice" aria-label="Módulos de la guía">
      <ul>
        @for (m of guia; track m.id) { <li><a [href]="'#' + m.id" (click)="ir($event, m.id)">{{ m.titulo }}</a></li> }
      </ul>
    </nav>
    @for (m of guia; track m.id) {
      <section class="modulo" [id]="m.id" [attr.aria-labelledby]="'t-' + m.id" tabindex="-1">
        <ap-cabecera-de-seccion [idTitulo]="'t-' + m.id" [titulo]="m.titulo" />
        <dl class="planos">
          <dt>Para qué sirve</dt><dd>{{ m.negocio }}</dd>
          <dt>Cómo funciona</dt><dd>{{ m.sistemas }}</dd>
        </dl>
        @if (m.titulo === 'Cumplimiento') {
          <article id="proc-verificacion-identidad" aria-labelledby="t-verificacion-identidad" tabindex="-1">
            <h3 id="t-verificacion-identidad">Verificación de identidad</h3>
            <ap-procedimiento-verificacion />
          </article>
        }
        @for (t of m.pasoAPaso; track t.id) {
          <article class="paso-a-paso" [id]="t.id" [attr.aria-labelledby]="'t-' + t.id" tabindex="-1">
            <h3 [id]="'t-' + t.id">Paso a paso: {{ t.titulo }}</h3>
            <p class="resumen">{{ t.descripcion }}</p>
            <ol>@for (p of t.pasos; track $index) { <li><strong>{{ p.titulo }}.</strong> {{ p.descripcion }}</li> }</ol>
          </article>
        }
        @for (v of m.vistas; track v.id) {
          <article class="vista" [id]="v.id" [attr.aria-labelledby]="'t-' + v.id" tabindex="-1">
            <h3 [id]="'t-' + v.id">{{ v.titulo }}</h3>
            <p class="rutas">@for (r of v.rutas; track r; let ultima = $last) { <code>{{ r }}</code>@if (!ultima) {, } }</p>
            <dl class="planos">
              @if (v.negocio) { <dt>Para qué sirve</dt><dd>{{ v.negocio }}</dd> }
              @if (v.sistemas) { <dt>Cómo funciona</dt><dd>{{ v.sistemas }}</dd> }
            </dl>
          </article>
        }
      </section>
    }
  `,
  styles: `
    :host { display: grid; grid-template-columns: minmax(0, 1fr); overflow-wrap: anywhere; gap: var(--s5); padding: var(--s5); max-width: 72rem; min-width: 0; }
        .indice ul { list-style: none; margin: 0; padding: 0; display: flex; flex-wrap: wrap; gap: var(--s2); }
    .indice a { display: inline-flex; align-items: center; min-height: var(--area-tactil); padding: 0 var(--s3); border: var(--borde-fino) solid var(--border); border-radius: var(--r-pill); color: var(--brand-texto); font: var(--t-cuerpo-chico); font-weight: 600; text-decoration: none; }
    .indice a:hover { background: var(--brand-bg); }
    a:focus-visible, section:focus-visible, article:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
    .modulo { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s3); padding: var(--s5); border: var(--borde-fino) solid var(--border); border-radius: var(--r-lg); background: var(--surface); scroll-margin-top: calc(var(--s7) * 2); }
    .paso-a-paso { display: grid; gap: var(--s2); padding: var(--s3) var(--s4); border-radius: var(--r-md); background: var(--surface-2); scroll-margin-top: calc(var(--s7) * 2); }
    .resumen { margin: 0; font: var(--t-cuerpo-chico); color: var(--text-2); }
    ol { display: grid; gap: var(--s1); margin: 0; padding-left: var(--s5); font: var(--t-cuerpo-chico); color: var(--text-2); max-width: 75ch; }
    li strong { color: var(--text); }
    .vista { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s2); padding-top: var(--s3); border-top: var(--borde-fino) solid var(--border); scroll-margin-top: calc(var(--s7) * 2); }
    h3 { margin: 0; font: var(--t-cuerpo-fuerte); color: var(--text); }
    .rutas { margin: 0; font: var(--t-cuerpo-chico); color: var(--text-3); overflow-wrap: anywhere; }
    .planos { display: grid; grid-template-columns: minmax(8rem, max-content) 1fr; gap: var(--s1) var(--s4); margin: 0; }
    dt { font: var(--t-cuerpo-chico); font-weight: 600; color: var(--text-2); }
    dd { margin: 0; font: var(--t-cuerpo-chico); color: var(--text-2); max-width: 75ch; }
    @media (max-width: 40rem) { :host { padding: var(--s4); } .modulo { padding: var(--s4); } .planos { grid-template-columns: minmax(0, 1fr); } dd { margin-bottom: var(--s2); } }
  `,
})
export class PantallaGuiaDeProcedimientos {
  protected readonly guia = guiaDeProcedimientos(modulosExplicaciones, CATALOGO_DE_TUTORIALES)
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef)

  constructor() {
    const fragmento = inject(ActivatedRoute).fragment
    const destroyRef = inject(DestroyRef)
    afterNextRender(() => {
      const sub = fragmento.subscribe((id) => id && this.enfocar(id))
      destroyRef.onDestroy(() => sub.unsubscribe())
    })
  }

  protected ir(evento: Event, id: string): void {
    evento.preventDefault()
    history.replaceState(history.state, '', `${location.pathname}${location.search}#${id}`)
    this.enfocar(id)
  }

  private enfocar(id: string): void {
    // getElementById: the fragment is user input and never becomes a selector.
    const destino = this.host.nativeElement.ownerDocument.getElementById(id)
    if (!destino || !this.host.nativeElement.contains(destino)) return
    const reducido = matchMedia('(prefers-reduced-motion: reduce)').matches
    destino.scrollIntoView({ behavior: reducido ? 'auto' : 'smooth', block: 'start' })
    destino.focus({ preventScroll: true })
  }
}
