import { ChangeDetectionStrategy, Component, computed, inject, input, signal, type OnInit } from '@angular/core'
import { RouterLink } from '@angular/router'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { EstadoDeError } from '@aportaya/ui/estado-de-error/estado-de-error'
import { EstadoVacio } from '@aportaya/ui/estado-vacio/estado-vacio'
import { Esqueleto } from '@aportaya/ui/esqueleto/esqueleto'
import { formatearFecha } from '@aportaya/ui/fecha/fecha'
import { Icono } from '@aportaya/ui/icono/icono'
import { SeccionClaveValor, type ClaveValor } from '@aportaya/ui/seccion-clave-valor/seccion-clave-valor'
import type { DetalleDeCribadoDePersona } from 'clientes/angular/cumplimiento'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { Sesion } from '../../../nucleo/sesion'
import { tieneAlguno } from '../compartido/acceso'
import { traducirError } from '../compartido/errores-de-cumplimiento'
import { MarcoDeCumplimiento } from '../compartido/marco'
import { accionesDeCribados } from '../dominio/cribados'
import { textosCribados } from '../textos-cribados'
import { DecidirCribado, type Acto } from './decidir-cribado'

type Carga = { tipo: 'cargando' } | { tipo: 'noExiste' } | { tipo: 'error'; error: ErrorTraducido } | { tipo: 'listo'; detalle: DetalleDeCribadoDePersona }

const T = textosCribados.detalle

/**
 * CU-06 · una coincidencia, para decidir: con quién coincide y en qué. Con qué coincide se compara al abrir; si una fuente no
 * contesta se dice «no pudimos comparar», nunca «no hay coincidencias». Lo propio y lo de quien tiene parte es «no existe».
 */
@Component({
  selector: 'ap-pantalla-de-cribado',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [MarcoDeCumplimiento, DecidirCribado, SeccionClaveValor, Alerta, Boton, ChipEstado, EstadoDeError, EstadoVacio, Esqueleto, Icono, RouterLink],
  template: `
    <a class="volver" routerLink="/cumplimiento/cribados"><ap-icono nombre="flechaIzquierda" tamano="s4" />{{ t.volver }}</a>
    <ap-marco-de-cumplimiento [titulo]="t.titulo" [proposito]="reserva" icono="persona">
      @if (recibo()) { <ap-alerta tono="ok">{{ recibo() }}</ap-alerta> }
      @let c = carga();
      @switch (c.tipo) {
        @case ('cargando') { <ap-esqueleto [lineas]="6" [etiqueta]="t.cargando" /> }
        @case ('noExiste') { <ap-estado-vacio [titulo]="t.noExiste" [explicacion]="t.noExisteDetalle" /> }
        @case ('error') { <ap-estado-de-error [titulo]="t.error" [mensaje]="c.error.mensaje" [trazaId]="c.error.trazaId" (reintentar)="cargar()" /> }
        @case ('listo') {
          @let d = c.detalle;
          <ap-seccion-clave-valor [titulo]="t.persona" [items]="datos()" />
          @if (puedeVerFicha()) { <a class="volver" [routerLink]="['/cumplimiento/participantes', d.usuarioId]">{{ t.verPersona }}</a> }
          @if (!d.cribado.documentoComparado) { <ap-alerta tono="aviso">{{ t.sinDocumento }}</ap-alerta> }
          @if (d.cribado.situacion !== 'CERRADO' && d.cribado.tipo === 'PERSONA_NATURAL') {
            <section aria-labelledby="titulo-coincide">
              <h2 id="titulo-coincide">{{ t.coincide }}</h2>
              @if (!d.coincidencias) { <ap-alerta tono="error" [titulo]="t.noSePudo">{{ t.noSePudoDetalle }}</ap-alerta> }
              @else if (d.coincidencias.length === 0) { <ap-alerta tono="aviso" [titulo]="t.yaNo">{{ t.yaNoDetalle }}</ap-alerta> }
              @else {
                <ul>
                  @for (x of d.coincidencias; track $index) {
                    <li>
                      <strong>{{ x.nombreEnLista }}</strong>
                      <ap-chip-estado [tono]="x.fuerza === 'FUERTE' ? 'error' : 'aviso'">{{ fuerzas[x.fuerza] }}</ap-chip-estado>
                      <span>{{ t.documentos[x.documento] }}</span>
                      <span>{{ t.fechas[x.fecha] }}</span>
                    </li>
                  }
                </ul>
              }
            </section>
          }
          @if (sinComparar()) { <div><ap-boton variante="primario" (pulsado)="cargar()">{{ t.volverAComparar }}</ap-boton></div> }
          @else if (d.puedeResolver) { <div><ap-boton variante="primario" (pulsado)="abrir('resolver')">{{ acciones.resolver.boton }}</ap-boton></div> }
          @else if (d.puedeLiberar) { <div><ap-boton variante="primario" (pulsado)="abrir('liberar')">{{ acciones.liberar.boton }}</ap-boton></div> }
          @else if (d.cribado.situacion !== 'CERRADO') { <p>{{ puedeDecidir() ? t.loDescartasteVos : t.soloVer }}</p> }
        }
      }
    </ap-marco-de-cumplimiento>
    @if (puedeDecidir()) { <ap-decidir-cribado [(abierto)]="decidiendo" [acto]="acto()" [cribadoId]="cribadoId()" (hecho)="alDecidir($event)" /> }
  `,
  styles: `
    .volver { display: inline-flex; align-items: center; gap: var(--s1); min-height: var(--area-tactil); color: var(--brand-texto); font: var(--t-cuerpo-chico); font-weight: 600; text-decoration: none; justify-self: start; }
    .volver:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
    section { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s3); }
    h2 { margin: 0; font: var(--t-cuerpo-fuerte); }
    ul { display: grid; gap: var(--s2); margin: 0; padding: 0; list-style: none; }
    li { display: flex; flex-wrap: wrap; align-items: center; gap: var(--s2) var(--s4); padding: var(--s3); border-radius: var(--r-md); background: var(--surface-2); }
    strong { overflow-wrap: anywhere; text-transform: capitalize; }
    li span { color: var(--text-2); font: var(--t-cuerpo-chico); }
    p { margin: 0; color: var(--text-2); }
  `,
})
export class PantallaDeCribado implements OnInit {
  private readonly servidor = accionesDeCribados()
  private readonly sesion = inject(Sesion)
  protected readonly t = T
  protected readonly reserva = textosCribados.reserva
  protected readonly fuerzas = textosCribados.fuerzas
  protected readonly acciones = textosCribados.acciones

  readonly cribadoId = input.required<string>()
  protected readonly carga = signal<Carga>({ tipo: 'cargando' })
  protected readonly acto = signal<Acto>('resolver')
  protected readonly decidiendo = signal(false)
  protected readonly recibo = signal<string | null>(null)
  protected readonly puedeDecidir = computed(() => tieneAlguno(this.sesion, ['CRIBADO_RESOLVER']))
  protected readonly puedeVerFicha = computed(() => tieneAlguno(this.sesion, ['PARTICIPANTES_LEER']))

  /** Abierto y sin saber con quién coincide: se vuelve a comparar antes de ofrecer una decisión. */
  protected readonly sinComparar = computed(() => {
    const c = this.carga()
    return c.tipo === 'listo' && c.detalle.cribado.tipo === 'PERSONA_NATURAL' && c.detalle.cribado.situacion !== 'CERRADO' && !c.detalle.coincidencias
  })

  protected readonly datos = computed<ClaveValor[]>(() => {
    const c = this.carga()
    if (c.tipo !== 'listo') return []
    const d = c.detalle
    const filas: ClaveValor[] = [
      { etiqueta: T.nombre, valor: d.nombre ?? T.nombreSinDato },
      { etiqueta: T.identificador, valor: d.usuarioId, mono: true },
      { etiqueta: textosCribados.columnas.tipo, valor: textosCribados.tipos[d.cribado.tipo] ?? d.cribado.tipo },
      { etiqueta: textosCribados.columnas.creadoEn, valor: formatearFecha(d.cribado.creadoEn) },
      { etiqueta: textosCribados.columnas.resultado, valor: textosCribados.resultados[d.cribado.resultado] ?? d.cribado.resultado },
      { etiqueta: textosCribados.columnas.frenada, valor: d.cribado.frenada ? textosCribados.frenada : textosCribados.sinFreno },
      { etiqueta: T.listas, valor: d.versionesListas },
    ]
    if (d.resueltoEn) filas.push({ etiqueta: T.decidida, valor: formatearFecha(d.resueltoEn) })
    if (d.fundamento) filas.push({ etiqueta: T.fundamento, valor: d.fundamento, texto: true })
    return filas
  })

  ngOnInit(): void {
    void this.cargar()
  }

  protected abrir(acto: Acto): void {
    this.acto.set(acto)
    this.decidiendo.set(true)
  }

  protected alDecidir(recibo: string): void {
    this.recibo.set(recibo)
    void this.cargar()
  }

  protected async cargar(): Promise<void> {
    this.carga.set({ tipo: 'cargando' })
    try {
      this.carga.set({ tipo: 'listo', detalle: await this.servidor.ver(this.cribadoId()) })
    } catch (e) {
      const error = traducirError(e)
      this.carga.set(error.estado === 404 ? { tipo: 'noExiste' } : { tipo: 'error', error })
    }
  }
}
