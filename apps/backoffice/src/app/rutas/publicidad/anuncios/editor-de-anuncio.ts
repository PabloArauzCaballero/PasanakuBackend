import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core'
import { ActivatedRoute, Router, RouterLink } from '@angular/router'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { Campo } from '@aportaya/ui/campo/campo'
import { CampoMonto } from '@aportaya/ui/campo-monto/campo-monto'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import { GrupoRadio } from '@aportaya/ui/grupo-radio/grupo-radio'
import { Icono } from '@aportaya/ui/icono/icono'
import { ListaDeOpciones } from '@aportaya/ui/lista-de-opciones/lista-de-opciones'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import { lotesDeAnunciantes } from '../dominio/cu110-anunciantes'
import { accionesDeAnuncios, errorDeAnuncio, type Imagen, type Lugar, type Publico } from '../dominio/cu183-anuncios'
import { armarEntrada, hoyEnLaPaz, problemasDe, type Borrador } from './borrador-de-anuncio'
import { ElegirImagen } from './elegir-imagen'
import { tamanoEnPalabras, textosAnuncios as t } from './textos-de-anuncios'
import { VistaPreviaDeAnuncio } from './vista-previa-de-anuncio'

/**
 * CU-183 · armar un anuncio en cuatro preguntas: qué se ve, dónde y a quién, cuándo y cuánto. Mandarlo no lo publica: lo
 * aprueba otra persona. Un error deja todo lo escrito como estaba.
 */
@Component({
  selector: 'ap-editor-de-anuncio',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, CabeceraDePagina, Campo, CampoMonto, ElegirImagen, ErrorDeEnvio, GrupoRadio, Icono, ListaDeOpciones, RouterLink, VistaPreviaDeAnuncio],
  template: `
    <section class="pantalla">
      <ap-cabecera-de-pagina eyebrow="Publicidad · anuncios" [titulo]="t.nuevo" descripcion="Al terminar lo revisa otra persona. Hasta entonces no lo ve nadie." />
      <a class="volver" routerLink="/publicidad/anuncios"><ap-icono nombre="flechaIzquierda" tamano="s4" />{{ t.volver }}</a>
      @if (copiado()) { <ap-alerta tono="info">{{ t.copiado }}</ap-alerta> }
      @if (fallaDeCopia(); as f) { <ap-alerta tono="error">No pudimos traer el original. {{ f.mensaje }}</ap-alerta><ap-boton icono="recarga" tamano="sm" (pulsado)="copiar()">Volver a intentar</ap-boton> }
      <div class="columnas">
        <form data-tutorial-id="publicidad-formulario-anuncio" (submit)="$event.preventDefault(); mandar()" novalidate>
          <fieldset>
            <legend>1. Qué se ve</legend>
            <ap-lista-de-opciones etiqueta="Quién anuncia" [opciones]="cuentas()" [(valor)]="cuenta" [textoVacio]="anunciantes.carga().tipo === 'cargando' ? 'Trayendo anunciantes…' : 'Elegí un anunciante'" [error]="mal('cuenta')" />
            @if (fallaDeAnunciantes(); as f) { <ap-alerta tono="error">No pudimos traer los anunciantes. {{ f }}</ap-alerta><ap-boton icono="recarga" tamano="sm" (pulsado)="anunciantes.recargar()">Volver a intentar</ap-boton> }
            <ap-elegir-imagen [anuncianteId]="anunciante()?.anuncianteId ?? ''" [(elegida)]="imagen" [preferida]="imagenCopiada()" [error]="mal('imagen')" (imagen)="vista.set($event)" />
            <ap-campo etiqueta="Nombre para encontrarlo" ayuda="Solo lo ven ustedes." [(valor)]="nombre" [error]="mal('nombre')" />
          </fieldset>
          <fieldset>
            <legend>2. Dónde y a quién</legend>
            @if (fallaDeOpciones(); as f) { <ap-alerta tono="error">No pudimos traer los lugares y públicos. {{ f.mensaje }}</ap-alerta><ap-boton icono="recarga" tamano="sm" (pulsado)="cargarOpciones()">Volver a intentar</ap-boton> }
            @else if (!lugares().length) { <p role="status">Trayendo lugares y públicos…</p> }
            @else {
              <ap-grupo-radio variante="tarjetas" etiqueta="Dónde sale" [opciones]="opcionesDeLugar()" [(elegido)]="lugar" />
              @if (lleno()) { <ap-alerta tono="aviso">Ese lugar ya tiene todos sus anuncios. El tuyo va a esperar a que termine alguno.</ap-alerta> }
              <ap-grupo-radio variante="tarjetas" etiqueta="Quién lo ve" [opciones]="opcionesDePublico()" [(elegido)]="publico" />
            }
          </fieldset>
          <fieldset>
            <legend>3. Cuándo</legend>
            <div class="grilla">
              <ap-campo tipo="date" etiqueta="Desde" [(valor)]="desde" [error]="mal('desde')" />
              <ap-campo tipo="date" etiqueta="Hasta, ese día incluido" [(valor)]="hasta" [error]="mal('hasta')" />
            </div>
          </fieldset>
          <fieldset>
            <legend>4. Cuánto</legend>
            <ap-grupo-radio variante="tarjetas" etiqueta="Qué se le cobra al anunciante" [opciones]="cobros" [(elegido)]="cobro" />
            <div class="grilla">
              <ap-campo-monto [etiqueta]="(cobro() === 'POR_TOQUE' ? 'Precio de cada toque' : 'Precio de mil vistas') + enMoneda()" [(valor)]="precio" [error]="mal('precio')" />
              <ap-campo-monto [etiqueta]="'Lo máximo por día' + enMoneda()" [(valor)]="diario" [error]="mal('diario')" />
              <ap-campo-monto [etiqueta]="'Lo máximo en total' + enMoneda()" [(valor)]="total" [error]="mal('total')" />
              <ap-lista-de-opciones etiqueta="Cuántas veces por día lo ve la misma persona" [opciones]="topes" [(valor)]="tope" [error]="mal('tope')" />
            </div>
          </fieldset>
          @if (cobro() === 'POR_TOQUE') { <ap-alerta tono="info">{{ t.toqueSinCobro }}</ap-alerta> }
          <ap-error-de-envio [error]="error()" />
          @if (intento() && !entrada()) { <p class="revisar" role="alert">Falta algo: revisá lo marcado arriba.</p> }
          <ap-boton tipo="submit" variante="primario" icono="enviar" [cargando]="mandando()">Mandar a aprobar</ap-boton>
        </form>
        <aside aria-label="Vista previa del anuncio"><ap-vista-previa-de-anuncio [pieza]="vista()?.piezaCreativaId ?? ''" [anunciante]="anunciante()?.razonSocialFacturacion ?? ''" [titulo]="vista()?.titulo ?? ''" [texto]="vista()?.texto" /></aside>
      </div>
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
    p { margin: 0; color: var(--text-2); }
    .grilla { display: grid; gap: var(--s3); grid-template-columns: repeat(auto-fit, minmax(min(100%, 13rem), 1fr)); }
    .revisar { color: var(--err-texto); }
    @container (min-width: 56rem) { .columnas { grid-template-columns: minmax(0, 1fr) 22rem; align-items: start; } aside { position: sticky; top: var(--s4); } }
  `,
})
export class EditorDeAnuncio {
  private readonly acciones = accionesDeAnuncios()
  private readonly router = inject(Router)
  private readonly original = inject(ActivatedRoute).snapshot.queryParamMap.get('copiar') ?? ''
  protected readonly copiado = signal(false)
  protected readonly fallaDeCopia = signal<ErrorTraducido | null>(null)
  protected readonly imagenCopiada = signal('')
  protected readonly anunciantes = lotesDeAnunciantes()
  protected readonly t = t
  protected readonly cobros = [{ valor: 'POR_MIL_VISTAS', texto: 'Cada mil vistas', detalle: 'Paga porque lo vean, lo toquen o no.' }, { valor: 'POR_TOQUE', texto: 'Cada toque', detalle: 'Paga solo cuando alguien lo toca. Necesita página en la tienda.' }]
  protected readonly topes = ['1', '2', '3', '5', '10'].map((v) => ({ valor: v, texto: v === '1' ? 'Una vez' : `Hasta ${v} veces` }))

  protected readonly cuenta = signal('')
  protected readonly imagen = signal<string | null>(null)
  protected readonly nombre = signal('')
  protected readonly lugar = signal<string | null>('INICIO')
  protected readonly publico = signal<string | null>('TODAS')
  protected readonly desde = signal(hoyEnLaPaz())
  protected readonly hasta = signal('')
  protected readonly cobro = signal<string | null>('POR_MIL_VISTAS')
  protected readonly precio = signal('')
  protected readonly diario = signal('')
  protected readonly total = signal('')
  protected readonly tope = signal('3')

  protected readonly vista = signal<Imagen | null>(null)
  protected readonly lugares = signal<Lugar[]>([])
  private readonly publicos = signal<Publico[]>([])
  protected readonly fallaDeOpciones = signal<ErrorTraducido | null>(null)
  protected readonly intento = signal(false)
  protected readonly mandando = signal(false)
  protected readonly error = signal<ErrorTraducido | null>(null)

  private readonly elegibles = computed(() => this.anunciantes.filas().filter((a) => a.cuentaPublicitariaId && a.estado === 'ACTIVO' && a.estadoCuenta === 'ACTIVA'))
  protected readonly cuentas = computed(() => this.elegibles().map((a) => ({ valor: a.cuentaPublicitariaId!, texto: a.razonSocialFacturacion })))
  protected readonly anunciante = computed(() => this.elegibles().find((a) => a.cuentaPublicitariaId === this.cuenta()))
  /** La moneda es la de la cuenta: no se elige, para no mezclar. */
  private readonly moneda = computed(() => this.anunciante()?.limiteGastoMensual?.moneda ?? 'BOB')
  protected readonly enMoneda = computed(() => ` (${this.moneda() === 'USD' ? 'USD' : 'Bs'})`)
  protected readonly fallaDeAnunciantes = computed(() => { const c = this.anunciantes.carga(); return c.tipo === 'error' ? c.mensaje : null })
  protected readonly opcionesDeLugar = computed(() => this.lugares().map((l) => ({ valor: l.codigo, texto: l.nombre, detalle: `${l.descripcion} ${t.ejemploDeLugar[l.codigo]} Hoy: ${l.ocupados} de ${l.capacidad} anuncios.` })))
  protected readonly opcionesDePublico = computed(() => this.publicos().map((p) => ({ valor: p.codigo, texto: p.nombre, detalle: `${t.detalleDePublico[p.codigo]} ${tamanoEnPalabras(p)}` })))
  protected readonly lleno = computed(() => this.lugares().some((l) => l.codigo === this.lugar() && l.ocupados >= l.capacidad))
  private readonly borrador = computed<Borrador>(() => ({
    cuenta: this.cuenta(), imagen: this.imagen() ?? '', nombre: this.nombre(), lugar: this.lugar(), publico: this.publico(), desde: this.desde(), hasta: this.hasta(),
    moneda: this.moneda(), total: this.total(), diario: this.diario(), cobro: this.cobro(), precio: this.precio(), tope: this.tope(),
  }))
  protected readonly entrada = computed(() => armarEntrada(this.borrador(), hoyEnLaPaz()))
  protected readonly mal = (c: keyof Borrador) => (this.intento() ? problemasDe(this.borrador(), hoyEnLaPaz())[c] : undefined)

  constructor() {
    inject(ExplicadorDeVista).fijar(t.proposito)
    this.anunciantes.recargar()
    void this.cargarOpciones()
    if (this.original) void this.copiar()
  }

  /** Trae lo que se puede repetir del original. Las fechas no: hay que elegirlas. */
  protected async copiar(): Promise<void> {
    this.fallaDeCopia.set(null)
    try {
      const a = await this.acciones.ver(this.original)
      const conComa = (d: { monto: string }) => d.monto.replace('.', ',')
      this.imagenCopiada.set(a.piezaCreativaId)
      this.cuenta.set(a.cuentaPublicitariaId)
      this.nombre.set(a.nombre)
      this.lugar.set(a.lugar)
      this.publico.set(a.publico ?? null)
      this.cobro.set(a.cobro)
      this.precio.set(conComa(a.precio))
      this.diario.set(conComa(a.presupuestoDiario))
      this.total.set(conComa(a.presupuestoTotal))
      const tope = String(a.topePorPersonaDia ?? '')
      this.tope.set(this.topes.some((o) => o.valor === tope) ? tope : '3')
      this.copiado.set(true)
    } catch (e) {
      this.fallaDeCopia.set(errorDeAnuncio(e))
    }
  }

  protected async cargarOpciones(): Promise<void> {
    this.fallaDeOpciones.set(null)
    try {
      const [lugares, publicos] = await Promise.all([this.acciones.lugares(), this.acciones.publicos()])
      this.publicos.set(publicos)
      this.lugares.set(lugares)
    } catch (e) {
      this.fallaDeOpciones.set(errorDeAnuncio(e))
    }
  }

  protected async mandar(): Promise<void> {
    this.intento.set(true)
    const entrada = this.entrada()
    if (this.mandando() || !entrada) return
    this.mandando.set(true)
    this.error.set(null)
    try {
      const creado = await this.acciones.crear(entrada)
      await this.router.navigate(['/publicidad/anuncios', creado.campanaId])
    } catch (e) {
      this.error.set(errorDeAnuncio(e))
    } finally {
      this.mandando.set(false)
    }
  }
}
