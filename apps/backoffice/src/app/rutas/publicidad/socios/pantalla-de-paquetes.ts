import { ChangeDetectionStrategy, Component, computed, inject, signal, viewChild } from '@angular/core'
import { RouterLink } from '@angular/router'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { DialogoDeConfirmacion } from '@aportaya/ui/dialogo-de-confirmacion/dialogo-de-confirmacion'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import { Esqueleto } from '@aportaya/ui/esqueleto/esqueleto'
import { EstadoDeError } from '@aportaya/ui/estado-de-error/estado-de-error'
import { EstadoVacio } from '@aportaya/ui/estado-vacio/estado-vacio'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import { accionesDePaquetes, recursoDePaquetes, resumenDePaquete } from './dominio/paquetes'
import { traducirRechazo, type Rechazo } from './dominio/rechazos'
import type { Paquete } from './dominio/tipos'
import { FormularioDePaquete } from './formulario-de-paquete'
import { textosSocios } from './textos'

const t = textosSocios.paquetes

/** CU-165 · Los paquetes: qué incluye cada uno, en frases, cuántos negocios lo tienen, y crear, editar, retirar o reactivar. */
@Component({
  selector: 'ap-pantalla-de-paquetes',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, CabeceraDePagina, ChipEstado, DialogoDeConfirmacion, ErrorDeEnvio, Esqueleto, EstadoDeError, EstadoVacio, FormularioDePaquete, RouterLink],
  template: `
    <section class="pantalla">
      <a class="volver" routerLink="/publicidad/socios">← {{ textos.ficha.volver }}</a>
      <ap-cabecera-de-pagina eyebrow="Socio comercial" [titulo]="t.titulo" [descripcion]="t.proposito">
        <ap-boton acciones variante="primario" icono="mas" [deshabilitado]="!lista.hasValue()" (pulsado)="abrir(null)">{{ t.nuevo }}</ap-boton>
      </ap-cabecera-de-pagina>
      @if (aviso()) { <div role="status"><ap-alerta tono="ok">{{ t.guardado }}</ap-alerta></div> }
      <ap-error-de-envio [error]="rechazo()" />
      @if (lista.isLoading() && !lista.hasValue()) { <ap-esqueleto forma="filas" [lineas]="4" etiqueta="Cargando los paquetes" /> }
      @else if (lista.error()) {
        @if (falla().estado === 403) { <ap-estado-vacio motivo="porPermiso" [titulo]="t.sinPermiso" icono="candado" /> }
        @else { <ap-estado-de-error [mensaje]="falla().mensaje" [trazaId]="falla().trazaId" (reintentar)="lista.reload()" /> }
      } @else if (lista.value()?.items?.length) {
        <ul>
          @for (p of lista.value()!.items; track p.paqueteId) {
            <li>
              <div class="fila"><h2>{{ p.nombre }}</h2><ap-chip-estado [tono]="p.estado === 'ACTIVO' ? 'ok' : 'apagado'">{{ p.estado === 'ACTIVO' ? t.activo : t.retirado }}</ap-chip-estado></div>
              <p>{{ p.descripcion }}</p>
              <ul class="incluye">@for (r of resumen(p); track r) { <li>{{ r }}</li> }</ul>
              <p class="nota">{{ p.codigo }} · {{ t.negocios(p.negocios) }}</p>
              <div class="fila">
                <ap-boton tamano="sm" icono="editar" [deshabilitado]="ocupado()" (pulsado)="abrir(p)">{{ t.editar }}</ap-boton>
                @if (p.estado === 'ACTIVO') { <ap-boton tamano="sm" variante="fantasma" icono="prohibido" [deshabilitado]="ocupado()" (pulsado)="aRetirar.set(p); confirmando.set(true)">{{ t.retirar }}</ap-boton> }
                @else { <ap-boton tamano="sm" variante="fantasma" icono="deshacer" [deshabilitado]="ocupado()" (pulsado)="estado(p, 'ACTIVO')">{{ t.reactivar }}</ap-boton> }
              </div>
            </li>
          }
        </ul>
      } @else { <ap-estado-vacio [titulo]="t.vacio" [explicacion]="t.explicacionVacio" icono="paquete" /> }
    </section>
    <ap-formulario-de-paquete [categorias]="lista.hasValue() ? lista.value().categoriasDisponibles : []" (guardado)="alGuardar()" />
    <ap-dialogo-de-confirmacion [titulo]="t.retirar + ' ' + (aRetirar()?.nombre ?? '')" [descripcion]="t.confirmarRetirar" [textoDeConfirmar]="t.retirar" [destructivo]="true" [cargando]="ocupado()" [(abierto)]="confirmando" (confirmar)="estado(aRetirar()!, 'RETIRADO')" (cancelar)="confirmando.set(false)" />
  `,
  styles: `
    .pantalla { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); min-width: 0; }
    .volver { color: var(--brand-texto); font: var(--t-cuerpo-fuerte); text-decoration: none; min-height: var(--area-tactil); display: inline-flex; align-items: center; justify-self: start; }
    .volver:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
    ul { list-style: none; margin: 0; padding: 0; display: grid; gap: var(--s4); grid-template-columns: repeat(auto-fill, minmax(min(100%, 22rem), 1fr)); }
    ul > li { display: grid; gap: var(--s3); align-content: start; padding: var(--s5); border: var(--borde-fino) solid var(--border); border-radius: var(--r-lg); background: var(--surface); min-width: 0; }
    ul.incluye { display: block; padding-inline-start: var(--s5); list-style: disc; }
    ul.incluye > li { display: list-item; padding: 0; border: 0; background: none; }
    h2 { font: var(--t-titulo-3); margin: 0; overflow-wrap: anywhere; }
    p { margin: 0; overflow-wrap: anywhere; }
    .nota { color: var(--text-2); font: var(--t-cuerpo-chico); }
    .fila { display: flex; flex-wrap: wrap; align-items: center; gap: var(--s2) var(--s3); }
  `,
})
export class PantallaDePaquetes {
  private readonly acciones = accionesDePaquetes()
  private readonly formulario = viewChild.required(FormularioDePaquete)
  protected readonly t = t
  protected readonly textos = textosSocios
  protected readonly lista = recursoDePaquetes()
  protected readonly falla = computed(() => traducirRechazo(this.lista.error()))
  private readonly nombres = computed(() => new Map((this.lista.hasValue() ? this.lista.value().categoriasDisponibles : []).map((c) => [c.codigo, c.nombre])))
  protected readonly resumen = (p: Paquete) => resumenDePaquete(p, this.nombres())
  protected readonly aviso = signal(false)
  protected readonly ocupado = signal(false)
  protected readonly rechazo = signal<Rechazo | null>(null)
  protected readonly aRetirar = signal<Paquete | null>(null)
  protected readonly confirmando = signal(false)

  constructor() {
    inject(ExplicadorDeVista).fijar(t.proposito)
  }

  protected abrir(p: Paquete | null): void {
    this.aviso.set(false)
    this.formulario().abrir(p)
  }
  protected alGuardar(): void {
    this.aviso.set(true)
    this.lista.reload()
  }

  protected async estado(p: Paquete, estado: Paquete['estado']): Promise<void> {
    if (this.ocupado()) return
    this.ocupado.set(true)
    this.rechazo.set(null)
    this.aviso.set(false)
    try {
      const { paqueteId, version, codigo: _c, negocios: _n, estado: _e, ...contenido } = p
      await this.acciones.editar({ paqueteId, version, estado }, contenido)
      this.aviso.set(true)
    } catch (e) {
      this.rechazo.set(traducirRechazo(e))
    } finally {
      this.confirmando.set(false)
      this.ocupado.set(false)
      this.lista.reload()
    }
  }
}
