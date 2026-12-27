import { ChangeDetectionStrategy, Component, input } from '@angular/core'
import { Icono } from '@aportaya/ui/icono/icono'

/**
 * El marco de las pantallas públicas del portal (ingreso e invitación): franja de marca y una tarjeta centrada con
 * ceja, título y bajada; el contenido se proyecta. Compuesto en el portal desde átomos de `@aportaya/ui`: el del
 * backoffice no vive en el sistema de diseño (brecha registrada para extraerlo).
 */
@Component({
  selector: 'ap-marco-de-acceso',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Icono],
  template: `
    <main>
      <section class="lado" aria-labelledby="titulo-de-acceso">
        <p class="marca"><ap-icono nombre="tarjeta" tamano="s6" /><span><strong>AportaYa</strong> · Portal del socio</span></p>
        <div class="tarjeta">
          <div class="cabecera">
            <p class="ceja">{{ ceja() }}</p>
            <h1 id="titulo-de-acceso" tabindex="-1">{{ titulo() }}</h1>
            @if (bajada()) { <p class="bajada">{{ bajada() }}</p> }
          </div>
          <ng-content />
          <p class="nota"><ap-icono nombre="candado" tamano="s4" />Nunca te vamos a pedir tu clave ni tus códigos por mensaje, correo o llamada.</p>
        </div>
      </section>
    </main>
  `,
  styles: `
    main { min-height: 100dvh; display: flex; background: var(--bg); }
    .lado { flex: 1; min-width: 0; display: flex; flex-direction: column; align-items: center; justify-content: center; gap: var(--s5); padding: var(--s5) var(--s4); background: radial-gradient(circle at 85% 0%, color-mix(in srgb, var(--brand) 10%, transparent), transparent 45%); }
    .marca { display: flex; align-items: center; gap: var(--s2); margin: 0; color: var(--brand-texto); font: var(--t-cuerpo); }
    .marca span { color: var(--text-2); }
    .marca strong { color: var(--text); }
    .tarjeta { width: 100%; max-width: 30rem; display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); padding: var(--s6) var(--s5); border: var(--borde-fino) solid var(--border); border-radius: var(--r-xl); background: var(--surface); box-shadow: var(--sombra-2); }
    .cabecera { display: grid; gap: var(--s1); }
    .ceja { margin: 0; font: var(--t-etiqueta); letter-spacing: .06em; text-transform: uppercase; color: var(--brand-texto); }
    h1 { margin: 0; font: var(--t-titulo-1); color: var(--text); }
    h1:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
    .bajada { margin: 0; font: var(--t-cuerpo); color: var(--text-2); }
    .nota { display: flex; gap: var(--s2); align-items: flex-start; margin: 0; padding-top: var(--s4); border-top: var(--borde-fino) solid var(--border); font: var(--t-cuerpo-chico); color: var(--text-2); }
  `,
})
export class MarcoDeAcceso {
  readonly ceja = input.required<string>()
  readonly titulo = input.required<string>()
  readonly bajada = input<string>()
}
