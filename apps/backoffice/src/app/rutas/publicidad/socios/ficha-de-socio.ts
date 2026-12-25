import { ChangeDetectionStrategy, Component, ElementRef, computed, inject, input, linkedSignal, viewChild } from '@angular/core'
import { Router, RouterLink } from '@angular/router'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { Esqueleto } from '@aportaya/ui/esqueleto/esqueleto'
import { EstadoDeError } from '@aportaya/ui/estado-de-error/estado-de-error'
import { EstadoVacio } from '@aportaya/ui/estado-vacio/estado-vacio'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { TONO_DE_EXPEDIENTE } from './bandeja-de-socios'
import { recursoDeCuenta } from './dominio/cuenta-del-negocio'
import { recursoDeExpediente } from './dominio/expedientes'
import { PASOS, esPaso, pasoParaRetomar, pasosDe, type Paso } from './dominio/pasos'
import { traducirRechazo } from './dominio/rechazos'
import { FormularioDeDatos } from './formulario-de-datos'
import { PasoDeDecision } from './paso-de-decision'
import { PasosDelAlta } from './pasos-del-alta'
import { SeccionDeAccesos } from './seccion-de-accesos'
import { SeccionDeBeneficiarios } from './seccion-de-beneficiarios'
import { SeccionDeCribado } from './seccion-de-cribado'
import { SeccionDeCuenta } from './seccion-de-cuenta'
import { SeccionDeDocumentos } from './seccion-de-documentos'
import { SeccionDePaquete } from './seccion-de-paquete'
import { SeccionDeRepresentante } from './seccion-de-representante'
import type { ExpedienteDeSocio } from './dominio/tipos'
import { textosSocios } from './textos'

const t = textosSocios

/**
 * CU-143, CU-145 y CU-175 · El asistente único del alta (E7): siete pasos con su estado, retomable desde cualquier máquina
 * porque el avance vive en el servidor (`pasoActual`). El paso abierto va en la URL (`?paso=`), así un enlace lleva justo ahí.
 * Cada acción invalida solo lo que cambió. Cargando, error accionable, 403 y 404 explicados.
 */
@Component({
  selector: 'ap-ficha-de-socio',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, CabeceraDePagina, ChipEstado, Esqueleto, EstadoDeError, EstadoVacio, FormularioDeDatos, PasoDeDecision, PasosDelAlta, RouterLink, SeccionDeAccesos, SeccionDeBeneficiarios, SeccionDeCribado, SeccionDeCuenta, SeccionDeDocumentos, SeccionDePaquete, SeccionDeRepresentante],
  template: `
    <section class="pantalla">
      <a class="volver" routerLink="/publicidad/socios">← {{ t.ficha.volver }}</a>
      @if (expediente.isLoading() && !expediente.hasValue()) {
        <ap-esqueleto forma="filas" [lineas]="6" etiqueta="Cargando el expediente" />
      } @else if (expediente.error()) {
        @if (estadoDeError() === 403) { <ap-estado-vacio motivo="porPermiso" [titulo]="t.ficha.sinPermiso" icono="candado" /> }
        @else if (estadoDeError() === 404) { <ap-estado-vacio [titulo]="t.ficha.noExiste" explicacion="El socio no existe o fue dado de baja. Volvé al listado de socios y elegí otro." icono="sinResultados" /> }
        @else { <ap-estado-de-error [mensaje]="mensajeDeError()" [trazaId]="trazaDeError()" (reintentar)="expediente.reload()" /> }
      } @else if (expediente.value(); as e) {
        <ap-cabecera-de-pagina eyebrow="Socio comercial" [titulo]="e.razonSocial" [descripcion]="t.ficha.proposito">
          <ap-chip-estado acciones [tono]="tono()">{{ t.estados[e.estado] }}</ap-chip-estado>
          @if (e.estadoSocio === 'ACTIVO' || e.estadoSocio === 'POSTULADO') {
            <a acciones class="enlace" [routerLink]="['/publicidad/socios', e.socioId, 'importacion']">{{ t.importacion.titulo }}</a>
          }
        </ap-cabecera-de-pagina>
        @if (e.pasoActual === 'LISTO') { <ap-alerta tono="ok">{{ t.pasos.terminado }}</ap-alerta> }
        <div class="asistente">
          <ap-pasos-del-alta [pasos]="pasos()" [actual]="abierto()" (elegido)="ir($event)" />
          <div class="panel" #panel tabindex="-1" role="region" [attr.aria-label]="t.pasos[abierto()]">
            @switch (abierto()) {
              @case ('datos') {
                <h2 class="titulo">{{ t.pasos.datos }}</h2>
                @if (resuelto()) { <p class="nota">{{ t.datos.soloLectura }}</p><dl>@for (d of datos(); track d.nombre) { <div><dt>{{ d.nombre }}</dt><dd>{{ d.valor }}</dd></div> }</dl> }
                @else { <ap-formulario-de-datos [expediente]="e" (listo)="recibir($event)" (recargar)="expediente.reload()" /> }
              }
              @case ('documentos') { <ap-seccion-de-documentos [socioId]="e.socioId" [documentos]="e.documentos" [editable]="!resuelto()" (subido)="expediente.reload()" /> }
              @case ('personas') {
                <ap-seccion-de-representante [expediente]="e" [editable]="!resuelto()" (cambio)="recibir($event)" />
                <hr />
                <ap-seccion-de-beneficiarios [expediente]="e" [editable]="!resuelto()" (cambio)="recibir($event)" (recargar)="expediente.reload()" />
              }
              @case ('cuenta') {
                <ap-seccion-de-cuenta [socioId]="e.socioId" [cuenta]="cuenta.hasValue() ? cuenta.value() : null" (cambio)="cuenta.reload(); expediente.reload()" />
                <hr />
                <ap-seccion-de-cribado [expediente]="e" [editable]="!resuelto()" (cambio)="recibir($event)" />
              }
              @case ('decision') { <ap-paso-de-decision [expediente]="e" (cambio)="recibir($event)" /> }
              @case ('paquete') { <ap-seccion-de-paquete [expediente]="e" (cambio)="expediente.reload()" /> }
              @case ('accesos') { <ap-seccion-de-accesos [expediente]="e" (cambio)="expediente.reload()" /> }
            }
            <div class="pie">
              @if (vecino(-1); as p) { <ap-boton tamano="sm" variante="fantasma" icono="flechaIzquierda" (pulsado)="ir(p)">{{ t.pasos.anterior }}</ap-boton> }
              @if (vecino(1); as p) { <ap-boton class="siguiente" tamano="sm" icono="flechaDerecha" (pulsado)="ir(p)">{{ t.pasos.seguir }}</ap-boton> }
            </div>
          </div>
        </div>
      }
    </section>
  `,
  styles: `
    .pantalla { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); min-width: 0; }
    .volver, .enlace { color: var(--brand-texto); font: var(--t-cuerpo-fuerte); text-decoration: none; min-height: var(--area-tactil); display: inline-flex; align-items: center; justify-self: start; }
    .volver:focus-visible, .enlace:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
    .asistente { display: grid; gap: var(--s4); grid-template-columns: minmax(0, 1fr); align-items: start; }
    .panel { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); min-width: 0; padding: var(--s5); border: var(--borde-fino) solid var(--border); border-radius: var(--r-lg); background: var(--surface); }
    .panel:focus { outline: none; }
    .titulo { font: var(--t-titulo-3); margin: 0; }
    .nota { color: var(--text-2); margin: 0; font: var(--t-cuerpo-chico); }
    hr { width: 100%; margin: 0; border: 0; border-top: var(--borde-fino) solid var(--border); }
    dl { display: grid; gap: var(--s3) var(--s4); grid-template-columns: repeat(auto-fit, minmax(min(100%, 14rem), 1fr)); margin: 0; }
    dt { color: var(--text-2); font: var(--t-cuerpo-chico); }
    dd { margin: 0; overflow-wrap: anywhere; }
    .pie { display: flex; flex-wrap: wrap; justify-content: space-between; gap: var(--s2); padding-top: var(--s4); border-top: var(--borde-fino) solid var(--border); }
    .siguiente { margin-inline-start: auto; }
    @media (min-width: 64rem) { .asistente { grid-template-columns: 17rem minmax(0, 1fr); } }
  `,
})
export class FichaDeSocio {
  /** De la ruta (`withComponentInputBinding`). */
  readonly socioId = input.required<string>()
  /** De la URL: `?paso=documentos`. */
  readonly paso = input<string>()
  private readonly router = inject(Router)
  private readonly panel = viewChild<ElementRef<HTMLElement>>('panel')
  protected readonly t = t
  protected readonly expediente = recursoDeExpediente(() => this.socioId())
  protected readonly cuenta = recursoDeCuenta(() => this.socioId())

  private readonly error = computed(() => this.expediente.error() as Partial<ErrorTraducido> | undefined)
  protected readonly estadoDeError = computed(() => this.error()?.estado)
  protected readonly mensajeDeError = computed(() => traducirRechazo(this.error()).mensaje)
  protected readonly trazaDeError = computed(() => this.error()?.trazaId)
  private readonly valor = computed(() => (this.expediente.hasValue() ? this.expediente.value() : undefined))
  protected readonly tono = computed(() => TONO_DE_EXPEDIENTE[this.valor()?.estado ?? 'BORRADOR'])
  protected readonly resuelto = computed(() => ['APROBADO', 'RECHAZADO'].includes(this.valor()?.estado ?? ''))
  protected readonly pasos = computed(() => (this.valor() ? pasosDe(this.valor()!) : []))

  /**
   * El abierto: el de la URL o, sin uno, donde quedó el alta. Se fija UNA vez por socio: completar algo no salta solo de paso
   * bajo los pies de quien está mirando.
   */
  protected readonly abierto = linkedSignal<{ socio: string | undefined; pedido: string | undefined }, Paso>({
    source: () => ({ socio: this.valor()?.socioId, pedido: this.paso() }),
    computation: ({ pedido }) => (esPaso(pedido) ? pedido : this.valor() ? pasoParaRetomar(this.valor()!) : 'datos'),
    equal: (a, b) => a === b,
  })
  protected readonly vecino = (salto: 1 | -1): Paso | undefined => PASOS[PASOS.indexOf(this.abierto()) + salto]
  protected readonly datos = computed(() => {
    const e = this.valor()
    const d = t.datos
    return !e
      ? []
      : [
          { nombre: d.razonSocial, valor: e.razonSocial },
          { nombre: d.nit, valor: e.nit ?? '—' },
          { nombre: d.matricula, valor: e.matriculaSeprec ?? '—' },
          { nombre: d.domicilio, valor: e.domicilioLegal ?? '—' },
          { nombre: d.correo, valor: e.emailContacto ?? '—' },
        ]
  })

  /**
   * Lo guardado ya trae el expediente con su versión nueva: se usa eso. Volver a pedirlo dejaba un momento con la versión
   * vieja, y lo siguiente que se guardaba parecía pisar a otra persona.
   */
  protected recibir(e: ExpedienteDeSocio | undefined): void {
    if (e) this.expediente.set(e)
    else this.expediente.reload()
  }

  protected ir(p: Paso): void {
    this.abierto.set(p)
    void this.router.navigate([], { queryParams: { paso: p }, queryParamsHandling: 'merge' })
    // El foco acompaña al contenido: quien usa teclado o lector no se queda en el botón de un paso que ya no está.
    this.panel()?.nativeElement.focus()
  }
}
