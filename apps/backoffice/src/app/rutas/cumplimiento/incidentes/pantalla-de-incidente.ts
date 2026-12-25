import { afterNextRender, ChangeDetectionStrategy, Component, computed, effect, ElementRef, inject, Injector, input, signal, untracked, viewChild } from '@angular/core'
import { RouterLink } from '@angular/router'
import type { AvisoALosAfectados } from 'clientes/angular/cumplimiento'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { DialogoDeConfirmacion } from '@aportaya/ui/dialogo-de-confirmacion/dialogo-de-confirmacion'
import { Esqueleto } from '@aportaya/ui/esqueleto/esqueleto'
import { EstadoDeError } from '@aportaya/ui/estado-de-error/estado-de-error'
import { EstadoVacio } from '@aportaya/ui/estado-vacio/estado-vacio'
import { formatearFecha } from '@aportaya/ui/fecha/fecha'
import { Icono } from '@aportaya/ui/icono/icono'
import { TarjetaKPI } from '@aportaya/ui/tarjeta-kpi/tarjeta-kpi'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { traducirError } from '../compartido/errores-de-cumplimiento'
import { crearAvisoALosAfectados } from './dominio/afectados'
import { CargaDeAfectados } from './carga-de-afectados'
import { CierreDelAviso } from './cierre-del-aviso'
import { EstimacionDeAfectados } from './estimacion-de-afectados'
import { ListaPorConfirmar } from './lista-por-confirmar'
import { PersonasDelAviso } from './personas-del-aviso'
import { decision, descarta, textoDeLaPregunta, type Pregunta } from './preguntas'
import { RegistroPorOtroMedio } from './registro-por-otro-medio'
import { situaciones, textosDeIncidente as T } from './textos'

type Carga = { tipo: 'cargando' } | { tipo: 'lista'; aviso: AvisoALosAfectados } | { tipo: 'error'; error: ErrorTraducido }

/**
 * CU-55 · a cuántas personas afectadas les llegó el aviso (condición 137, R-SEG-21). «Notificado» lo dice el conteo del
 * servidor, no un botón: acá se carga la lista, la confirma otra persona y se ve a quién no le llegó.
 */
@Component({
  selector: 'ap-pantalla-de-incidente',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, CabeceraDePagina, CargaDeAfectados, CierreDelAviso, DialogoDeConfirmacion, Esqueleto, EstadoDeError, EstadoVacio, EstimacionDeAfectados, Icono, ListaPorConfirmar, PersonasDelAviso, RegistroPorOtroMedio, RouterLink, TarjetaKPI],
  styleUrl: '../descargos/descargos.css',
  template: `
    <section class="pantalla" [attr.aria-busy]="carga().tipo === 'cargando' || releyendo()">
      <a class="volver" routerLink="/cumplimiento/seguridad/incidentes"><ap-icono nombre="flechaIzquierda" tamano="s4" />{{ t.volver }}</a>
      <ap-cabecera-de-pagina eyebrow="Cumplimiento" [titulo]="t.titulo" [descripcion]="t.proposito" />
      @if (recibo(); as r) { <ap-alerta #resultado tabindex="-1" tono="ok" role="status">{{ r }}</ap-alerta> }
      @if (rechazo(); as r) { <ap-alerta #resultado tabindex="-1" tono="error" role="alert">{{ r }}</ap-alerta> }
      @let c = carga();
      @switch (c.tipo) {
        @case ('cargando') { <ap-esqueleto [lineas]="6" [etiqueta]="t.cargando" /> }
        @case ('error') {
          @if (c.error.estado === 403) { <ap-estado-vacio motivo="porPermiso" [titulo]="t.sinPermiso" [explicacion]="t.sinPermisoExplicacion" /> }
          @else if (c.error.codigo === 'AP-CU55-03') { <ap-estado-vacio [titulo]="t.noExiste" [explicacion]="t.noExisteExplicacion" /> }
          @else { <ap-estado-de-error [titulo]="t.errorTitulo" [mensaje]="c.error.mensaje" [trazaId]="c.error.trazaId" (reintentar)="leer()" /> }
        }
        @case ('lista') {
          @let a = c.aviso;
          @let s = situaciones[a.situacion];
          @let cerrado = !!a.cierre && !!a.notificadoEn;
          <ap-alerta [tono]="cerrado ? 'aviso' : s.tono" [titulo]="a.codigo + ' · ' + s.corto">
            {{ cerrado ? t.cerrado : s.explicacion }}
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
          }
          <div class="acciones"><ap-boton icono="recarga" [cargando]="releyendo()" (pulsado)="actualizar()">{{ t.actualizar }}</ap-boton></div>
          @if (a.sinEntregar > 0) {
            <section class="tarjeta" aria-labelledby="t-fallidos">
              <h2 id="t-fallidos">{{ t.fallidos }}</h2>
              <p class="aviso">{{ t.fallidosExplicacion }}</p>
              <ap-personas-del-aviso [incidenteId]="incidenteId()" situacion="SIN_ENTREGAR" [titulo]="t.fallidos" [conRegistro]="true" (registrar)="registrando.set($event)" [lectura]="lectura()" />
              @if (registrando(); as persona) {
                <ap-registro-por-otro-medio [incidenteId]="incidenteId()" [usuarioId]="persona" (guardado)="alGuardar(t.otroMedio.hecho)" (cancelar)="registrando.set(null)" />
              }
            </section>
          }
          @if (a.situacion !== 'NO_CORRESPONDE') {
            <ap-estimacion-de-afectados [estado]="a" [lectura]="lectura()" [ocupado]="quieta()" (guardada)="alGuardar($event)" (decidir)="pregunta.set($event === 'CONFIRMAR' ? 'bajar' : 'noBajar')" />
          }
          @if (a.cierre || a.sePuedeCerrar) {
            <ap-cierre-del-aviso [estado]="a" [lectura]="lectura()" [ocupado]="quieta()" (pedido)="alGuardar(t.cierre.pedidoHecho)" (decidir)="pregunta.set($event === 'CONFIRMAR' ? 'cerrar' : 'noCerrar')" />
          }
          @if (a.avisadosPorOtroMedio > 0) {
            <section class="tarjeta" aria-labelledby="t-avisadas">
              <h2 id="t-avisadas">{{ t.avisadas }}</h2>
              <ap-personas-del-aviso [incidenteId]="incidenteId()" situacion="POR_OTRO_MEDIO" [titulo]="t.avisadas" [lectura]="lectura()" />
            </section>
          }
          @if (a.listaPorConfirmar; as l) {
            <ap-lista-por-confirmar [incidenteId]="incidenteId()" [lista]="l" [lectura]="lectura()" [ocupado]="quieta()" (decidir)="pregunta.set($event === 'CONFIRMAR' ? 'confirmar' : 'descartar')" />
          }
          @if (a.situacion !== 'NO_CORRESPONDE') {
            <!-- Con una lista por confirmar se esconde sin desmontarla: lo que alguien venía escribiendo no se pierde. -->
            <ap-carga-de-afectados [style.display]="a.listaPorConfirmar ? 'none' : null" [lectura]="lectura()" [incidenteId]="incidenteId()" (cargada)="alGuardar(t.carga.cargada)" />
          }
          <ap-dialogo-de-confirmacion [titulo]="dialogo().titulo" [descripcion]="dialogo().descripcion" [textoDeConfirmar]="dialogo().accion" [textoDeCancelar]="t.cancelar" [destructivo]="descarta(pregunta())" [cargando]="ocupado()" [abierto]="pregunta() !== null" (abiertoChange)="$event || pregunta.set(null)" (confirmar)="ejecutar()" />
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
  private readonly aviso = computed(() => {
    const c = this.carga()
    return c.tipo === 'lista' ? c.aviso : undefined
  })
  protected readonly dialogo = computed(() => textoDeLaPregunta(this.pregunta(), this.aviso()))
  protected readonly descarta = descarta
  /** Sube con cada lectura buena: los formularios borran su «no sabemos si quedó», y las listas de personas se cierran. */
  protected readonly lectura = signal(0)
  protected readonly releyendo = signal(false)
  protected readonly quieta = computed(() => this.ocupado() || this.releyendo())
  private readonly resultado = viewChild('resultado', { read: ElementRef<HTMLElement> })
  private readonly injector = inject(Injector)
  private ultima = 0

  constructor() {
    inject(ExplicadorDeVista).fijar(T.proposito)
    effect(() => {
      this.incidenteId()
      untracked(() => {
        this.carga.set({ tipo: 'cargando' })
        this.leer()
      })
    })
  }

  /** Lee sin desmontar lo que ya se ve: hay formularios a medio escribir (regla 95.3.3). */
  protected leer(): void {
    const esta = ++this.ultima
    const habia = this.carga().tipo === 'lista'
    this.releyendo.set(habia)
    if (!habia) this.carga.set({ tipo: 'cargando' })
    this.api.consultar(this.incidenteId()).subscribe({
      next: (aviso) => {
        if (esta !== this.ultima) return
        this.releyendo.set(false)
        this.carga.set({ tipo: 'lista', aviso })
        this.lectura.update((n) => n + 1)
      },
      error: (x: unknown) => {
        if (esta !== this.ultima) return
        this.releyendo.set(false)
        if (habia) this.rechazo.set(T.noSeActualizo)
        else this.carga.set({ tipo: 'error', error: traducirError(x) })
      },
    })
  }

  protected actualizar(): void {
    this.recibo.set('')
    this.rechazo.set('')
    this.leer()
  }

  protected ejecutar(): void {
    const que = this.pregunta()
    const aviso = this.aviso()
    if (this.ocupado() || !que || !aviso) return
    const [pedido, hecho] = decision(que, aviso, this.api)
    this.ocupado.set(true)
    pedido.subscribe({
      next: () => this.alGuardar(hecho),
      error: (x: unknown) => {
        const e = traducirError(x)
        this.terminar('', e.sinConexion || e.tiempoAgotado ? T.sinConfirmar : e.mensaje)
      },
    })
  }

  protected readonly alGuardar = (hecho: string) => this.terminar(hecho, '')

  /** Haya salido o no, se vuelve a leer: la pantalla muestra lo que quedó, no lo que se esperaba. */
  private terminar(recibo: string, rechazo: string): void {
    this.pregunta.set(null)
    this.registrando.set(null)
    this.ocupado.set(false)
    this.recibo.set(recibo)
    this.rechazo.set(rechazo)
    this.leer()
    // Los botones que se tocaron desaparecen: sin esto el foco cae al principio de la página.
    afterNextRender(() => this.resultado()?.nativeElement.focus(), { injector: this.injector })
  }
}
