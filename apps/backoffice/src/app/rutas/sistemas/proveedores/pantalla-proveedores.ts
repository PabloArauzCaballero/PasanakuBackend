import { ChangeDetectionStrategy, Component, computed, inject, resource, signal } from '@angular/core'
import type { CambioDeProveedor } from 'clientes/angular/notificaciones/model/cambioDeProveedor'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { Icono } from '@aportaya/ui/icono/icono'
import { crearListado } from '@aportaya/ui/listado/crear-listado'
import { ListadoDeDatos } from '@aportaya/ui/listado/listado'
import { Monto } from '@aportaya/ui/monto/monto'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import { Sesion } from '../../../nucleo/sesion'
import { cargaDe, filasDe } from '../compartido/carga'
import { CifrasDeSistemas, contar, type Cifra } from '../compartido/cifras'
import { PUERTO_PROVEEDORES, type Proveedor } from '../dominio/puertos'
import { textosSistemas } from '../textos'
import { CajonProveedor } from './cajon-proveedor'
import { DialogoAltaProveedor } from './dialogo-alta-proveedor'
import { DialogoProponerCambio } from './dialogo-proponer-cambio'
import { DialogoResolverCambio } from './dialogo-resolver-cambio'
import { CAMBIOS_DE_PROVEEDOR_HABILITADOS } from './dominio/cambios-de-proveedor'
import { COLUMNAS, EXPORTABLES, type FilaDeProveedor as Fila } from './dominio/columnas-de-proveedores'
import type { ProveedorDeMensajeriaResumen } from './dominio/alta-de-proveedor'
import { adaptadorDe, costoDe, enlaceSeguro, errorDe, estadoDe, latenciaDe, resumenDeCambio, saludDe, SIN_MEDICION, tonoDeSalud, type AccionDeProveedor, type ProveedorConOperacion } from './dominio/operacion-de-proveedor'
import { PanelDeCambios } from './panel-de-cambios'

/**
 * Proveedores externos: quién lleva qué, cómo responde y cuánto costó. El costo es texto decimal con su moneda al lado
 * (regla 91.1.1/2): nunca se suma entre monedas, por eso las cifras de arriba cuentan proveedores y no importes.
 *
 * E6 (2026-12-25): salud, prioridad, conexión en uso, latencia y error; y los cambios sobre mensajería con dos personas. La
 * lista no depende de esos datos: si la operación o los cambios fallan, se ve igual y lo que falta dice «Sin medición».
 */
@Component({
  selector: 'ap-pantalla-proveedores',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, CabeceraDePagina, CajonProveedor, ChipEstado, CifrasDeSistemas, DialogoAltaProveedor, DialogoProponerCambio, DialogoResolverCambio, Icono, ListadoDeDatos, Monto, PanelDeCambios],
  template: `
    <section class="pantalla">
      <ap-cabecera-de-pagina eyebrow="Sistemas" [titulo]="t.titulo" [descripcion]="t.proposito">
        @if (carga().tipo !== 'sin-fuente') { <ap-boton acciones variante="fantasma" icono="recarga" [deshabilitado]="proveedores.isLoading()" (pulsado)="recargar()">Actualizar</ap-boton> }
        <ap-boton acciones variante="primario" icono="mas" (pulsado)="abrirAlta()">Dar de alta proveedor</ap-boton>
      </ap-cabecera-de-pagina>
      @if (aviso(); as a) { <div role="status"><ap-alerta tono="ok" [titulo]="a.titulo">{{ a.texto }}</ap-alerta></div> }
      <ap-panel-de-cambios [cambios]="cambios()" [puedeResolver]="administra() && habilitado" (resolver)="resolviendo.set($event)" />
      <ap-cifras-de-sistemas etiqueta="Resumen de proveedores" [cifras]="cifras()" [carga]="carga()" />
      @if (sinOperacion()) { <ap-alerta tono="aviso" titulo="No pudimos ver cómo están respondiendo">La lista está completa, pero faltan la conexión en uso y las mediciones. Actualizá en un momento.</ap-alerta> }
      @else if (sinMetricas()) { <ap-alerta tono="aviso" titulo="Sin datos de velocidad ni de errores">La herramienta que los mide no contestó. Lo demás está al día.</ap-alerta> }
      <ap-listado [exportable]="true" [titulo]="t.titulo" [columnas]="columnas" [listado]="listado" [carga]="carga()" ayudaDeBusqueda="Busca por nombre del proveedor, categoría o moneda." [exportables]="exportables" nombreDeRegistros="proveedores" [textoVacio]="t.vacio" explicacionVacio="Cuando se registre un proveedor externo, aparece acá con su costo real." (reintentar)="recargar()">
        <ng-template #celda let-f let-c="columna">
          @switch (c.clave) {
            @case ('nombre') { <button type="button" class="abrir" [attr.aria-label]="'Ver la ficha de ' + f.nombre" (click)="abrirFicha(f)">{{ f.nombre }}</button> }
            @case ('activo') { <ap-chip-estado [tono]="f.estado === 'Encendido' ? 'ok' : 'neutro'">{{ f.estado }}</ap-chip-estado> }
            @case ('salud') { @if (f.salud === sinMedicion) { <span class="sin">{{ f.salud }}</span> } @else { <ap-chip-estado [tono]="tono(f)">{{ f.salud }}</ap-chip-estado> } }
            @case ('costoRealUltimoPeriodo') { @if (f.moneda) { <ap-monto [monto]="f.costoRealUltimoPeriodo" [moneda]="f.moneda" [etiqueta]="'Costo real de ' + f.nombre" /> } @else { <span [class.sin]="f.costo === sinMedicion">{{ f.costo }}</span> } }
            @default { <span [class.sin]="f[c.clave] === sinMedicion">{{ f[c.clave] ?? sinMedicion }}</span> }
          }
        </ng-template>
      </ap-listado>
      <p class="pie">El costo de los cobros es el del último mes cerrado. El de los mensajes es una estimación de los últimos 30 días, con el precio cargado por mensaje.</p>
      <section class="nota" aria-labelledby="titulo-tableros">
        <h2 id="titulo-tableros">¿Querés ver cómo viene respondiendo?</h2>
        @if (tableros(); as url) {
          <p>Los tableros muestran, con gráficos, si algún proveedor tarda de más o rechaza mensajes. Se abren aparte y piden otro usuario y clave.</p>
          <a class="tableros" [href]="url" target="_blank" rel="noopener noreferrer"><ap-icono nombre="externo" tamano="s4" />Abrir los tableros</a>
        } @else if (operando()) {
          <p>Hay tableros con gráficos, pero este entorno no tiene configurada su dirección. Pedile acceso a quien administra el servidor.</p>
        } @else {
          <p>Cuando se recuperen los datos, acá aparece el enlace a los tableros con gráficos.</p>
        }
        <p>El verificador de identidad no figura en esta lista: su servicio todavía no informa cuál usa.</p>
      </section>
      <ap-cajon-proveedor [proveedor]="elegido()" [cambios]="cambios()" [puedePedir]="administra()" [habilitado]="habilitado" [(abierto)]="fichaAbierta" (pedir)="pidiendo.set($event)" />
      @if (altaAbierta()) { <ap-dialogo-alta-proveedor (cerrar)="altaAbierta.set(false)" (creado)="creado($event)" /> }
      @if (pidiendo(); as accion) { @if (elegido(); as p) { <ap-dialogo-proponer-cambio [proveedor]="p" [accion]="accion" [todos]="filas()" (cerrar)="pidiendo.set(null)" (propuesto)="propuesto($event)" /> } }
      @if (resolviendo(); as r) { <ap-dialogo-resolver-cambio [cambio]="r.cambio" [aprueba]="r.aprueba" [todos]="filas()" (cerrar)="resolviendo.set(null)" (resuelto)="resuelto($event)" /> }
    </section>
  `,
  styles: `
    :host { display: block; min-width: 0; }
    .pantalla { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s5); min-width: 0; }
    /* ap-listado deja sus pistas en «auto»: sin esto la tabla ensancha la página en vez de desplazarse en su marco. */
    ap-listado { grid-template-columns: minmax(0, 1fr); }
    .abrir { padding: 0; border: 0; background: none; font: inherit; font-weight: 600; color: var(--brand-texto); text-align: left; cursor: pointer; }
    .abrir:hover, .tableros:hover { text-decoration: underline; }
    .abrir:focus-visible, .tableros:focus-visible { outline: var(--borde-foco) solid var(--brand); outline-offset: var(--borde-desfase); }
    .sin { color: var(--text-2); }
    .pie { margin: 0; font: var(--t-ayuda); color: var(--text-2); }
    .nota { display: grid; gap: var(--s2); justify-items: start; }
    .nota h2 { margin: 0; font: var(--t-titulo-3); }
    .nota p { margin: 0; max-width: 70ch; color: var(--text-2); }
    .tableros { display: inline-flex; align-items: center; gap: var(--s2); min-height: var(--s6); font-weight: 600; color: var(--brand-texto); text-decoration: none; }
  `,
})
export class PantallaProveedores {
  constructor() {
    inject(ExplicadorDeVista).fijar(this.t.proposito)
  }

  protected readonly t = textosSistemas.proveedores
  protected readonly sinMedicion = SIN_MEDICION
  private readonly sesion = inject(Sesion)
  /** Solo decide qué se ofrece: el permiso lo exige el servidor (regla 95.6.1). */
  protected readonly administra = computed(() => this.sesion.permisos().includes('ADMIN_PLATAFORMA'))
  protected readonly habilitado = inject(CAMBIOS_DE_PROVEEDOR_HABILITADOS)
  protected readonly altaAbierta = signal(false)
  protected readonly aviso = signal<{ titulo: string; texto: string } | null>(null)
  protected readonly fichaAbierta = signal(false)
  private readonly elegidoId = signal<string | null>(null)
  protected readonly pidiendo = signal<AccionDeProveedor | null>(null)
  protected readonly resolviendo = signal<{ cambio: CambioDeProveedor; aprueba: boolean } | null>(null)

  protected abrirAlta(): void {
    this.aviso.set(null)
    this.altaAbierta.set(true)
  }
  protected abrirFicha(p: Proveedor): void {
    this.elegidoId.set(p.id)
    this.fichaAbierta.set(true)
  }

  /** L11 · Éxito del alta: cierra el diálogo, avisa que nace INACTIVO y vuelve a pedir la lista. */
  protected creado(p: ProveedorDeMensajeriaResumen): void {
    this.altaAbierta.set(false)
    this.terminar('Proveedor dado de alta', `${p.nombre} (${p.codigo}) quedó registrado como inactivo: no despacha nada hasta que se active.`)
  }
  protected propuesto(c: CambioDeProveedor): void {
    this.pidiendo.set(null)
    this.fichaAbierta.set(false)
    this.terminar('Cambio pedido', `${resumenDeCambio(c)}: queda esperando a otra persona. Hasta entonces no cambia nada.`)
  }
  protected resuelto(c: CambioDeProveedor): void {
    this.resolviendo.set(null)
    const aplicado = c.estado === 'APLICADO'
    this.terminar(aplicado ? 'Cambio aplicado' : 'Cambio rechazado', aplicado ? `${resumenDeCambio(c)}: ya está en marcha.` : `${resumenDeCambio(c)}: el proveedor queda como estaba.`)
  }
  private terminar(titulo: string, texto: string): void {
    this.aviso.set({ titulo, texto })
    this.recargar()
  }
  protected recargar(): void {
    this.proveedores.reload()
    this.operacion.reload()
    this.pedidos.reload()
  }

  private readonly puerto = inject(PUERTO_PROVEEDORES)
  protected readonly proveedores = resource({ loader: () => this.puerto.obtener() })
  private readonly operacion = resource({ loader: async () => (await this.puerto.operacion?.()) ?? null })
  private readonly pedidos = resource({ loader: async () => (await this.puerto.cambios?.()) ?? [] })
  protected readonly carga = cargaDe(this.proveedores)
  protected readonly cambios = filasDe<CambioDeProveedor>(this.pedidos)
  protected readonly operando = computed(() => (this.operacion.hasValue() ? this.operacion.value() : null))
  protected readonly sinOperacion = computed(() => this.operacion.status() === 'error' && this.carga().tipo === 'lista')
  protected readonly sinMetricas = computed(() => this.operando()?.metricasDisponibles === false)
  protected readonly tableros = computed(() => enlaceSeguro(this.operando()?.tablerosUrl))

  private readonly crudas = filasDe<Proveedor>(this.proveedores)
  protected readonly filas = computed(() => {
    const porId = new Map((this.operando()?.proveedores ?? []).map((o) => [o.proveedorId, o]))
    return this.crudas().map((p) => {
      const con: ProveedorConOperacion = { ...p, operacion: porId.get(p.id) }
      return { ...con, estado: estadoDe(con), salud: saludDe(con), conexion: adaptadorDe(con), tarda: latenciaDe(con), falla: errorDe(con), costo: costoDe(con) }
    })
  })
  protected readonly elegido = computed(() => this.filas().find((p) => p.id === this.elegidoId()) ?? null)
  protected readonly tono = tonoDeSalud

  protected readonly listado = crearListado<Fila>({
    filas: this.filas,
    camposDeBusqueda: ['nombre', 'categoria', 'moneda', 'estado', 'conexion'],
    filtros: [
      { nombre: 'categoria', etiqueta: 'Categoría', valor: (p) => p.categoria },
      { nombre: 'moneda', etiqueta: 'Moneda', valor: (p) => p.moneda },
      { nombre: 'activo', etiqueta: 'Estado', valor: (p) => p.estado },
    ],
    porPagina: 10,
    valorParaOrden: (p, clave) => (clave === 'activo' ? p.estado : p[clave as keyof Fila] as string | number),
  })
  protected readonly cifras = computed<Cifra[]>(() => {
    const f = this.filas()
    const seSabe = this.operando() !== null
    return [
      { etiqueta: 'Proveedores', valor: contar(f), icono: 'enlace' },
      { etiqueta: 'Encendidos', valor: seSabe ? contar(f, (p) => p.estado === 'Encendido') : '—', icono: 'verificado', tono: 'ok' },
      { etiqueta: 'Con simulador', valor: seSabe ? contar(f, (p) => p.operacion?.adaptador === 'SIMULADO') : '—', icono: 'advertencia', pista: 'En este entorno no mandan nada de verdad.' },
      { etiqueta: 'Monedas', valor: String(new Set(f.map((p) => p.moneda).filter(Boolean)).size), icono: 'moneda', pista: 'Los costos no se suman entre monedas.' },
    ]
  })
  protected readonly columnas = COLUMNAS
  protected readonly exportables = EXPORTABLES
}
