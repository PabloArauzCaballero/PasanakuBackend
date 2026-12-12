import { ChangeDetectionStrategy, Component, computed, inject, resource } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { crearListado } from '@aportaya/ui/listado/crear-listado'
import { ListadoDeDatos } from '@aportaya/ui/listado/listado'
import type { Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import { cargaDe, filasDe } from '../compartido/carga'
import { CifrasDeSistemas, contar, type Cifra } from '../compartido/cifras'
import { PUERTO_DESPLIEGUES, type Despliegue, type DespliguesEInterruptores } from '../dominio/puertos'
import { textosSistemas } from '../textos'
import { HistorialDeDespliegues } from './historial-de-despliegues'

const ESTADO: Record<Despliegue['estado'], string> = { exitoso: 'Exitoso', 'en curso': 'En curso', revertido: 'Revertido', fallido: 'Fallido', cancelado: 'Cancelado' }
const TONO: Record<Despliegue['estado'], 'ok' | 'error' | 'aviso' | 'info'> = { exitoso: 'ok', fallido: 'error', revertido: 'error', cancelado: 'aviso', 'en curso': 'info' }

/** L6 · what this screen says now that the switches are gone; the shared texts still describe the old mock-up. */
const PROPOSITO = 'Ver qué se desplegó, cuándo y cómo salió, por servicio y por día.'
const SIN_INTERRUPTORES =
  'Los interruptores no están disponibles: no existe todavía un registro de interruptores en el servidor. La maqueta anterior simulaba el cambio en el navegador y se retiró para no mostrar algo que no pasa.'

/**
 * L6 · Sistemas › Despliegues: the real deployments registered by auditoria, a Grafana-like history (timeline plus
 * bars per service and day) and the list. The switches were a browser-only mock-up (they never reached the server):
 * they are removed and the screen says they are not available, without simulating anything.
 */
@Component({
  selector: 'ap-pantalla-despliegues',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, CabeceraDePagina, ChipEstado, CifrasDeSistemas, HistorialDeDespliegues, ListadoDeDatos],
  template: `
    <section class="pantalla">
      <ap-cabecera-de-pagina eyebrow="Sistemas" titulo="Despliegues" [descripcion]="proposito">
        @if (carga().tipo !== 'sin-fuente') { <ap-boton acciones variante="fantasma" icono="recarga" [deshabilitado]="despliegues.isLoading()" (pulsado)="despliegues.reload()">Actualizar</ap-boton> }
      </ap-cabecera-de-pagina>
      <ap-cifras-de-sistemas etiqueta="Resumen de despliegues" [cifras]="cifras()" [carga]="carga()" />
      @if (despliegues.hasValue()) {
        <ap-historial-de-despliegues [despliegues]="filas()" [ventana]="despliegues.value()?.ventana" />
      }
      <ap-listado [exportable]="true" titulo="Despliegues" [columnas]="columnas" [listado]="listado" [carga]="carga()" ayudaDeBusqueda="Busca por servicio, versión, quién desplegó o estado." nombreDeRegistros="despliegues" [textoVacio]="t.vacio" explicacionVacio="El autodespliegue registra cada servicio que despliega; cuando corra el próximo, aparece acá con su resultado." (reintentar)="despliegues.reload()">
        <ng-template #celda let-f let-c="columna">
          @if (c.clave === 'estado') { <ap-chip-estado [tono]="tonoDe(f)">{{ estadoDe(f) }}</ap-chip-estado> } @else { {{ f[c.clave] }} }
        </ng-template>
      </ap-listado>
      <ap-alerta tono="info" titulo="Interruptores">{{ sinInterruptores }}</ap-alerta>
    </section>
  `,
  styles: `
    :host { display: block; min-width: 0; }
    .pantalla { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s5); min-width: 0; }
    /* ap-listado deja sus pistas en «auto»: sin esto la tabla ensancha la página en vez de desplazarse en su marco. */ ap-listado { grid-template-columns: minmax(0, 1fr); }
  `,
})
export class PantallaDespliegues {
  constructor() {
    inject(ExplicadorDeVista).fijar(PROPOSITO)
  }

  protected readonly t = textosSistemas.despliegues
  protected readonly proposito = PROPOSITO
  protected readonly sinInterruptores = SIN_INTERRUPTORES
  private readonly puerto = inject(PUERTO_DESPLIEGUES)
  protected readonly despliegues = resource({ loader: () => this.puerto.obtener() })
  protected readonly carga = cargaDe(this.despliegues)
  protected readonly filas = filasDe<Despliegue, DespliguesEInterruptores>(this.despliegues, (d) => d.despliegues)
  protected readonly listado = crearListado<Despliegue>({
    filas: this.filas,
    camposDeBusqueda: ['servicio', 'version', 'desplegadoPor', (d) => ESTADO[d.estado], 'desplegadoEl'],
    filtros: [
      { nombre: 'servicio', etiqueta: 'Servicio', valor: (d) => d.servicio },
      { nombre: 'estado', etiqueta: 'Estado', valor: (d) => d.estado, texto: (v) => ESTADO[v as Despliegue['estado']] ?? v },
    ],
    porPagina: 10,
    // «12 dic 2026» ordenado como texto no respeta el calendario: se ordena por el instante cuando lo hay.
    valorParaOrden: (d, clave) => (clave === 'desplegadoEl' ? (d.terminadoIso ?? d.desplegadoEl) : d[clave as keyof Despliegue]),
  })
  protected readonly columnas: Columna<Despliegue>[] = [
    { clave: 'servicio', titulo: 'Servicio', ordenable: true },
    { clave: 'version', titulo: 'Versión', mono: true },
    { clave: 'desplegadoEl', titulo: 'Terminó el', ordenable: true },
    { clave: 'desplegadoPor', titulo: 'Por', ordenable: true },
    { clave: 'estado', titulo: 'Resultado', ordenable: true },
  ]
  protected readonly cifras = computed<Cifra[]>(() => {
    const f = this.filas()
    return [
      { etiqueta: 'Despliegues', valor: contar(f), icono: 'paquete' },
      { etiqueta: 'Exitosos', valor: contar(f, (d) => d.estado === 'exitoso'), icono: 'verificado', tono: 'ok' },
      { etiqueta: 'Fallidos o revertidos', valor: contar(f, (d) => d.estado === 'fallido' || d.estado === 'revertido'), icono: 'alerta', tono: 'error' },
      { etiqueta: 'Servicios', valor: String(new Set(f.map((d) => d.servicio)).size), icono: 'servidor' },
    ]
  })

  protected estadoDe(d: Despliegue): string {
    return ESTADO[d.estado]
  }

  protected tonoDe(d: Despliegue): 'ok' | 'error' | 'aviso' | 'info' {
    return TONO[d.estado]
  }
}
