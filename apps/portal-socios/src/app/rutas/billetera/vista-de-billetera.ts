import { httpResource } from '@angular/common/http'
import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core'
import { RouterLink } from '@angular/router'
import type { BilleteraDeSocio, PaginaDeMovimientosDeSocio, PaginaDeRetirosDeSocio } from 'clientes/angular/nucleo-financiero'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { CuentaEnmascarada } from '@aportaya/ui/cuenta-enmascarada/cuenta-enmascarada'
import { EstadoDePantalla } from '@aportaya/ui/estado-de-pantalla/estado-de-pantalla'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import { Icono } from '@aportaya/ui/icono/icono'
import { Monto } from '@aportaya/ui/monto/monto'
import { TablaDeDatos, type Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import { TarjetaKPI } from '@aportaya/ui/tarjeta-kpi/tarjeta-kpi'
import { sirveReintentar, type ErrorTraducido } from '../../nucleo/errores'
import { crearMasPorCursor } from '../../nucleo/mas-por-cursor'
import type { Plano } from '../../nucleo/plano'
import { SocioActivo } from '../../nucleo/socio-activo'
import { crearUrlDelSocio } from '../../nucleo/url-del-socio'
import { ESTADO_DE_RETIRO, LIMITE_DE_LISTA, rotuloDe } from '../comun/estados'
import { ErrorDeLectura } from '../comun/error-de-lectura'
import { cuentaEnEspera } from '../comun/espera-de-la-cuenta'
import { VerMas } from '../comun/ver-mas'

type Billetera = Plano<BilleteraDeSocio>
type Movimiento = Plano<PaginaDeMovimientosDeSocio>['items'][number]
type Retiro = Plano<PaginaDeRetirosDeSocio>['items'][number]

const CONCEPTO: Readonly<Record<string, string>> = { VENTA_LIBERADA: 'Venta liberada', RETIRO: 'Retiro a tu cuenta', REVERSA: 'Reversa de una venta', AJUSTE: 'Ajuste de Operaciones' }
/** ¿El importe es distinto de cero? Sin aritmética de punto flotante: alcanza con buscar un dígito no nulo (91.1.1). */
export const noEsCero = (monto: string | undefined): boolean => !!monto && /[1-9]/.test(monto)

/**
 * CU-148 · la billetera del negocio: Disponible, Por liberar y En retiro tal como los calcula el mayor (nada se suma
 * acá, 91.1.5), los movimientos con su saldo después, y los retiros con «Procesando» mientras estén en curso.
 */
@Component({
  selector: 'ap-vista-de-billetera',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, CabeceraDePagina, ChipEstado, CuentaEnmascarada, EstadoDePantalla, Fecha, Icono, Monto, RouterLink, TablaDeDatos, TarjetaKPI, VerMas, ErrorDeLectura],
  template: `
    <div class="encabezado">
      <ap-cabecera-de-pagina eyebrow="Dinero" titulo="Billetera" descripcion="Lo que ganaste con tus ventas, lo que espera la entrega y lo que estás retirando." />
      @if (puedeRetirar()) { <a class="retirar" routerLink="/retirar"><ap-icono nombre="retiro" tamano="s5" />Retirar</a> }
    </div>
    <ap-estado-de-pantalla [recurso]="billetera" etiquetaDeCarga="Cargando la billetera" mensajeVacio="Todavía no hay billetera para este negocio." (reintentar)="billetera.reload()">
      <ng-template #plantillaError let-e><ap-error-de-lectura [error]="e" (reintentar)="billetera.reload()" /></ng-template>
      @if (billetera.hasValue()) {
        @let b = billetera.value();
        <div class="saldos">
          <ap-tarjeta-kpi etiqueta="Disponible" [valor]="b.disponible.monto" [moneda]="b.disponible.moneda" icono="billetera" tono="ok" pista="Lo que podés retirar ahora." />
          <ap-tarjeta-kpi etiqueta="Por liberar" [valor]="b.porLiberar.monto" [moneda]="b.porLiberar.moneda" icono="reloj" tono="info" pista="Ventas que todavía no se acreditaron. Pasan a Disponible al confirmar la entrega." />
          <ap-tarjeta-kpi etiqueta="En retiro" [valor]="b.enRetiro.monto" [moneda]="b.enRetiro.moneda" icono="retiro" tono="aviso" [pista]="noEsCero(b.enRetiro.monto) ? 'Procesando: llega a tu cuenta en 1 a 2 días hábiles.' : 'Sin retiros en curso.'" />
        </div>
        <p class="actualizado">Calculado el <ap-fecha [iso]="b.calculadoEn" /> @if (noEsCero(b.enRetiro.monto)) { <ap-chip-estado tono="aviso" icono="recarga" [vivo]="true">Procesando</ap-chip-estado> }</p>
        @if (b.cuentaBancaria; as c) {
          <section class="cuenta" aria-labelledby="titulo-cuenta">
            <h2 id="titulo-cuenta">Cuenta del negocio</h2>
            <ap-cuenta-enmascarada [numero]="c.enmascarado" [banco]="c.entidadFinanciera" />
            @if (c.estadoVerificacion === 'VERIFICADO') { <ap-chip-estado tono="ok" icono="verificado">Verificada</ap-chip-estado> }
            @else { <ap-chip-estado tono="aviso" icono="reloj">Operaciones la está verificando</ap-chip-estado> }
            @if (enEspera(c)) { <ap-alerta tono="aviso">La cuenta cambió hace poco: por seguridad, los retiros se habilitan desde el <ap-fecha [iso]="c.bloqueadoHasta!" />.</ap-alerta> }
          </section>
        } @else {
          <ap-alerta tono="info">Todavía no hay una cuenta bancaria para recibir retiros. Pedile a Operaciones que la registre.</ap-alerta>
        }
      }
    </ap-estado-de-pantalla>

    @if (!unSoloError()) {
    <section class="bloque" aria-labelledby="titulo-movimientos">
      <h2 id="titulo-movimientos">Movimientos</h2>
      <ap-estado-de-pantalla [recurso]="movimientos" [vacio]="sinItems" mensajeVacio="Todavía no hay movimientos. Cuando se libere tu primera venta, la vas a ver acá." etiquetaDeCarga="Cargando los movimientos" (reintentar)="movimientos.reload()">
        <ng-template #plantillaError let-e><ap-error-de-lectura [error]="e" (reintentar)="movimientos.reload()" /></ng-template>
        <ap-tabla-de-datos titulo="Movimientos de la billetera" [tituloVisible]="false" [columnas]="colMov" [filas]="filasMov()" [identidad]="idMov">
          <ng-template #celda let-m let-c="columna">
            @switch (c.clave) {
              @case ('creadoEn') { <ap-fecha [iso]="m.creadoEn" /> }
              @case ('tipo') { {{ concepto(m.tipo) }} }
              @case ('importe') { <ap-monto [monto]="m.importe.monto" [moneda]="m.importe.moneda" /> }
              @case ('saldoDespues') { <ap-monto [monto]="m.saldoDespues.monto" [moneda]="m.saldoDespues.moneda" /> }
            }
          </ng-template>
        </ap-tabla-de-datos>
        <ap-ver-mas texto="Ver más movimientos" [hayMas]="masMov.hayMas()" [cargando]="masMov.cargando()" [error]="masMov.error()" (pedir)="masMov.cargar()" />
      </ap-estado-de-pantalla>
    </section>

    <section class="bloque" aria-labelledby="titulo-retiros">
      <h2 id="titulo-retiros">Retiros</h2>
      <ap-estado-de-pantalla [recurso]="retiros" [vacio]="sinItems" mensajeVacio="Todavía no hiciste retiros. Cuando tengas saldo disponible, una persona con rol Administración puede retirarlo a la cuenta del negocio." etiquetaDeCarga="Cargando los retiros" (reintentar)="retiros.reload()">
        <ng-template #plantillaError let-e><ap-error-de-lectura [error]="e" (reintentar)="retiros.reload()" /></ng-template>
        <ap-tabla-de-datos titulo="Retiros del negocio" [tituloVisible]="false" [columnas]="colRet" [filas]="filasRet()" [identidad]="idRet">
          <ng-template #celda let-r let-c="columna">
            @switch (c.clave) {
              @case ('solicitadoEn') { <ap-fecha [iso]="r.solicitadoEn" /> }
              @case ('estado') { <ap-chip-estado [tono]="rotulo(r.estado).tono" [icono]="rotulo(r.estado).icono" [vivo]="r.estado === 'EN_PROCESO'">{{ rotulo(r.estado).texto }}</ap-chip-estado> }
              @case ('montoNeto') { <ap-monto [monto]="r.montoNeto.monto" [moneda]="r.montoNeto.moneda" /> }
              @default { {{ r[c.clave] }} }
            }
          </ng-template>
        </ap-tabla-de-datos>
        <ap-ver-mas texto="Ver más retiros" [hayMas]="masRet.hayMas()" [cargando]="masRet.cargando()" [error]="masRet.error()" (pedir)="masRet.cargar()" />
      </ap-estado-de-pantalla>
    </section>
    }
  `,
  styles: `
    :host { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s5); }
    .encabezado { display: flex; flex-wrap: wrap; align-items: flex-end; justify-content: space-between; gap: var(--s3); }
    .retirar { display: inline-flex; align-items: center; gap: var(--s2); min-height: var(--area-tactil); padding: 0 var(--s5); border-radius: var(--r-md); background: var(--verde-solido); color: var(--sobre-verde-solido); font: var(--t-cuerpo-fuerte); text-decoration: none; }
    .retirar:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
    .saldos { --columna-minima-saldos: 14rem; display: grid; grid-template-columns: repeat(auto-fit, minmax(min(100%, var(--columna-minima-saldos)), 1fr)); gap: var(--s4); }
    .actualizado { display: flex; flex-wrap: wrap; align-items: center; gap: var(--s2); margin: var(--s3) 0 0; font: var(--t-ayuda); color: var(--text-3); }
    .cuenta { display: flex; flex-wrap: wrap; align-items: center; gap: var(--s3); margin-top: var(--s4); padding: var(--s4); border: var(--borde-fino) solid var(--border); border-radius: var(--r-lg); background: var(--surface); }
    .cuenta ap-alerta { flex-basis: 100%; }
    .bloque { display: grid; gap: var(--s3); }
    h2 { margin: 0; font: var(--t-titulo-3); color: var(--text); }
    .cuenta h2 { flex-basis: 100%; }
  `,
})
export class VistaDeBilletera {
  private readonly url = crearUrlDelSocio('billeteras-de-socio')
  private readonly socio = inject(SocioActivo)
  readonly billetera = httpResource<Billetera>(() => this.url(''))
  readonly movimientos = httpResource<Plano<PaginaDeMovimientosDeSocio>>(() => this.url('/movimientos', { limite: LIMITE_DE_LISTA }))
  readonly retiros = httpResource<Plano<PaginaDeRetirosDeSocio>>(() => this.url('/retiros', { limite: LIMITE_DE_LISTA }))
  protected readonly puedeRetirar = computed(() => this.socio.puede('retirar'))
  /** Las tres lecturas con el mismo 403/404/501: un único estado de error, no tres apilados (R0-637 H8). */
  protected readonly unSoloError = computed(() => {
    const estados = [this.billetera, this.movimientos, this.retiros].map((r) => (r.status() === 'error' ? (r.error() as ErrorTraducido | undefined)?.estado : undefined))
    return estados[0] !== undefined && estados.every((e) => e === estados[0]) && !sirveReintentar({ estado: estados[0] })
  })
  protected readonly masMov = crearMasPorCursor<Movimiento>(this.movimientos, (cursor) => this.url('/movimientos', { limite: LIMITE_DE_LISTA, cursor }))
  protected readonly masRet = crearMasPorCursor<Retiro>(this.retiros, (cursor) => this.url('/retiros', { limite: LIMITE_DE_LISTA, cursor }))
  protected readonly filasMov = this.masMov.items
  protected readonly filasRet = this.masRet.items
  protected readonly sinItems = (p: { items: unknown[] }): boolean => p.items.length === 0
  protected readonly idMov = (m: Movimiento): string => m.movimientoId
  protected readonly idRet = (r: Retiro): string => r.ordenRetiroId
  protected readonly noEsCero = noEsCero
  protected readonly enEspera = cuentaEnEspera
  protected readonly concepto = (t: string): string => CONCEPTO[t] ?? t
  protected readonly rotulo = (e: string) => rotuloDe(ESTADO_DE_RETIRO, e)
  protected readonly colMov: Columna<Movimiento>[] = [
    { clave: 'creadoEn', titulo: 'Fecha' }, { clave: 'tipo', titulo: 'Concepto' },
    { clave: 'importe', titulo: 'Importe', numerica: true }, { clave: 'saldoDespues', titulo: 'Saldo después', numerica: true },
  ]
  protected readonly colRet: Columna<Retiro>[] = [
    { clave: 'solicitadoEn', titulo: 'Solicitado' }, { clave: 'destinoEnmascarado', titulo: 'Destino' },
    { clave: 'estado', titulo: 'Estado' }, { clave: 'montoNeto', titulo: 'Monto', numerica: true },
  ]
}
