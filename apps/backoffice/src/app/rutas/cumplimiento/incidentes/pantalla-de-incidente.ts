import { ChangeDetectionStrategy, Component, computed, effect, inject, input, signal, untracked } from '@angular/core'
import { RouterLink } from '@angular/router'
import type { AvisoALosAfectados, ListaDeAfectados } from 'clientes/angular/cumplimiento'
import type { Observable } from 'rxjs'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { DialogoDeConfirmacion } from '@aportaya/ui/dialogo-de-confirmacion/dialogo-de-confirmacion'
import { Esqueleto } from '@aportaya/ui/esqueleto/esqueleto'
import { EstadoDeError } from '@aportaya/ui/estado-de-error/estado-de-error'
import { EstadoVacio } from '@aportaya/ui/estado-vacio/estado-vacio'
import { formatearDia, formatearFecha } from '@aportaya/ui/fecha/fecha'
import { Icono } from '@aportaya/ui/icono/icono'
import { TarjetaKPI } from '@aportaya/ui/tarjeta-kpi/tarjeta-kpi'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { traducirError } from '../compartido/errores-de-cumplimiento'
import { crearAvisoALosAfectados } from './dominio/afectados'
import { CargaDeAfectados } from './carga-de-afectados'
import { CierreDelAviso } from './cierre-del-aviso'
import { PersonasDelAviso } from './personas-del-aviso'
import { RegistroPorOtroMedio } from './registro-por-otro-medio'
import { situaciones, textosDeIncidente as T, tiposDeDato } from './textos'

type Carga = { tipo: 'cargando' } | { tipo: 'lista'; aviso: AvisoALosAfectados } | { tipo: 'error'; error: ErrorTraducido }
type Pregunta = 'confirmar' | 'descartar' | 'cerrar' | 'noCerrar'

/**
 * CU-55 · a cuántas personas afectadas les llegó el aviso (condición 137, R-SEG-21). «Notificado» lo dice el conteo del
 * servidor, no un botón: acá se carga la lista, la confirma otra persona y se ve a quién no le llegó.
 */
@Component({
  selector: 'ap-pantalla-de-incidente',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, CabeceraDePagina, CargaDeAfectados, CierreDelAviso, DialogoDeConfirmacion, Esqueleto, EstadoDeError, EstadoVacio, Icono, PersonasDelAviso, RegistroPorOtroMedio, RouterLink, TarjetaKPI],
  styleUrl: '../descargos/descargos.css',
  template: `
    <section class="pantalla" [attr.aria-busy]="carga().tipo === 'cargando'">
      <a class="volver" routerLink="/cumplimiento/seguridad/incidentes"><ap-icono nombre="flechaIzquierda" tamano="s4" />{{ t.volver }}</a>
      <ap-cabecera-de-pagina eyebrow="Cumplimiento" [titulo]="t.titulo" [descripcion]="t.proposito" />
      @if (recibo(); as r) { <ap-alerta tono="ok" role="status">{{ r }}</ap-alerta> }
      @if (rechazo(); as r) { <ap-alerta tono="error" role="alert">{{ r }}</ap-alerta> }
      @let c = carga();
      @switch (c.tipo) {
        @case ('cargando') { <ap-esqueleto [lineas]="6" [etiqueta]="t.cargando" /> }
        @case ('error') {
          @if (c.error.estado === 403) { <ap-estado-vacio motivo="porPermiso" [titulo]="t.sinPermiso" [explicacion]="t.sinPermisoExplicacion" /> }
          @else if (c.error.codigo === 'AP-CU55-03') { <ap-estado-vacio [titulo]="t.noExiste" [explicacion]="t.noExisteExplicacion" /> }
          @else { <ap-estado-de-error [titulo]="t.errorTitulo" [mensaje]="c.error.mensaje" [trazaId]="c.error.trazaId" (reintentar)="cargar()" /> }
        }
        @case ('lista') {
          @let a = c.aviso;
          @let s = situaciones[a.situacion];
          <ap-alerta [tono]="s.tono" [titulo]="a.codigo + ' · ' + s.corto">
            {{ s.explicacion }}
            @if (a.notificadoEn; as f) { {{ t.notificadoEl(fecha(f)) }} }
          </ap-alerta>
          @if (a.afectados > 0) {
            <div class="conteo">
              <ap-tarjeta-kpi [etiqueta]="t.conteo.declarados" [valor]="a.declarados.toString()" />
              <ap-tarjeta-kpi [etiqueta]="t.conteo.afectados" [valor]="a.afectados.toString()" />
              <ap-tarjeta-kpi [etiqueta]="t.conteo.avisados" [valor]="a.avisados.toString()" tono="ok" />
              <ap-tarjeta-kpi [etiqueta]="t.conteo.porOtroMedio" [valor]="a.avisadosPorOtroMedio.toString()" />
              <ap-tarjeta-kpi [etiqueta]="t.conteo.enCamino" [valor]="a.enCamino.toString()" />
              <ap-tarjeta-kpi [etiqueta]="t.conteo.sinEntregar" [valor]="a.sinEntregar.toString()" [tono]="a.sinEntregar > 0 ? 'error' : 'neutro'" />
            </div>
            <div class="acciones"><ap-boton icono="recarga" (pulsado)="cargar()">{{ t.actualizar }}</ap-boton></div>
          }
          @if (a.sinEntregar > 0) {
            <section class="tarjeta" aria-labelledby="t-fallidos">
              <h2 id="t-fallidos">{{ t.fallidos }}</h2>
              <p class="aviso">{{ t.fallidosExplicacion }}</p>
              <ap-personas-del-aviso [incidenteId]="incidenteId()" situacion="SIN_ENTREGAR" [titulo]="t.fallidos" [conRegistro]="true" (registrar)="registrando.set($event)" />
              @if (registrando(); as persona) {
                <ap-registro-por-otro-medio [incidenteId]="incidenteId()" [usuarioId]="persona" (guardado)="alGuardar(t.otroMedio.hecho)" (cancelar)="registrando.set(null)" />
              }
            </section>
          }
          @if (a.cierre || a.sePuedeCerrar) {
            <ap-cierre-del-aviso [estado]="a" [ocupado]="ocupado()" (pedido)="alGuardar(t.cierre.pedidoHecho)" (decidir)="pregunta.set($event === 'CONFIRMAR' ? 'cerrar' : 'noCerrar')" />
          }
          @if (a.avisadosPorOtroMedio > 0) {
            <section class="tarjeta" aria-labelledby="t-avisadas">
              <h2 id="t-avisadas">{{ t.avisadas }}</h2>
              <ap-personas-del-aviso [incidenteId]="incidenteId()" situacion="POR_OTRO_MEDIO" [titulo]="t.avisadas" />
            </section>
          }
          @if (a.listaPorConfirmar; as l) {
            <section class="tarjeta" aria-labelledby="t-lista">
              <h2 id="t-lista">{{ t.lista.titulo }}</h2>
              <p class="aviso">{{ t.lista.detalle(l.cantidad, fecha(l.cargadaEn)) }}</p>
              <p class="texto">{{ alcance(l) }}</p>
              <ap-personas-del-aviso [incidenteId]="incidenteId()" situacion="POR_CONFIRMAR" [titulo]="t.lista.titulo" />
              @if (!l.laPuedeConfirmar) { <ap-alerta tono="info">{{ t.lista.propia }}</ap-alerta> }
              <div class="acciones">
                @if (l.laPuedeConfirmar) { <ap-boton variante="primario" icono="enviar" [deshabilitado]="ocupado()" (pulsado)="pregunta.set('confirmar')">{{ t.lista.confirmar }}</ap-boton> }
                <ap-boton [deshabilitado]="ocupado()" (pulsado)="pregunta.set('descartar')">{{ t.lista.descartar }}</ap-boton>
              </div>
            </section>
          } @else if (a.situacion !== 'NO_CORRESPONDE') {
            <ap-carga-de-afectados [incidenteId]="incidenteId()" (cargada)="alGuardar(t.carga.cargada)" />
          }
          <ap-dialogo-de-confirmacion [titulo]="dialogo().titulo" [descripcion]="dialogo().descripcion" [textoDeConfirmar]="dialogo().accion" [textoDeCancelar]="t.cancelar" [destructivo]="pregunta() === 'descartar' || pregunta() === 'noCerrar'" [cargando]="ocupado()" [abierto]="pregunta() !== null" (abiertoChange)="$event || pregunta.set(null)" (confirmar)="ejecutar()" />
        }
      }
    </section>
  `,
  styles: `.conteo { display: grid; grid-template-columns: repeat(auto-fit, minmax(9rem, 1fr)); gap: var(--s3); }`,
})
export class PantallaDeIncidente {
  readonly incidenteId = input.required<string>()
  protected readonly t = T
  protected readonly situaciones = situaciones
  protected readonly fecha = (iso: string) => formatearFecha(iso)
  private readonly api = crearAvisoALosAfectados()
  protected readonly carga = signal<Carga>({ tipo: 'cargando' })
  protected readonly recibo = signal('')
  protected readonly rechazo = signal('')
  protected readonly pregunta = signal<Pregunta | null>(null)
  protected readonly ocupado = signal(false)
  protected readonly registrando = signal<string | null>(null)
  /** Lo que va a leer cada persona: quien confirma lo ve antes de avisar. */
  protected readonly alcance = (l: ListaDeAfectados) =>
    T.lista.datos(
      tiposDeDato.filter((d) => l.datos.includes(d.valor)).map((d) => d.texto.toLowerCase()).join(', '),
      l.desde ? T.lista.desde(formatearDia(l.desde)) : T.lista.sinFecha,
    )
  private readonly aviso = computed(() => {
    const c = this.carga()
    return c.tipo === 'lista' ? c.aviso : undefined
  })
  protected readonly dialogo = computed(() => {
    const a = this.aviso()
    switch (this.pregunta()) {
      case 'descartar': return { titulo: T.lista.preguntaDescartar, descripcion: T.lista.consecuenciaDescartar, accion: T.lista.descartar }
      case 'cerrar': return { titulo: T.cierre.pregunta, descripcion: T.cierre.consecuencia, accion: T.cierre.confirmar }
      case 'noCerrar': return { titulo: T.cierre.preguntaDescartar, descripcion: T.cierre.consecuenciaDescartar, accion: T.cierre.descartar }
      default: return { titulo: T.lista.preguntaConfirmar(a?.listaPorConfirmar?.cantidad ?? 0), descripcion: T.lista.consecuenciaConfirmar, accion: T.lista.confirmar }
    }
  })
  private ultima = 0

  constructor() {
    inject(ExplicadorDeVista).fijar(T.proposito)
    effect(() => {
      this.incidenteId()
      untracked(() => this.cargar())
    })
  }

  protected cargar(): void {
    const esta = ++this.ultima
    this.carga.set({ tipo: 'cargando' })
    this.api.consultar(this.incidenteId()).subscribe({
      next: (aviso) => esta === this.ultima && this.carga.set({ tipo: 'lista', aviso }),
      error: (x: unknown) => esta === this.ultima && this.carga.set({ tipo: 'error', error: traducirError(x) }),
    })
  }

  protected ejecutar(): void {
    const que = this.pregunta()
    if (this.ocupado() || !que) return
    const id = this.incidenteId()
    const lista = this.aviso()?.listaPorConfirmar?.listaId ?? ''
    const cierre = this.aviso()?.cierre?.cierreId ?? ''
    const [pedido, hecho]: [Observable<unknown>, string] =
      que === 'cerrar' ? [this.api.resolverCierre(id, cierre, 'CONFIRMAR'), T.cierre.hecho]
      : que === 'noCerrar' ? [this.api.resolverCierre(id, cierre, 'DESCARTAR'), T.cierre.descartado]
      : que === 'confirmar' ? [this.api.resolver(id, lista, 'CONFIRMAR'), T.lista.confirmada]
      : [this.api.resolver(id, lista, 'DESCARTAR'), T.lista.descartada]
    this.ocupado.set(true)
    pedido.subscribe({
      next: () => this.alGuardar(hecho),
      error: (x: unknown) => {
        const e = traducirError(x)
        this.terminar('', e.sinConexion || e.tiempoAgotado ? T.sinConfirmar : e.mensaje)
      },
    })
  }

  protected alGuardar(hecho: string): void {
    this.terminar(hecho, '')
  }

  /** Haya salido o no, se vuelve a leer: la pantalla muestra lo que quedó, no lo que se esperaba. */
  private terminar(recibo: string, rechazo: string): void {
    this.pregunta.set(null)
    this.registrando.set(null)
    this.ocupado.set(false)
    this.recibo.set(recibo)
    this.rechazo.set(rechazo)
    this.cargar()
  }
}
