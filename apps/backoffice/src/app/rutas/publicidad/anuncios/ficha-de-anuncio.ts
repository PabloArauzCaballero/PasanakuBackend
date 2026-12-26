import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core'
import { ActivatedRoute, Router, RouterLink } from '@angular/router'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { Boton } from '@aportaya/ui/boton/boton'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import { EstadoDeError } from '@aportaya/ui/estado-de-error/estado-de-error'
import { formatearFecha } from '@aportaya/ui/fecha/fecha'
import { Icono } from '@aportaya/ui/icono/icono'
import { SeccionClaveValor, type ClaveValor } from '@aportaya/ui/seccion-clave-valor/seccion-clave-valor'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import { Sesion } from '../../../nucleo/sesion'
import { accionesDeCampana } from '../dominio/cu111-campanas'
import { accionesDeAnuncios, APROBAR_ANUNCIOS, ARMAR_ANUNCIOS, errorDeAnuncio, type Anuncio } from '../dominio/cu183-anuncios'
import { estadoEnPalabras, queSigueCon, resultadosDe, textosAnuncios as t, tonoDelEstado } from './textos-de-anuncios'
import { VistaPreviaDeAnuncio } from './vista-previa-de-anuncio'

type Accion = 'APROBAR' | 'RECHAZAR' | 'PAUSAR' | 'REANUDAR'
const DIALOGOS: Record<Accion, { titulo: string; boton: string; consecuencia: string; hecho: string; destructivo?: boolean }> = {
  APROBAR: { titulo: 'Aprobar el anuncio', boton: 'Aprobar', consecuencia: 'Empieza a salir en la fecha elegida y se le cobra al anunciante hasta el tope que ves.', hecho: 'Quedó aprobado.' },
  RECHAZAR: { titulo: 'No aprobar el anuncio', boton: 'No aprobar', consecuencia: 'No va a salir. Para corregirlo hay que armar uno nuevo.', hecho: 'No se aprobó.', destructivo: true },
  PAUSAR: { titulo: 'Poner en pausa', boton: 'Poner en pausa', consecuencia: 'Deja de verse ya mismo y no gasta más. Lo gastado hasta ahora se cobra igual.', hecho: 'Quedó en pausa.' },
  REANUDAR: { titulo: 'Volver a mostrarlo', boton: 'Volver a mostrarlo', consecuencia: 'Vuelve a verse y a gastar, con los mismos topes.', hecho: 'Volvió a salir.' },
}
/** El fin guardado es el primer instante en que ya no sale; se muestra el último en que todavía sale. */
const ultimoInstante = (fin: string) => new Date(new Date(fin).getTime() - 60_000).toISOString()
const importe = (d: { monto: string; moneda: string }) => `${d.monto.replace('.', ',')} ${d.moneda}`

/** CU-183 · un anuncio: cómo se ve, qué sigue, qué se puede hacer y qué resultado tuvo. */
@Component({
  selector: 'ap-ficha-de-anuncio',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, AreaDeTexto, Boton, CabeceraDePagina, ChipEstado, Dialogo, ErrorDeEnvio, EstadoDeError, Icono, RouterLink, SeccionClaveValor, VistaPreviaDeAnuncio],
  template: `
    <section class="pantalla">
      <ap-cabecera-de-pagina eyebrow="Publicidad · anuncios" [titulo]="anuncio()?.nombre ?? 'Anuncio'" />
      <a class="volver" routerLink="/publicidad/anuncios"><ap-icono nombre="flechaIzquierda" tamano="s4" />{{ t.volver }}</a>
      @if (falla(); as f) {
        <ap-estado-de-error titulo="No pudimos abrir el anuncio." [mensaje]="f.mensaje" [trazaId]="f.trazaId" (reintentar)="cargar()" />
      } @else if (anuncio(); as a) {
        <div class="fila"><ap-chip-estado [tono]="tono(a)">{{ estado(a) }}</ap-chip-estado><p>{{ sigue(a) }}</p></div>
        @if (a.sinAutor) { <ap-alerta tono="aviso">{{ t.sinAutor }}</ap-alerta> }
        @if (a.estado === 'PAUSADA') { <ap-alerta tono="info">{{ a.pausadoPorLaPlataforma ? t.pausaDeLaPlataforma : t.pausaDeQuienAnuncia }}</ap-alerta> }
        @if (hecho()) { <ap-alerta tono="ok">{{ hecho() }}</ap-alerta> }
        <div class="fila">
          @if (aprueba() && a.estado === 'EN_REVISION') {
            @if (!a.sinAutor) { <ap-boton variante="primario" icono="aprobar" (pulsado)="abrir('APROBAR')">Aprobar</ap-boton> }
            <ap-boton variante="peligro" icono="rechazar" (pulsado)="abrir('RECHAZAR')">No aprobar</ap-boton>
          }
          @if (arma() && (a.estado === 'ACTIVA' || (a.estado === 'PAUSADA' && !a.pausadoPorLaPlataforma))) { <ap-boton icono="pausa" (pulsado)="abrir('PAUSAR')">Poner en pausa</ap-boton> }
          @if (arma() && a.estado === 'PAUSADA' && !a.sinAutor) { <ap-boton icono="reproducir" (pulsado)="abrir('REANUDAR')">Volver a mostrarlo</ap-boton> }
          @if (arma() && a.sinAutor) { <ap-boton icono="copiar" (pulsado)="duplicar()">Duplicar</ap-boton> }
        </div>
        <div class="columnas">
          <div class="datos">
            <section aria-labelledby="titulo-resultados">
              <div class="fila cabeza"><h2 id="titulo-resultados">Qué resultado tuvo</h2><ap-boton icono="recarga" tamano="sm" variante="fantasma" (pulsado)="cargar()">Actualizar</ap-boton></div>
              @if (a.desempeno.medicion === 'SIN_MEDICION') { <p>Todavía no lo vio nadie, así que no hay nada que medir.</p> }
              <dl>
                @for (r of resultados(); track r.nombre) { <div><dt>{{ r.nombre }}</dt><dd>{{ r.valor }}</dd><dd class="definicion">{{ r.definicion }}</dd></div> }
              </dl>
            </section>
            <ap-seccion-clave-valor titulo="El anuncio" [items]="detalle()" />
            @if (a.cobro === 'POR_TOQUE') { <p>{{ t.toqueSinCobro }}</p> }
          </div>
          <aside aria-label="Vista previa del anuncio"><ap-vista-previa-de-anuncio [pieza]="a.piezaCreativaId" [anunciante]="a.anunciante" [titulo]="a.titulo" [texto]="a.texto" /></aside>
        </div>
      } @else { <p role="status">Abriendo el anuncio…</p> }
    </section>
    <ap-dialogo [titulo]="dialogo().titulo" [textoDeConfirmar]="dialogo().boton" textoDeCancelar="Volver" [destructivo]="!!dialogo().destructivo" [(abierto)]="abierto" [cargando]="enviando()" [hayCambiosSinGuardar]="!!motivo().trim()" (confirmar)="confirmar()" (cancelar)="abierto.set(false)">
      <p>{{ dialogo().consecuencia }}</p>
      @if (accion() === 'RECHAZAR') { <ap-area-de-texto etiqueta="Por qué no" [maximo]="200" [(valor)]="motivo" [error]="intento() && !motivo().trim() ? 'Contá por qué, para que lo puedan corregir.' : undefined" /> }
      <ap-error-de-envio [error]="error()" />
    </ap-dialogo>
  `,
  styles: `
    .pantalla { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); min-width: 0; container-type: inline-size; }
    p { margin: 0; color: var(--text-2); }
    h2 { margin: 0; font: var(--t-cuerpo-fuerte); color: var(--text); }
    .fila { display: flex; flex-wrap: wrap; align-items: center; gap: var(--s2) var(--s3); }
    .fila:empty { display: none; }
    .cabeza { justify-content: space-between; margin-bottom: var(--s3); }
    .volver { display: inline-flex; align-items: center; gap: var(--s1); min-height: var(--area-tactil); color: var(--brand-texto); font-weight: 600; justify-self: start; }
    .volver:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
    .columnas, .datos { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s5); min-width: 0; }
    dl { display: grid; gap: var(--s3); grid-template-columns: repeat(auto-fit, minmax(min(100%, 12rem), 1fr)); margin: var(--s3) 0 0; }
    dl > div { display: grid; align-content: start; gap: var(--s1); padding: var(--s3); border: var(--borde-fino) solid var(--border); border-radius: var(--r-md); background: var(--surface); }
    dt { color: var(--text-2); font: var(--t-cuerpo-chico); }
    dd { margin: 0; color: var(--text); font: var(--t-cuerpo-fuerte); overflow-wrap: anywhere; }
    .definicion { color: var(--text-2); font: var(--t-cuerpo-chico); }
    @container (min-width: 56rem) { .columnas { grid-template-columns: minmax(0, 1fr) 22rem; align-items: start; } }
  `,
})
export class FichaDeAnuncio {
  private readonly acciones = accionesDeAnuncios()
  private readonly campanas = accionesDeCampana()
  private readonly sesion = inject(Sesion)
  private readonly router = inject(Router)
  private readonly id = inject(ActivatedRoute).snapshot.paramMap.get('anuncioId') ?? ''
  protected readonly t = t
  protected readonly tono = tonoDelEstado
  protected readonly estado = estadoEnPalabras
  protected readonly sigue = queSigueCon
  protected readonly arma = () => ARMAR_ANUNCIOS.some((p) => this.sesion.puede(p))
  protected readonly aprueba = () => this.sesion.puede(APROBAR_ANUNCIOS)

  protected readonly anuncio = signal<Anuncio | null>(null)
  protected readonly falla = signal<ErrorTraducido | null>(null)
  protected readonly hecho = signal('')
  protected readonly accion = signal<Accion>('APROBAR')
  protected readonly dialogo = computed(() => DIALOGOS[this.accion()])
  protected readonly abierto = signal(false)
  protected readonly enviando = signal(false)
  protected readonly intento = signal(false)
  protected readonly motivo = signal('')
  protected readonly error = signal<ErrorTraducido | null>(null)
  protected readonly resultados = computed(() => { const a = this.anuncio(); return a ? resultadosDe(a.desempeno, a.precio.moneda) : [] })
  protected readonly detalle = computed<ClaveValor[]>(() => {
    const a = this.anuncio()
    if (!a) return []
    const tope = a.topePorPersonaDia
    return [
      { etiqueta: 'Quién anuncia', valor: a.anunciante },
      { etiqueta: 'Dónde sale', valor: a.nombreDelLugar },
      { etiqueta: 'Quién lo ve', valor: a.nombreDelPublico },
      { etiqueta: 'Desde', valor: formatearFecha(a.fechaInicio) },
      { etiqueta: 'Hasta', valor: a.fechaFin ? formatearFecha(ultimoInstante(a.fechaFin)) : 'Sin fecha de fin' },
      { etiqueta: 'Se cobra', valor: `${t.cobros[a.cobro]}: ${importe(a.precio)}` },
      { etiqueta: 'Lo máximo por día', valor: importe(a.presupuestoDiario) },
      { etiqueta: 'Lo máximo en total', valor: importe(a.presupuestoTotal) },
      { etiqueta: 'La misma persona lo ve', valor: tope ? `Hasta ${tope} ${tope === 1 ? 'vez' : 'veces'} por día` : 'Sin tope' },
    ]
  })

  constructor() {
    inject(ExplicadorDeVista).fijar(t.proposito)
    void this.cargar()
  }

  protected async cargar(): Promise<void> {
    this.falla.set(null)
    try {
      this.anuncio.set(await this.acciones.ver(this.id))
    } catch (e) {
      this.falla.set(errorDeAnuncio(e))
    }
  }

  protected duplicar(): void {
    void this.router.navigate(['/publicidad/anuncios/nuevo'], { queryParams: { copiar: this.id } })
  }

  protected abrir(accion: Accion): void {
    this.accion.set(accion)
    this.motivo.set('')
    this.intento.set(false)
    this.error.set(null)
    this.hecho.set('')
    this.abierto.set(true)
  }

  protected async confirmar(): Promise<void> {
    this.intento.set(true)
    const motivo = this.motivo().trim()
    if (this.enviando() || (this.accion() === 'RECHAZAR' && !motivo)) return
    this.enviando.set(true)
    this.error.set(null)
    try {
      await { APROBAR: () => this.campanas.aprobar(this.id), RECHAZAR: () => this.campanas.rechazar(this.id, { motivo }), PAUSAR: () => this.acciones.pausar(this.id), REANUDAR: () => this.acciones.reanudar(this.id) }[this.accion()]()
      this.abierto.set(false)
      this.hecho.set(this.dialogo().hecho)
      await this.cargar()
    } catch (e) {
      this.error.set(errorDeAnuncio(e))
    } finally {
      this.enviando.set(false)
    }
  }
}
