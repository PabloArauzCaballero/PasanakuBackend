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
import { accionesDeAvisos, APROBAR_AVISOS, errorDeAviso, GESTIONAR_AVISOS, type Aviso, type Medida, type Publico } from '../dominio/cu180-avisos'
import { consecuenciaDe, DIALOGOS, ejecutar, type Accion } from './acciones-de-aviso'
import { ResultadosDeAviso } from './resultados-de-aviso'
import { cantidadDePersonas, textoDeDestino, textosAvisos as t } from './textos-de-avisos'
import { VistaPreviaDeAviso } from './vista-previa'

/**
 * CU-180 y CU-182 · un aviso: cómo se ve, qué sigue, qué se puede hacer y qué pasó. Quien lo escribió no lo aprueba: a esa
 * persona no se le ofrece, y el servidor lo rechaza igual. Se aprueba la edición que se está mirando: si alguien la
 * cambió en el medio, el servidor responde conflicto y se pide volver a mirarla.
 */
@Component({
  selector: 'ap-ficha-de-aviso',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, AreaDeTexto, Boton, CabeceraDePagina, ChipEstado, Dialogo, ErrorDeEnvio, EstadoDeError, Icono, ResultadosDeAviso, RouterLink, SeccionClaveValor, VistaPreviaDeAviso],
  template: `
    <section class="pantalla">
      <ap-cabecera-de-pagina eyebrow="Publicidad · avisos" [titulo]="aviso()?.nombre ?? 'Aviso'" />
      <a class="volver" routerLink="/publicidad/avisos"><ap-icono nombre="flechaIzquierda" tamano="s4" />{{ t.volver }}</a>
      @if (falla(); as f) {
        <ap-estado-de-error titulo="No pudimos abrir el aviso." [mensaje]="f.mensaje" [trazaId]="f.trazaId" (reintentar)="cargar()" />
      } @else if (aviso(); as a) {
        <div class="estado"><ap-chip-estado [tono]="t.tonos[a.estado]">{{ t.estados[a.estado] }}</ap-chip-estado><p>{{ t.queSigue[a.estado] }}</p></div>
        @if (a.motivoRechazo) { <ap-alerta tono="aviso">Por qué lo devolvieron: {{ a.motivoRechazo }}</ap-alerta> }
        @if (loEscribioQuienAprueba()) { <ap-alerta tono="info">Lo escribiste vos: lo tiene que aprobar otra persona.</ap-alerta> }
        @if (hecho(); as h) { <ap-alerta [tono]="h.tono">{{ h.texto }}</ap-alerta> }
        <div class="acciones">
          @if (escribe() && editable(a)) {
            @if (a.estado === 'BORRADOR') { <ap-boton variante="primario" icono="enviar" (pulsado)="abrir('PEDIR')">Pedir aprobación</ap-boton> }
            <ap-boton icono="editar" (pulsado)="editar()">Corregir</ap-boton>
          }
          @if (escribe() && a.estado !== 'CANCELADA') { <ap-boton icono="telefono" [cargando]="probando()" (pulsado)="probar()">Probar en mi teléfono</ap-boton> }
          @if (aprueba() && a.estado === 'EN_REVISION' && !a.creadaPorMi) {
            <ap-boton variante="primario" icono="aprobar" (pulsado)="abrir('APROBAR')">Aprobar</ap-boton>
            <ap-boton variante="peligro" icono="rechazar" (pulsado)="abrir('DEVOLVER')">Devolver</ap-boton>
          }
          @if (a.estado === 'ENVIANDO') { <ap-boton icono="pausa" (pulsado)="abrir('PAUSAR')">Pausar</ap-boton> }
          @if (a.estado === 'PAUSADA') { <ap-boton icono="reproducir" (pulsado)="abrir('SEGUIR')">Seguir enviando</ap-boton> }
          @if (a.estado !== 'ENVIADA' && a.estado !== 'CANCELADA') { <ap-boton variante="fantasma" icono="prohibido" (pulsado)="abrir('CANCELAR')">Cancelar el aviso</ap-boton> }
        </div>
        <div class="columnas">
          <div class="datos">
            <ap-seccion-clave-valor titulo="El aviso" [items]="detalle()" />
            <section aria-labelledby="titulo-resultados">
              <div class="cabeza"><h2 id="titulo-resultados">Qué pasó</h2><ap-boton icono="recarga" tamano="sm" variante="fantasma" (pulsado)="cargar()">Actualizar</ap-boton></div>
              @if (medidas(); as m) { <ap-resultados-de-aviso [medidas]="m" /> }
              @else if (fallaDeResultados(); as f) { <ap-alerta tono="error">No pudimos traer los resultados. {{ f.mensaje }}</ap-alerta> }
              @else { <p role="status">Trayendo los resultados…</p> }
            </section>
          </div>
          <aside aria-label="Vista previa del aviso"><ap-vista-previa-de-aviso [titulo]="a.titulo" [cuerpo]="a.cuerpo" [destino]="destino()" /></aside>
        </div>
      } @else { <p role="status">Abriendo el aviso…</p> }
    </section>
    <ap-dialogo [titulo]="dialogo().titulo" [textoDeConfirmar]="dialogo().boton" textoDeCancelar="Volver" [destructivo]="!!dialogo().destructivo" [(abierto)]="abierto" [cargando]="enviando()" [hayCambiosSinGuardar]="!!motivo().trim()" (confirmar)="confirmar()" (cancelar)="abierto.set(false)">
      <p>{{ consecuencia() }}</p>
      @if (accion() === 'DEVOLVER') { <ap-area-de-texto etiqueta="Qué hay que corregir" [maximo]="300" [(valor)]="motivo" [error]="intento() && !motivo().trim() ? 'Contá qué hay que corregir.' : undefined" /> }
      <ap-error-de-envio [error]="error()" />
    </ap-dialogo>
  `,
  styles: `
    .pantalla { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); min-width: 0; container-type: inline-size; }
    p { margin: 0; color: var(--text-2); }
    h2 { margin: 0; font: var(--t-cuerpo-fuerte); color: var(--text); }
    .estado, .acciones, .cabeza { display: flex; flex-wrap: wrap; align-items: center; gap: var(--s2) var(--s3); }
    .cabeza { justify-content: space-between; margin-bottom: var(--s3); }
    .volver { display: inline-flex; align-items: center; gap: var(--s1); min-height: var(--area-tactil); color: var(--brand-texto); font-weight: 600; justify-self: start; }
    .volver:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
    .columnas, .datos { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s5); min-width: 0; }
    @container (min-width: 56rem) { .columnas { grid-template-columns: minmax(0, 1fr) 20rem; align-items: start; } }
  `,
})
export class FichaDeAviso {
  private readonly acciones = accionesDeAvisos()
  private readonly sesion = inject(Sesion)
  private readonly router = inject(Router)
  private readonly id = inject(ActivatedRoute).snapshot.paramMap.get('avisoId') ?? ''
  protected readonly t = t
  protected readonly escribe = () => this.sesion.puede(GESTIONAR_AVISOS)
  protected readonly aprueba = () => this.sesion.puede(APROBAR_AVISOS)
  protected readonly editable = (a: Aviso) => a.estado === 'BORRADOR' || a.estado === 'EN_REVISION' || a.estado === 'RECHAZADA'

  protected readonly aviso = signal<Aviso | null>(null)
  protected readonly falla = signal<ErrorTraducido | null>(null)
  protected readonly medidas = signal<Medida[] | null>(null)
  protected readonly fallaDeResultados = signal<ErrorTraducido | null>(null)
  private readonly publicos = signal<Publico[]>([])
  protected readonly hecho = signal<{ tono: 'ok' | 'error' | 'info'; texto: string } | null>(null)
  protected readonly probando = signal(false)

  protected readonly accion = signal<Accion>('PEDIR')
  protected readonly dialogo = computed(() => DIALOGOS[this.accion()])
  protected readonly abierto = signal(false)
  protected readonly enviando = signal(false)
  protected readonly intento = signal(false)
  protected readonly motivo = signal('')
  protected readonly error = signal<ErrorTraducido | null>(null)

  protected readonly loEscribioQuienAprueba = () => this.aprueba() && this.aviso()?.estado === 'EN_REVISION' && !!this.aviso()?.creadaPorMi
  protected readonly destino = computed(() => textoDeDestino(this.aviso()?.ruta ?? ''))
  private readonly cuando = computed(() => (this.aviso()?.programadaPara ? formatearFecha(this.aviso()!.programadaPara!) : 'Apenas lo aprueben'))
  private readonly personas = computed(() => this.publicos().find((p) => p.codigo === this.aviso()?.publico)?.personas)
  protected readonly detalle = computed<ClaveValor[]>(() => {
    const a = this.aviso()
    if (!a) return []
    const personas = this.personas()
    return [
      { etiqueta: 'A quién', valor: t.publicos[a.publico] },
      { etiqueta: 'Hoy son', valor: personas === undefined ? 'No lo pudimos contar' : cantidadDePersonas(personas) },
      { etiqueta: 'Para qué', valor: t.objetivos[a.objetivo] },
      { etiqueta: 'Cuándo sale', valor: this.cuando() },
      ...(a.empezoEn ? [{ etiqueta: 'Empezó', valor: formatearFecha(a.empezoEn) }] : []),
      ...(a.terminoEn ? [{ etiqueta: 'Terminó', valor: formatearFecha(a.terminoEn) }] : []),
    ]
  })
  protected readonly consecuencia = computed(() => consecuenciaDe(this.accion(), this.personas(), this.aviso()?.programadaPara ? this.cuando() : null))

  constructor() {
    inject(ExplicadorDeVista).fijar(t.proposito)
    void this.cargar()
    // Sin el conteo la ficha sirve igual: dice que no lo pudo contar.
    this.acciones.publicos().then((p) => this.publicos.set(p), () => this.publicos.set([]))
  }

  protected async cargar(): Promise<void> {
    this.falla.set(null)
    this.fallaDeResultados.set(null)
    const [aviso, medidas] = await Promise.allSettled([this.acciones.ver(this.id), this.acciones.resultados(this.id)])
    if (aviso.status === 'fulfilled') this.aviso.set(aviso.value)
    else this.falla.set(errorDeAviso(aviso.reason))
    if (medidas.status === 'fulfilled') this.medidas.set(medidas.value)
    else {
      this.medidas.set(null)
      this.fallaDeResultados.set(errorDeAviso(medidas.reason))
    }
  }

  protected editar(): void {
    void this.router.navigate(['/publicidad/avisos', this.id, 'corregir'])
  }

  protected async probar(): Promise<void> {
    if (this.probando()) return
    this.probando.set(true)
    this.hecho.set(null)
    try {
      const salio = (await this.acciones.probar(this.id)) === 'ACEPTADA'
      this.hecho.set(salio ? { tono: 'ok', texto: 'La prueba salió hacia tu teléfono. Si no aparece en un minuto, revisá que la app tenga permiso para mostrar avisos.' } : { tono: 'error', texto: 'La prueba no salió: el servicio de avisos no la aceptó. Probá de nuevo; si sigue igual, avisá a sistemas.' })
    } catch (e) {
      this.hecho.set({ tono: 'error', texto: errorDeAviso(e).mensaje })
    } finally {
      this.probando.set(false)
    }
  }

  protected abrir(accion: Accion): void {
    this.accion.set(accion)
    this.motivo.set('')
    this.intento.set(false)
    this.error.set(null)
    this.hecho.set(null)
    this.abierto.set(true)
  }

  protected async confirmar(): Promise<void> {
    const a = this.aviso()
    if (!a || this.enviando()) return
    this.intento.set(true)
    if (this.accion() === 'DEVOLVER' && !this.motivo().trim()) return
    this.enviando.set(true)
    this.error.set(null)
    try {
      this.aviso.set(await ejecutar(this.acciones, this.accion(), a, this.motivo().trim()))
      this.abierto.set(false)
      this.motivo.set('')
      this.hecho.set({ tono: 'ok', texto: this.dialogo().hecho })
    } catch (e) {
      this.error.set(errorDeAviso(e))
    } finally {
      this.enviando.set(false)
    }
  }
}
