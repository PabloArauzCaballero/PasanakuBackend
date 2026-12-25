import { ChangeDetectionStrategy, Component, computed, input, signal } from '@angular/core'
import { RouterLink } from '@angular/router'
import { Boton } from '@aportaya/ui/boton/boton'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import { Esqueleto } from '@aportaya/ui/esqueleto/esqueleto'
import { EstadoDeError } from '@aportaya/ui/estado-de-error/estado-de-error'
import { EstadoVacio } from '@aportaya/ui/estado-vacio/estado-vacio'
import { ListaDeRequisitos, type Requisito } from '@aportaya/ui/lista-de-requisitos/lista-de-requisitos'
import { SeccionDeExpediente } from '@aportaya/ui/seccion-de-expediente/seccion-de-expediente'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { TONO_DE_EXPEDIENTE } from './bandeja-de-socios'
import { recursoDeCuenta } from './dominio/cuenta-del-negocio'
import { accionesDeExpediente, recursoDeExpediente } from './dominio/expedientes'
import { traducirRechazo, type Rechazo } from './dominio/rechazos'
import type { Faltante } from './dominio/tipos'
import { SeccionDeCredenciales } from './seccion-de-credenciales'
import { SeccionDeCuenta } from './seccion-de-cuenta'
import { SeccionDeDecision } from './seccion-de-decision'
import { SeccionDeDocumentos } from './seccion-de-documentos'
import { textosSocios } from './textos'

const t = textosSocios
const REQUISITOS = Object.keys(t.faltantes) as Faltante[]

/**
 * CU-143/144/145 · La ficha del expediente KYB: datos, representante (KYC), cribado (sin motivo: deber de reserva),
 * documentos, cuenta del negocio, lo que falta y la decisión; aprobado, «Enviar credenciales» e «Importar catálogo».
 * Cada acción invalida SOLO lo que cambió (expediente y/o cuenta). Cargando, error accionable, 403 y 404 explicados.
 */
@Component({
  selector: 'ap-ficha-de-socio',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Boton, CabeceraDePagina, ChipEstado, ErrorDeEnvio, Esqueleto, EstadoDeError, EstadoVacio, ListaDeRequisitos, RouterLink, SeccionDeCredenciales, SeccionDeCuenta, SeccionDeDecision, SeccionDeDocumentos, SeccionDeExpediente],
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
        <div class="grilla">
          <ap-seccion-de-expediente class="tarjeta" [titulo]="t.ficha.datos" [datos]="datos()" [actualizadoIso]="e.creadoEn" />
          <div class="tarjeta">
            <h2 class="titulo">{{ t.ficha.faltantes }}</h2>
            @if (e.faltantes.length === 0) { <p class="nota">{{ t.ficha.listo }}</p> }
            <ap-lista-de-requisitos [requisitos]="requisitos()" />
          </div>
          <div class="tarjeta">
            <h2 class="titulo">{{ t.ficha.representante }}</h2>
            @if (e.representanteLegal; as r) {
              <p class="fila"><span>{{ r.nombre }}</span><ap-chip-estado [tono]="r.kycAprobado ? 'ok' : 'aviso'">{{ r.kycAprobado ? t.ficha.kycOk : t.ficha.kycPendiente }}</ap-chip-estado></p>
            } @else { <p class="nota">{{ t.ficha.sinRepresentante }}</p> }
            <h2 class="titulo">{{ t.ficha.cribado }}</h2>
            @if (e.cribado; as c) {
              <p class="fila"><ap-chip-estado [tono]="c.resultado === 'SIN_COINCIDENCIA' || c.resultado === 'DESCARTADA' ? 'ok' : c.resultado === 'CONFIRMADA' ? 'error' : 'aviso'">{{ t.cribados[c.resultado] }}</ap-chip-estado></p>
              <p class="nota">{{ t.ficha.reservaCribado }}</p>
            } @else {
              <p class="nota">{{ t.ficha.sinCribado }}</p>
              <ap-error-de-envio [error]="errorDeCribado()" />
              <ap-boton icono="escudo" [cargando]="cribando()" [deshabilitado]="cribando()" (pulsado)="cribar()">{{ t.ficha.pedirCribado }}</ap-boton>
            }
          </div>
          <ap-seccion-de-documentos class="tarjeta" [socioId]="e.socioId" [documentos]="e.documentos" [editable]="!resuelto()" (subido)="expediente.reload()" />
          <ap-seccion-de-cuenta class="tarjeta" [socioId]="e.socioId" [cuenta]="cuenta.hasValue() ? cuenta.value() : null" (cambio)="cuenta.reload(); expediente.reload()" />
          @if (!resuelto()) { <ap-seccion-de-decision class="tarjeta" [expediente]="e" (cambio)="expediente.reload()" /> }
          @if (e.motivoDecision) { <p class="tarjeta nota">Motivo de la decisión: {{ e.motivoDecision }}</p> }
          <ap-seccion-de-credenciales class="tarjeta" [socioId]="e.socioId" [aprobado]="e.estado === 'APROBADO'" />
        </div>
      }
    </section>
  `,
  styles: `
    .pantalla { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); min-width: 0; }
    .volver, .enlace { color: var(--brand-texto); font: var(--t-cuerpo-fuerte); text-decoration: none; min-height: var(--area-tactil); display: inline-flex; align-items: center; }
    .volver:focus-visible, .enlace:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
    .grilla { display: grid; gap: var(--s4); grid-template-columns: repeat(auto-fit, minmax(min(100%, 24rem), 1fr)); align-items: start; }
    .tarjeta { display: grid; gap: var(--s3); padding: var(--s5); border: var(--borde-fino) solid var(--border); border-radius: var(--r-lg); background: var(--surface); min-width: 0; }
    .titulo { font: var(--t-titulo-3); margin: 0; }
    .nota { color: var(--text-2); margin: 0; font: var(--t-cuerpo-chico); }
    .fila { display: flex; flex-wrap: wrap; align-items: center; gap: var(--s3); margin: 0; }
  `,
})
export class FichaDeSocio {
  /** De la ruta (`withComponentInputBinding`). */
  readonly socioId = input.required<string>()
  protected readonly t = t
  protected readonly expediente = recursoDeExpediente(() => this.socioId())
  protected readonly cuenta = recursoDeCuenta(() => this.socioId())
  private readonly acciones = accionesDeExpediente()
  protected readonly cribando = signal(false)
  protected readonly errorDeCribado = signal<Rechazo | null>(null)

  private readonly error = computed(() => this.expediente.error() as Partial<ErrorTraducido> | undefined)
  protected readonly estadoDeError = computed(() => this.error()?.estado)
  protected readonly mensajeDeError = computed(() => traducirRechazo(this.error()).mensaje)
  protected readonly trazaDeError = computed(() => this.error()?.trazaId)
  protected readonly tono = computed(() => TONO_DE_EXPEDIENTE[this.expediente.value()?.estado ?? 'BORRADOR'])
  protected readonly resuelto = computed(() => ['APROBADO', 'RECHAZADO'].includes(this.expediente.value()?.estado ?? ''))
  protected readonly datos = computed(() => {
    const e = this.expediente.value()
    if (!e) return []
    return [
      { nombre: 'NIT', valor: e.nit ?? '—' },
      { nombre: 'Matrícula SEPREC', valor: e.matriculaSeprec ?? '—' },
      { nombre: 'Domicilio legal', valor: e.domicilioLegal ?? '—' },
      { nombre: 'Abierto', valor: e.creadoEn, esFecha: true },
    ]
  })
  protected readonly requisitos = computed<Requisito[]>(() => {
    const faltan = new Set(this.expediente.value()?.faltantes ?? [])
    return REQUISITOS.map((id) => ({ id, nombre: t.faltantes[id], estado: faltan.has(id) ? 'pendiente' : 'cumplido' }))
  })

  async cribar(): Promise<void> {
    if (this.cribando()) return
    this.cribando.set(true)
    this.errorDeCribado.set(null)
    try {
      await this.acciones.solicitarCribado(this.socioId())
      this.expediente.reload()
    } catch (e) {
      this.errorDeCribado.set(traducirRechazo(e))
    } finally {
      this.cribando.set(false)
    }
  }
}
