import { httpResource } from '@angular/common/http'
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { EstadoDePantalla } from '@aportaya/ui/estado-de-pantalla/estado-de-pantalla'
import { TablaDeDatos, type Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import { SocioActivo } from '../../nucleo/socio-activo'
import { crearUrlDelSocio } from '../../nucleo/url-del-socio'
import { ErrorDeLectura } from '../comun/error-de-lectura'
import { resumenDelHorario, type Lista, type Sucursal } from './dominio/sucursales'
import { FormularioDeSucursal } from './formulario-de-sucursal'

/**
 * CU-168 · las sucursales donde el negocio atiende y entrega. Las ven todos sus usuarios; crear y editar es de ADMIN (el
 * servidor lo exige: 403 AP-CU168-01). No se borran: se cierran, y las compras que la eligieron la conservan.
 */
@Component({
  selector: 'ap-vista-de-sucursales',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, CabeceraDePagina, ChipEstado, ErrorDeLectura, EstadoDePantalla, FormularioDeSucursal, TablaDeDatos],
  template: `
    <div class="encabezado">
      <ap-cabecera-de-pagina eyebrow="Cuenta" titulo="Sucursales" descripcion="Dónde atendés y dónde retiran tus clientes. La tienda ordena los productos por cercanía a ellas." />
      @if (abreNuevas()) { <ap-boton variante="primario" icono="mas" (pulsado)="abrir(null)">Nueva sucursal</ap-boton> }
    </div>
    @if (aviso(); as a) { <ap-alerta tono="ok">{{ a }}</ap-alerta> }
    <ap-estado-de-pantalla [recurso]="sucursales" [vacio]="sinItems" [mensajeVacio]="mensajeVacio()" [accionVacio]="abreNuevas() ? 'Crear la primera sucursal' : undefined" (actuarEnVacio)="abrir(null)" etiquetaDeCarga="Cargando las sucursales" (reintentar)="sucursales.reload()">
      <ng-template #plantillaError let-e><ap-error-de-lectura [error]="e" (reintentar)="sucursales.reload()" /></ng-template>
      <ap-tabla-de-datos titulo="Sucursales del negocio" [tituloVisible]="false" [columnas]="columnas()" [filas]="filas()" [identidad]="porId" [cabecera]="true" textoRegistros="Sucursales">
        <ng-template #celda let-s let-c="columna">
          @switch (c.clave) {
            @case ('nombre') { <span class="pila"><span class="nombre">{{ s.nombre }}</span> <span class="sub">{{ s.direccion }}, {{ s.ciudad }}</span> @if (s.referencia) { <span class="sub">{{ s.referencia }}</span> }</span> }
            @case ('horario') { {{ resumen(s.horario) }} }
            @case ('estado') {
              @if (s.estado === 'ACTIVA') { <ap-chip-estado tono="ok" icono="aprobar">Abierta</ap-chip-estado> }
              @else { <ap-chip-estado tono="apagado" icono="pausa">Cerrada</ap-chip-estado> }
            }
            @case ('sucursalId') { <ap-boton tamano="sm" variante="secundario" icono="editar" (pulsado)="abrir(s)">Editar<span class="oculto"> {{ s.nombre }}</span></ap-boton> }
          }
        </ng-template>
      </ap-tabla-de-datos>
    </ap-estado-de-pantalla>
    <ap-formulario-de-sucursal [sucursal]="elegida()" [(abierto)]="editando" (guardada)="alGuardar($event)" />
  `,
  styles: `
    :host { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); }
    .encabezado { display: flex; flex-wrap: wrap; align-items: flex-end; justify-content: space-between; gap: var(--s3); }
    .pila { display: grid; gap: var(--s1); min-width: 0; }
    .nombre { font: var(--t-cuerpo-fuerte); color: var(--text); overflow-wrap: anywhere; }
    .sub { font: var(--t-ayuda); color: var(--text-3); overflow-wrap: anywhere; }
    .oculto { position: absolute; width: var(--borde-fino); height: var(--borde-fino); overflow: hidden; clip: rect(0 0 0 0); white-space: nowrap; }
  `,
})
export class VistaDeSucursales {
  private readonly url = crearUrlDelSocio()
  private readonly socio = inject(SocioActivo)
  readonly sucursales = httpResource<Lista>(() => this.url('/sucursales'))
  /** Quien trabaja en algunas sucursales edita las suyas; abrir una nueva es de quien trabaja en todas (CU-168). */
  protected readonly abreNuevas = computed(() => this.administra() && this.socio.todasLasSucursales())
  protected readonly administra = computed(() => this.socio.tiene('SUCURSALES_GESTIONAR'))
  protected readonly filas = computed<Sucursal[]>(() => (this.sucursales.hasValue() ? this.sucursales.value().items : []))
  protected readonly elegida = signal<Sucursal | null>(null)
  protected readonly editando = signal(false)
  protected readonly aviso = signal<string | null>(null)
  protected readonly sinItems = (l: Lista): boolean => l.items.length === 0
  protected readonly porId = (s: Sucursal): string => s.sucursalId
  protected readonly resumen = resumenDelHorario
  protected readonly mensajeVacio = computed(() =>
    this.abreNuevas()
      ? 'Todavía no cargaste sucursales. Sin una, tus productos no aparecen por cercanía y el cliente no sabe dónde retirar.'
      : 'Tu negocio todavía no cargó sucursales. Pedíselo a quien lo administra.',
  )
  protected readonly columnas = computed<Columna<Sucursal>[]>(() => [
    { clave: 'nombre', titulo: 'Sucursal' }, { clave: 'horario', titulo: 'Horario' }, { clave: 'estado', titulo: 'Estado' },
    ...(this.administra() ? [{ clave: 'sucursalId', titulo: 'Acciones' } as Columna<Sucursal>] : []),
  ])

  protected abrir(s: Sucursal | null): void {
    this.aviso.set(null)
    this.elegida.set(s)
    this.editando.set(true)
  }

  protected alGuardar({ sucursal, nueva }: { sucursal: Sucursal; nueva: boolean }): void {
    this.aviso.set(`${nueva ? 'Creamos' : 'Guardamos'} «${sucursal.nombre}».${sucursal.estado === 'INACTIVA' ? ' Ya no se ofrece para retirar compras nuevas.' : ''}`)
    this.sucursales.reload()
  }
}
