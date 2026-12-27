import { afterNextRender, ChangeDetectionStrategy, Component, ElementRef, inject, Injector, signal, viewChild } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { Campo } from '@aportaya/ui/campo/campo'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import { ListaDeOpciones } from '@aportaya/ui/lista-de-opciones/lista-de-opciones'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { Sesion } from '../../../nucleo/sesion'
import { accionesDeAvisos, APROBAR_AVISOS, errorDeAviso, type Politica } from '../dominio/cu180-avisos'
import { comoOpciones, HORAS, politicaEnPalabras } from './textos-de-avisos'

type Cambio = NonNullable<Politica['propuesta']>
const entero = (v: string, hasta: number) => (/^\d{1,2}$/.test(v.trim()) && Number(v) >= 1 && Number(v) <= hasta ? Number(v) : null)

/**
 * CU-181 · cuándo no se molesta a nadie y cuántos avisos recibe cada persona. Rige para todos los avisos. Se cambia entre
 * dos: una persona lo pide y otra lo aprueba. Lo pedido se muestra al lado de lo que rige, sin mezclarlos; quién puede qué
 * lo decide el servidor.
 */
@Component({
  selector: 'ap-politica-de-avisos',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, Campo, Dialogo, ErrorDeEnvio, ListaDeOpciones],
  template: `
    <section class="tarjeta" aria-labelledby="titulo-politica">
      <h2 id="titulo-politica" #titulo tabindex="-1">Cuidado de las personas</h2>
      @if (politica(); as p) {
        <p>{{ enPalabras(p) }}</p>
        @if (p.provisoria) { <ap-alerta tono="aviso">Estos valores son provisorios: falta que alguien del negocio los confirme.</ap-alerta> }
        @if (hecho(); as h) { <ap-alerta tono="ok">{{ h }}</ap-alerta> }
        @if (p.propuesta; as c) {
          <div class="propuesta">
            <h3>Cambio pedido, todavía no rige</h3>
            <p>{{ enPalabras(c) }}</p>
            @if (c.esPropia) { <p>Lo pediste vos: lo tiene que aprobar otra persona.</p> }
            @else if (!puedeAprobar()) { <p>Espera a que lo apruebe alguien con ese permiso.</p> }
            <div class="acciones">
              @if (!c.esPropia && puedeAprobar()) { <ap-boton tamano="sm" (pulsado)="preguntar('aprobar', c)">Aprobar el cambio</ap-boton> }
              <ap-boton variante="secundario" tamano="sm" (pulsado)="preguntar('descartar', c)">Descartar el cambio</ap-boton>
            </div>
          </div>
        } @else { <ap-boton icono="editar" tamano="sm" (pulsado)="abrir(p)">Pedir un cambio</ap-boton> }
      } @else if (falla(); as f) {
        <ap-alerta tono="error">{{ f.mensaje }}</ap-alerta>
        <ap-boton icono="recarga" tamano="sm" (pulsado)="cargar()">Volver a intentar</ap-boton>
      } @else { <p role="status">Cargando el horario de descanso…</p> }
    </section>
    <ap-dialogo titulo="Horario de descanso y tope" textoDeConfirmar="Pedir aprobación" [(abierto)]="abierto" [cargando]="guardando()" (confirmar)="guardar()" (cancelar)="abierto.set(false)">
      <div class="campos">
        <ap-lista-de-opciones etiqueta="No molestar desde las" [opciones]="horas" [(valor)]="desde" />
        <ap-lista-de-opciones etiqueta="Hasta las" [opciones]="horas" [(valor)]="hasta" [error]="desde() === hasta() ? 'Tiene que ser otra hora.' : undefined" />
        <ap-campo etiqueta="Avisos por persona, como máximo" modoDeEntrada="numeric" ayuda="De 1 a 30." [(valor)]="maximo" [error]="intento() && !maximoValido() ? 'Un número de 1 a 30.' : undefined" />
        <ap-campo etiqueta="Cada cuántos días" modoDeEntrada="numeric" ayuda="De 1 a 90." [(valor)]="dias" [error]="intento() && !diasValidos() ? 'Un número de 1 a 90.' : undefined" />
      </div>
      <p>Cuando otra persona lo apruebe, va a valer para todos los avisos comerciales, también para los que ya están saliendo. Los avisos de la cuenta de cada persona no cambian.</p>
      <ap-error-de-envio [error]="error()" />
    </ap-dialogo>
    @if (enDecision(); as c) {
      <ap-dialogo [titulo]="decision() === 'aprobar' ? 'Aprobar el cambio' : 'Descartar el cambio'" [textoDeConfirmar]="decision() === 'aprobar' ? 'Aprobar y aplicar' : 'Descartar'" [destructivo]="decision() === 'descartar'" [(abierto)]="decidiendo" [cargando]="guardando()" (confirmar)="decidir(c.id)" (cancelar)="decidiendo.set(false)">
        @if (decision() === 'aprobar') {
          <p>Hoy: {{ enPalabras(politica()!) }}</p>
          <p>Desde ahora: {{ enPalabras(c) }}</p>
        } @else { <p>Sigue rigiendo lo de hoy: {{ enPalabras(politica()!) }}</p> }
        <ap-error-de-envio [error]="error()" />
      </ap-dialogo>
    }
  `,
  styles: `
    .tarjeta { display: grid; gap: var(--s3); justify-items: start; padding: var(--s4); border: var(--borde-fino) solid var(--border); border-radius: var(--r-lg); background: var(--surface); }
    h2 { margin: 0; font: var(--t-cuerpo-fuerte); color: var(--text); }
    h3 { margin: 0; font: var(--t-cuerpo-fuerte); color: var(--text); }
    p { margin: 0; color: var(--text-2); }
    ap-dialogo p + p { margin-top: var(--s2); }
    .propuesta { display: grid; gap: var(--s2); justify-self: stretch; padding: var(--s3); border: var(--borde-fino) solid var(--border); border-radius: var(--r-lg); background: var(--surface-2); }
    .acciones { display: flex; flex-wrap: wrap; gap: var(--s2); }
    .campos { display: grid; gap: var(--s3); grid-template-columns: repeat(auto-fit, minmax(min(100%, 12rem), 1fr)); margin-bottom: var(--s3); }
  `,
})
export class PoliticaDeAvisos {
  private readonly acciones = accionesDeAvisos()
  private readonly sesion = inject(Sesion)
  protected readonly horas = comoOpciones(HORAS)
  protected readonly enPalabras = politicaEnPalabras
  protected readonly puedeAprobar = () => this.sesion.puede(APROBAR_AVISOS)
  protected readonly politica = signal<Politica | null>(null)
  protected readonly falla = signal<ErrorTraducido | null>(null)
  protected readonly abierto = signal(false)
  protected readonly guardando = signal(false)
  protected readonly hecho = signal<string | null>(null)
  protected readonly decidiendo = signal(false)
  protected readonly enDecision = signal<Cambio | null>(null)
  private readonly titulo = viewChild<ElementRef<HTMLElement>>('titulo')
  private readonly inyector = inject(Injector)
  protected readonly decision = signal<'aprobar' | 'descartar'>('aprobar')
  protected readonly intento = signal(false)
  protected readonly error = signal<ErrorTraducido | null>(null)
  protected readonly desde = signal('')
  protected readonly hasta = signal('')
  protected readonly maximo = signal('')
  protected readonly dias = signal('')
  protected readonly maximoValido = () => entero(this.maximo(), 30)
  protected readonly diasValidos = () => entero(this.dias(), 90)

  constructor() {
    void this.cargar()
  }

  protected async cargar(): Promise<void> {
    this.falla.set(null)
    try {
      this.politica.set(await this.acciones.politica())
    } catch (e) {
      this.falla.set(errorDeAviso(e))
    }
  }

  protected abrir(p: Politica): void {
    this.desde.set(p.descansoDesde)
    this.hasta.set(p.descansoHasta)
    this.maximo.set(String(p.maximoEnvios))
    this.dias.set(String(p.ventanaDias))
    this.intento.set(false)
    this.hecho.set(null)
    this.error.set(null)
    this.abierto.set(true)
  }

  protected async guardar(): Promise<void> {
    this.intento.set(true)
    const [maximoEnvios, ventanaDias] = [this.maximoValido(), this.diasValidos()]
    if (this.guardando() || !maximoEnvios || !ventanaDias || this.desde() === this.hasta()) return
    await this.mandar(
      () => this.acciones.proponerPolitica({ descansoDesde: this.desde(), descansoHasta: this.hasta(), maximoEnvios, ventanaDias }),
      'Listo. Empieza a regir cuando otra persona lo apruebe.',
    )
  }

  protected preguntar(que: 'aprobar' | 'descartar', cambio: Cambio): void {
    this.enDecision.set(cambio)
    this.decision.set(que)
    this.error.set(null)
    this.hecho.set(null)
    this.decidiendo.set(true)
  }

  protected async decidir(id: string): Promise<void> {
    if (this.guardando()) return
    await (this.decision() === 'aprobar'
      ? this.mandar(() => this.acciones.aprobarPolitica(id), 'Listo. Rige desde ahora.')
      : this.mandar(() => this.acciones.descartarPolitica(id), 'Cambio descartado. Sigue rigiendo lo de antes.'))
  }

  /** Si falla, el diálogo queda abierto con lo escrito y el motivo. */
  private async mandar(pedido: () => Promise<Politica>, mensaje: string): Promise<void> {
    this.guardando.set(true)
    this.error.set(null)
    try {
      const nueva = await pedido()
      this.abierto.set(false)
      this.decidiendo.set(false)
      this.politica.set(nueva)
      this.hecho.set(mensaje)
      // El botón que abrió el diálogo ya no está: el foco sigue en la tarjeta, no se pierde.
      afterNextRender(() => this.titulo()?.nativeElement.focus(), { injector: this.inyector })
    } catch (e) {
      this.error.set(errorDeAviso(e))
    } finally {
      this.guardando.set(false)
    }
  }
}
