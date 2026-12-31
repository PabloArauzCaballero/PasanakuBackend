import { ChangeDetectionStrategy, Component, computed, inject, signal, viewChild } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import type { ColumnaExportable } from '@aportaya/ui/exportar-listado/exportar'
import { crearListado } from '@aportaya/ui/listado/crear-listado'
import { ListadoDeDatos, type CargaDeListado } from '@aportaya/ui/listado/listado'
import type { Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import { cargaDe } from '../compartido/carga'
import { CifrasDeSistemas, contar, type Cifra } from '../compartido/cifras'
import { filaDeMensaje, recursoColasMuertas, type FilaDeMensaje } from '../dominio/colas-muertas'
import { textosSistemas } from '../textos'
import { DialogoReprocesar } from './dialogo-reprocesar'
import { EnviosFallidos } from './envios-fallidos'

/** Sistemas › Mensajes sin procesar (CU-191): la bandeja de las colas muertas y su reproceso. */
@Component({
  selector: 'ap-pantalla-colas-muertas',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, CabeceraDePagina, ChipEstado, CifrasDeSistemas, DialogoReprocesar, EnviosFallidos, ListadoDeDatos],
  template: `
    <section class="pantalla">
      <ap-cabecera-de-pagina eyebrow="Sistemas" [titulo]="t.titulo" [descripcion]="t.proposito">
        <ap-boton acciones variante="fantasma" icono="recarga" [deshabilitado]="bandeja.isLoading()" (pulsado)="consultarDeNuevo()">Volver a consultar</ap-boton>
      </ap-cabecera-de-pagina>
      @if (recortada(); as cuantos) { <ap-alerta tono="aviso" titulo="Puede haber más mensajes">No se revisó toda la cola: se miran los últimos {{ cuantos }} registros de cada partición, atendidos o no, y la consulta se corta a los 10 segundos. Las cifras cuentan solo lo revisado.</ap-alerta> }
      @if (aviso(); as texto) { <p class="nota" role="status">{{ texto }}</p> }
      <ap-cifras-de-sistemas etiqueta="Resumen de la bandeja" [cifras]="cifras()" [carga]="carga()" />
      <ap-listado [exportable]="true" [titulo]="t.titulo" [columnas]="columnas" [listado]="listado" [carga]="carga()" ayudaDeBusqueda="Busca por cola, motivo o evento." [exportables]="exportables" nombreDeRegistros="mensajes" [textoVacio]="recortada() ? t.vacioRecortado : t.vacio" [explicacionVacio]="recortada() ? t.explicacionVacioRecortado : t.explicacionVacio" (reintentar)="bandeja.reload()">
        <ng-template #celda let-f let-c="columna">
          @switch (c.clave) {
            @case ('estacionado') { <ap-chip-estado [tono]="f.estacionado ? 'error' : 'aviso'">{{ f.estacionado ? 'Apartado' : 'Pendiente' }}</ap-chip-estado> }
            @case ('acciones') {
              @if (f.estacionado) { <span>Se revisa a mano</span> } @else { <ap-boton variante="secundario" tamano="sm" (pulsado)="eligiendo.set(f.topico)">Reprocesar<span class="solo-lector"> {{ f.topico }}</span></ap-boton> }
            }
            @default { {{ f[c.clave] }} }
          }
        </ng-template>
      </ap-listado>
      <ap-envios-fallidos />
      @if (eligiendo(); as topico) { <ap-dialogo-reprocesar [topico]="topico" (hecho)="listo($event)" (desactualizada)="bandeja.reload()" (cerrado)="eligiendo.set(null)" /> }
    </section>
  `,
  styles: `:host { display: block; min-width: 0; } .pantalla { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s5); min-width: 0; } .solo-lector { position: absolute; clip-path: inset(50%); overflow: hidden; white-space: nowrap; } .nota { margin: 0; color: var(--text-2); font: var(--t-cuerpo-chico); } ap-listado { grid-template-columns: minmax(0, 1fr); }`,
})
export class PantallaColasMuertas {
  constructor() {
    inject(ExplicadorDeVista).fijar(this.t.proposito)
  }

  protected readonly t = textosSistemas.colasMuertas
  protected readonly bandeja = recursoColasMuertas()
  protected readonly eligiendo = signal<string | null>(null)
  private readonly envios = viewChild.required(EnviosFallidos)

  protected consultarDeNuevo(): void {
    this.bandeja.reload()
    this.envios().recargar()
  }
  protected readonly aviso = signal<string | null>(null)
  private readonly salida = computed(() => (this.bandeja.hasValue() ? this.bandeja.value() : undefined))
  protected readonly recortada = computed(() => (this.salida()?.recortada ? this.salida()!.ultimosPorParticion : null))
  private readonly cargaHttp = cargaDe(this.bandeja)
  /** La cola no respondió: no se sabe. No es una bandeja vacía. */
  protected readonly carga = computed<CargaDeListado>(() => (this.salida()?.disponible === false ? { tipo: 'sin-fuente', mensaje: this.t.sinFuente } : this.cargaHttp()))
  private readonly filas = computed(() => this.salida()?.mensajes.map(filaDeMensaje) ?? [])
  protected readonly listado = crearListado<FilaDeMensaje>({
    filas: this.filas,
    camposDeBusqueda: ['topico', 'motivo', 'evento'],
    filtros: [{ nombre: 'cola', etiqueta: 'Cola', valor: (f) => f.topico }],
    porPagina: 20,
    valorParaOrden: (f, clave) => (clave === 'cayo' ? f.cayoIso : f[clave as keyof FilaDeMensaje]),
  })
  protected readonly cifras = computed<Cifra[]>(() => {
    const f = this.filas()
    return [
      { etiqueta: 'Pendientes', valor: contar(f, (x) => !x.estacionado), icono: 'reloj', tono: 'aviso' },
      { etiqueta: 'Apartados', valor: contar(f, (x) => x.estacionado), icono: 'alerta', tono: 'error' },
    ]
  })
  protected readonly columnas: Columna<FilaDeMensaje>[] = [
    { clave: 'topico', titulo: 'Cola', ordenable: true, mono: true },
    { clave: 'estacionado', titulo: 'Situación' },
    { clave: 'motivo', titulo: 'Por qué falló' },
    { clave: 'cayo', titulo: 'Cayó', ordenable: true },
    { clave: 'reprocesos', titulo: 'Intentos', numerica: true },
    { clave: 'evento', titulo: 'Evento', mono: true },
    { clave: 'acciones' as keyof FilaDeMensaje & string, titulo: 'Acciones', fijaDerecha: true },
  ]
  protected readonly exportables: ColumnaExportable<FilaDeMensaje>[] = [
    { clave: 'topico', titulo: 'Cola' },
    { clave: 'motivo', titulo: 'Por qué falló' },
    { clave: 'cayo', titulo: 'Cayó' },
    { clave: 'reprocesos', titulo: 'Intentos' },
    { clave: 'evento', titulo: 'Evento' },
  ]
  protected listo(r: { republicados: number; estacionados: number }): void {
    this.eligiendo.set(null)
    this.aviso.set(`Se volvieron a entregar ${r.republicados.toLocaleString('es-BO')}. Apartados por fallar demasiadas veces: ${r.estacionados.toLocaleString('es-BO')}.`)
    this.bandeja.reload()
  }
}
