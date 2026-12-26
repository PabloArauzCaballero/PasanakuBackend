import { ChangeDetectionStrategy, Component, InjectionToken, PendingTasks, computed, effect, inject, input, signal, untracked } from '@angular/core'
import { RouterLink } from '@angular/router'
import { Icono } from '@aportaya/ui/icono/icono'
import { RUTA_DE_LA_GUIA } from '../rutas/ayuda/procedimientos/ruta-de-la-guia'
import { UrlActual } from './url-actual'

/** La guía trae los textos de todos los módulos: se pide aparte, después de la primera carga. */
export const CARGAR_LA_GUIA = new InjectionToken<() => Promise<{ anclaDeProcedimiento(url: string): string | null }>>('CARGAR_LA_GUIA', {
  factory: () => () => import('../rutas/ayuda/procedimientos/guia'),
})

/**
 * «Sobre esta pantalla»: las notas de la vista detrás de un botón ⓘ en la cabecera fija, en un panel que flota.
 * Antes eran una franja plegada arriba de cada pantalla que repetía la descripción de la cabecera y empujaba el
 * contenido 70 px hacia abajo (2026-10-27). Al cambiar de pantalla el panel se cierra; `Escape` también lo cierra.
 *
 * Next to it, the only procedure a screen carries (L14, 2026-12-12): a quiet «Ver procedimiento» link to its section
 * of the single guide in Ayuda. Screens no longer explain «how it works» themselves; with no section for the URL,
 * no link is drawn (never a link to nowhere).
 */
@Component({
  selector: 'ap-nota-de-la-vista',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Icono, RouterLink],
  host: { '(keydown.escape)': 'abierta.set(false)' },
  template: `
    @if (texto()) {
    <button type="button" [attr.aria-expanded]="abierta()" aria-controls="nota-de-la-vista" aria-label="Sobre esta pantalla" title="Sobre esta pantalla" (click)="abierta.set(!abierta())">
      <ap-icono nombre="info" tamano="s4" />
    </button>
    @if (abierta()) {
      <div id="nota-de-la-vista" class="nota" role="note"><p>{{ texto() }}</p></div>
    }
    }
    @if (hayEnlace()) {
      <a class="procedimiento" data-tutorial-id="ver-procedimiento" [routerLink]="guia" [fragment]="ancla() ?? undefined" aria-label="Ver procedimiento de esta pantalla" title="Ver procedimiento de esta pantalla">
        <ap-icono nombre="libro" tamano="s4" /><span class="texto">Ver procedimiento</span>
      </a>
    }
  `,
  styles: `
    :host { position: relative; flex: none; display: inline-flex; align-items: center; gap: var(--s1); }
    button { display: inline-flex; align-items: center; justify-content: center; width: var(--area-tactil); height: var(--area-tactil); border: 0; border-radius: var(--r-pill); background: transparent; color: var(--text-3); cursor: pointer; transition: color var(--mov-micro) ease-out, background-color var(--mov-micro) ease-out; }
    button:hover, button[aria-expanded='true'] { color: var(--brand-texto); background: var(--surface-2); }
    button:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
    .nota { position: absolute; top: calc(100% + var(--s2)); left: calc(var(--s7) * -4); z-index: 20; width: min(36rem, calc(100vw - var(--s6))); padding: var(--s3) var(--s4); border: var(--borde-fino) solid var(--border); border-radius: var(--r-lg); background: var(--surface); box-shadow: var(--sombra-3); }
    .procedimiento { display: inline-flex; align-items: center; gap: var(--s1); min-height: var(--area-tactil); padding: 0 var(--s2); border-radius: var(--r-pill); color: var(--text-3); font: var(--t-cuerpo-chico); text-decoration: none; white-space: nowrap; transition: color var(--mov-micro) ease-out, background-color var(--mov-micro) ease-out; }
    .procedimiento:hover { color: var(--brand-texto); background: var(--surface-2); text-decoration: underline; }
    .procedimiento:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
    @media (max-width: 40rem) { .procedimiento .texto { display: none; } }
    @media (prefers-reduced-motion: reduce) { button, .procedimiento { transition: none; } }
    .nota p { margin: 0; font: var(--t-cuerpo-chico); color: var(--text-2); }
  `,
})
export class NotaDeLaVista {
  readonly texto = input<string | null>(null)
  readonly abierta = signal(false)
  private readonly url = inject(UrlActual).url
  protected readonly guia = RUTA_DE_LA_GUIA
  private readonly pendientes = inject(PendingTasks)
  private readonly cargarLaGuia = inject(CARGAR_LA_GUIA)
  private readonly anclaDe = signal<((url: string) => string | null) | null>(null)
  /** No se pudo bajar (sin red, o se publicó otra versión): el enlace lleva a la guía entera y se vuelve a pedir al navegar. */
  private readonly fallo = signal(false)
  private pidiendo = false
  /** Se navegó con un pedido en vuelo: si ese falla, la pantalla nueva todavía no tuvo el suyo. */
  private otraVez = false
  protected readonly ancla = computed(() => this.anclaDe()?.(this.url()) ?? null)
  protected readonly hayEnlace = computed(() => this.ancla() !== null || (this.fallo() && !this.url().startsWith(RUTA_DE_LA_GUIA)))

  constructor() {
    effect(() => {
      this.url()
      untracked(() => {
        this.abierta.set(false)
        this.pedirLaGuia()
      })
    })
  }

  private pedirLaGuia(): void {
    if (this.anclaDe()) return
    if (this.pidiendo) {
      this.otraVez = true
      return
    }
    this.pidiendo = true
    this.otraVez = false
    void this.pendientes.run(async () => {
      try {
        const { anclaDeProcedimiento } = await this.cargarLaGuia()
        this.anclaDe.set((url) => anclaDeProcedimiento(url))
        this.fallo.set(false)
      } catch {
        this.fallo.set(true)
      } finally {
        this.pidiendo = false
        if (this.otraVez) this.pedirLaGuia()
      }
    })
  }
}
