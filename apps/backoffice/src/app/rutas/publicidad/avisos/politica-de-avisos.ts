import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core'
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

const entero = (v: string, hasta: number) => (/^\d{1,2}$/.test(v.trim()) && Number(v) >= 1 && Number(v) <= hasta ? Number(v) : null)

/**
 * CU-181 · cuándo no se molesta a nadie y cuántos avisos recibe cada persona. Rige para todos los avisos. Lo lee
 * cualquiera que use la herramienta y lo cambia quien aprueba. Mientras nadie del negocio lo confirme, se dice que es
 * provisorio.
 */
@Component({
  selector: 'ap-politica-de-avisos',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, Campo, Dialogo, ErrorDeEnvio, ListaDeOpciones],
  template: `
    <section class="tarjeta" aria-labelledby="titulo-politica">
      <h2 id="titulo-politica">Cuidado de las personas</h2>
      @if (politica(); as p) {
        <p>{{ enPalabras(p) }}</p>
        @if (p.provisoria) { <ap-alerta tono="aviso">Estos valores son provisorios: falta que alguien del negocio los confirme.</ap-alerta> }
        @if (guardada()) { <ap-alerta tono="ok">Listo. Rige desde ahora.</ap-alerta> }
        @if (puedeCambiar()) { <ap-boton icono="editar" tamano="sm" (pulsado)="abrir(p)">{{ p.provisoria ? 'Revisar y confirmar' : 'Cambiar' }}</ap-boton> }
      } @else if (falla(); as f) {
        <ap-alerta tono="error">{{ f.mensaje }}</ap-alerta>
        <ap-boton icono="recarga" tamano="sm" (pulsado)="cargar()">Volver a intentar</ap-boton>
      } @else { <p role="status">Cargando el horario de descanso…</p> }
    </section>
    <ap-dialogo titulo="Horario de descanso y tope" textoDeConfirmar="Guardar" [(abierto)]="abierto" [cargando]="guardando()" (confirmar)="guardar()" (cancelar)="abierto.set(false)">
      <div class="campos">
        <ap-lista-de-opciones etiqueta="No molestar desde las" [opciones]="horas" [(valor)]="desde" />
        <ap-lista-de-opciones etiqueta="Hasta las" [opciones]="horas" [(valor)]="hasta" [error]="desde() === hasta() ? 'Tiene que ser otra hora.' : undefined" />
        <ap-campo etiqueta="Avisos por persona, como máximo" modoDeEntrada="numeric" ayuda="De 1 a 30." [(valor)]="maximo" [error]="intento() && !maximoValido() ? 'Un número de 1 a 30.' : undefined" />
        <ap-campo etiqueta="Cada cuántos días" modoDeEntrada="numeric" ayuda="De 1 a 90." [(valor)]="dias" [error]="intento() && !diasValidos() ? 'Un número de 1 a 90.' : undefined" />
      </div>
      <p>Vale para todos los avisos comerciales, también para los que ya están saliendo. Los avisos de la cuenta de cada persona no cambian.</p>
      <ap-error-de-envio [error]="error()" />
    </ap-dialogo>
  `,
  styles: `
    .tarjeta { display: grid; gap: var(--s3); justify-items: start; padding: var(--s4); border: var(--borde-fino) solid var(--border); border-radius: var(--r-lg); background: var(--surface); }
    h2 { margin: 0; font: var(--t-cuerpo-fuerte); color: var(--text); }
    p { margin: 0; color: var(--text-2); }
    .campos { display: grid; gap: var(--s3); grid-template-columns: repeat(auto-fit, minmax(min(100%, 12rem), 1fr)); margin-bottom: var(--s3); }
  `,
})
export class PoliticaDeAvisos {
  private readonly acciones = accionesDeAvisos()
  private readonly sesion = inject(Sesion)
  protected readonly horas = comoOpciones(HORAS)
  protected readonly enPalabras = politicaEnPalabras
  protected readonly puedeCambiar = () => this.sesion.puede(APROBAR_AVISOS)
  protected readonly politica = signal<Politica | null>(null)
  protected readonly falla = signal<ErrorTraducido | null>(null)
  protected readonly abierto = signal(false)
  protected readonly guardando = signal(false)
  protected readonly guardada = signal(false)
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
    this.guardada.set(false)
    this.error.set(null)
    this.abierto.set(true)
  }

  protected async guardar(): Promise<void> {
    this.intento.set(true)
    const [maximoEnvios, ventanaDias] = [this.maximoValido(), this.diasValidos()]
    if (this.guardando() || !maximoEnvios || !ventanaDias || this.desde() === this.hasta()) return
    this.guardando.set(true)
    this.error.set(null)
    try {
      this.politica.set(await this.acciones.definirPolitica({ descansoDesde: this.desde(), descansoHasta: this.hasta(), maximoEnvios, ventanaDias }))
      this.guardada.set(true)
      this.abierto.set(false)
    } catch (e) {
      this.error.set(errorDeAviso(e))
    } finally {
      this.guardando.set(false)
    }
  }
}
