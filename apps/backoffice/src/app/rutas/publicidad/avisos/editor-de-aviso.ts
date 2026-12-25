import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core'
import { ActivatedRoute, Router, RouterLink } from '@angular/router'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { Campo } from '@aportaya/ui/campo/campo'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import { EstadoDeError } from '@aportaya/ui/estado-de-error/estado-de-error'
import { GrupoRadio } from '@aportaya/ui/grupo-radio/grupo-radio'
import { Icono } from '@aportaya/ui/icono/icono'
import { ListaDeOpciones } from '@aportaya/ui/lista-de-opciones/lista-de-opciones'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import { accionesDeAvisos, errorDeAviso, type Politica, type Publico } from '../dominio/cu180-avisos'
import { armarEntrada, CUANDOS, errorDeLargo, FALTA, letrasUsadas, OBJETIVOS } from './borrador-de-aviso'
import { aInstante, cantidadDePersonas, comoOpciones, deInstante, DESTINOS, enDescanso, HORAS, textoDeDestino, textosAvisos as t } from './textos-de-avisos'
import { VistaPreviaDeAviso } from './vista-previa'

/**
 * CU-180 · escribir o corregir un aviso, en tres preguntas: qué dice, a quién y cuándo. Guarda un borrador y lleva a la
 * ficha, donde se prueba en el teléfono y se pide aprobación: guardar nunca envía. Un error deja lo escrito como estaba.
 */
@Component({
  selector: 'ap-editor-de-aviso',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, AreaDeTexto, Boton, CabeceraDePagina, Campo, ErrorDeEnvio, EstadoDeError, GrupoRadio, Icono, ListaDeOpciones, RouterLink, VistaPreviaDeAviso],
  template: `
    <section class="pantalla">
      <ap-cabecera-de-pagina eyebrow="Publicidad · avisos" [titulo]="id ? 'Corregir el aviso' : t.nuevo" descripcion="Todos reciben el mismo texto. Guardar no envía nada." />
      <a class="volver" [routerLink]="id ? ['/publicidad/avisos', id] : ['/publicidad/avisos']"><ap-icono nombre="flechaIzquierda" tamano="s4" />{{ id ? 'Volver sin guardar' : t.volver }}</a>
      @if (fallaDeCarga(); as f) {
        <ap-estado-de-error titulo="No pudimos abrir el aviso." [mensaje]="f.mensaje" [trazaId]="f.trazaId" (reintentar)="cargar()" />
      } @else if (cargando()) {
        <p role="status">Abriendo el aviso…</p>
      } @else {
        <div class="columnas">
          <form (submit)="$event.preventDefault(); guardar()" novalidate>
            <fieldset>
              <legend>1. Qué dice</legend>
              <ap-campo etiqueta="Nombre para encontrarlo" ayuda="Solo lo ven ustedes, no quien lo recibe." [(valor)]="nombre" [error]="mal(nombre(), 80)" />
              <ap-campo etiqueta="Título" [ayuda]="largo(titulo(), 50)" [(valor)]="titulo" [error]="mal(titulo(), 50)" />
              <ap-area-de-texto etiqueta="Mensaje" [maximo]="150" ayuda="No pongas nombres ni datos de una persona: les llega a todos." [(valor)]="cuerpo" [error]="mal(cuerpo(), 150)" />
              <ap-lista-de-opciones etiqueta="Al tocarlo se abre" [opciones]="destinos" [(valor)]="ruta" [error]="intento() && !ruta() ? falta : undefined" />
            </fieldset>
            <fieldset>
              <legend>2. A quién y para qué</legend>
              @if (publicos().length) {
                <ap-grupo-radio variante="tarjetas" etiqueta="Quiénes lo reciben" [opciones]="opcionesDePublico()" [(elegido)]="publico" />
              } @else if (fallaDePublicos(); as f) {
                <ap-alerta tono="error">No pudimos contar las personas. {{ f.mensaje }}</ap-alerta>
                <ap-boton icono="recarga" tamano="sm" (pulsado)="cargarPublicos()">Volver a intentar</ap-boton>
              } @else { <p role="status">Contando personas…</p> }
              @if (nadie()) { <ap-alerta tono="aviso">Hoy no hay nadie en ese grupo que haya aceptado recibir avisos: no le llegaría a nadie.</ap-alerta> }
              <ap-grupo-radio variante="tarjetas" etiqueta="Qué buscás" [opciones]="objetivos" [(elegido)]="objetivo" />
            </fieldset>
            <fieldset>
              <legend>3. Cuándo</legend>
              <ap-grupo-radio variante="tarjetas" etiqueta="Cuándo sale" [opciones]="cuandos" [(elegido)]="cuando" />
              @if (cuando() === 'FECHA') {
                <div class="fecha">
                  <ap-campo tipo="date" etiqueta="Día" [(valor)]="dia" [error]="errorDeFecha()" />
                  <ap-lista-de-opciones etiqueta="Hora (La Paz)" [opciones]="horas" [(valor)]="hora" [error]="intento() && !hora() ? falta : undefined" />
                </div>
                @if (avisoDeDescanso(); as a) { <ap-alerta tono="info">{{ a }}</ap-alerta> }
              }
            </fieldset>
            <ap-error-de-envio [error]="error()" />
            @if (intento() && !entrada()) { <p class="revisar" role="alert">Falta algo: revisá lo marcado arriba.</p> }
            <ap-boton tipo="submit" variante="primario" icono="guardar" [cargando]="guardando()">Guardar borrador</ap-boton>
          </form>
          <aside aria-label="Vista previa del aviso"><ap-vista-previa-de-aviso [titulo]="titulo()" [cuerpo]="cuerpo()" [destino]="destino()" /></aside>
        </div>
      }
    </section>
  `,
  styles: `
    .pantalla { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); min-width: 0; container-type: inline-size; }
    .volver { display: inline-flex; align-items: center; gap: var(--s1); min-height: var(--area-tactil); color: var(--brand-texto); font-weight: 600; justify-self: start; }
    .volver:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
    .columnas { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s5); }
    form { display: grid; gap: var(--s4); min-width: 0; } form > ap-boton { justify-self: start; }
    fieldset { display: grid; gap: var(--s4); margin: 0; padding: var(--s4); border: var(--borde-fino) solid var(--border); border-radius: var(--r-lg); background: var(--surface); min-width: 0; }
    legend { padding: 0 var(--s1); font: var(--t-cuerpo-fuerte); color: var(--text); }
    .fecha { display: grid; gap: var(--s3); grid-template-columns: repeat(auto-fit, minmax(min(100%, 12rem), 1fr)); }
    .revisar { margin: 0; color: var(--err-texto); }
    @container (min-width: 56rem) {
      .columnas { grid-template-columns: minmax(0, 1fr) 20rem; align-items: start; }
      aside { position: sticky; top: var(--s4); }
    }
  `,
})
export class EditorDeAviso {
  private readonly acciones = accionesDeAvisos()
  private readonly router = inject(Router)
  protected readonly id = inject(ActivatedRoute).snapshot.paramMap.get('avisoId')
  protected readonly t = t
  protected readonly falta = FALTA
  protected readonly largo = letrasUsadas
  protected readonly destinos = DESTINOS
  protected readonly horas = comoOpciones(HORAS)
  protected readonly objetivos = OBJETIVOS
  protected readonly cuandos = CUANDOS
  protected readonly nombre = signal('')
  protected readonly titulo = signal('')
  protected readonly cuerpo = signal('')
  protected readonly ruta = signal<string>('/pasanaku')
  protected readonly publico = signal<string | null>('TODOS')
  protected readonly objetivo = signal<string | null>('INFORMAR')
  protected readonly cuando = signal<string | null>('YA')
  protected readonly dia = signal('')
  protected readonly hora = signal('')

  private edicion = 0
  protected readonly publicos = signal<Publico[]>([])
  private readonly politica = signal<Politica | null>(null)
  protected readonly cargando = signal(!!this.id)
  protected readonly fallaDeCarga = signal<ErrorTraducido | null>(null)
  protected readonly fallaDePublicos = signal<ErrorTraducido | null>(null)
  protected readonly intento = signal(false)
  protected readonly guardando = signal(false)
  protected readonly error = signal<ErrorTraducido | null>(null)

  protected readonly destino = computed(() => textoDeDestino(this.ruta()))
  protected readonly opcionesDePublico = computed(() => this.publicos().map((p) => ({ valor: p.codigo, texto: p.nombre, detalle: `${p.descripcion} Hoy: ${cantidadDePersonas(p.personas)}.` })))
  protected readonly nadie = computed(() => this.publicos().some((p) => p.codigo === this.publico() && p.personas === 0))
  protected readonly errorDeFecha = computed(() => {
    if (!this.intento()) return undefined
    if (!this.dia()) return FALTA
    return this.hora() && new Date(aInstante(this.dia(), this.hora())).getTime() <= Date.now() ? 'Ese momento ya pasó.' : undefined
  })
  protected readonly avisoDeDescanso = computed(() => {
    const p = this.politica()
    return p && this.hora() && enDescanso(this.hora(), p) ? `A esa hora no se molesta a nadie: va a salir a las ${p.descansoHasta}.` : null
  })
  /** Lo que se manda, o `null` si falta algo. El servidor vuelve a validar todo. */
  protected readonly entrada = computed(() =>
    armarEntrada({ nombre: this.nombre(), titulo: this.titulo(), cuerpo: this.cuerpo(), ruta: this.ruta(), publico: this.publico(), objetivo: this.objetivo(), cuando: this.cuando(), dia: this.dia(), hora: this.hora() }),
  )

  constructor() {
    inject(ExplicadorDeVista).fijar(t.proposito)
    void this.cargar()
    void this.cargarPublicos()
    // Sin la política solo se pierde la pista del descanso: el servidor la aplica igual.
    this.acciones.politica().then((p) => this.politica.set(p), () => this.politica.set(null))
  }

  protected readonly mal = (v: string, maximo: number) => errorDeLargo(v, maximo, this.intento())

  protected async cargar(): Promise<void> {
    if (!this.id) return
    this.cargando.set(true)
    this.fallaDeCarga.set(null)
    try {
      const a = await this.acciones.ver(this.id)
      this.edicion = a.edicion
      this.nombre.set(a.nombre)
      this.titulo.set(a.titulo)
      this.cuerpo.set(a.cuerpo)
      this.ruta.set(a.ruta)
      this.publico.set(a.publico)
      this.objetivo.set(a.objetivo)
      if (a.programadaPara) {
        this.cuando.set('FECHA')
        this.dia.set(deInstante(a.programadaPara).dia)
        this.hora.set(deInstante(a.programadaPara).hora)
      }
    } catch (e) {
      this.fallaDeCarga.set(errorDeAviso(e))
    } finally {
      this.cargando.set(false)
    }
  }

  protected async cargarPublicos(): Promise<void> {
    this.fallaDePublicos.set(null)
    try {
      this.publicos.set(await this.acciones.publicos())
    } catch (e) {
      this.fallaDePublicos.set(errorDeAviso(e))
    }
  }

  protected async guardar(): Promise<void> {
    this.intento.set(true)
    const entrada = this.entrada()
    if (this.guardando() || !entrada || (this.cuando() === 'FECHA' && this.errorDeFecha())) return
    this.guardando.set(true)
    this.error.set(null)
    try {
      const guardado = this.id ? await this.acciones.editar(this.id, this.edicion, entrada) : await this.acciones.crear(entrada)
      await this.router.navigate(['/publicidad/avisos', guardado.campanaId])
    } catch (e) {
      this.error.set(errorDeAviso(e))
    } finally {
      this.guardando.set(false)
    }
  }
}
