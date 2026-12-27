import { ChangeDetectionStrategy, Component, computed, inject, signal, viewChild } from '@angular/core'
import { Boton } from '@aportaya/ui/boton/boton'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { CampoBusqueda } from '@aportaya/ui/campo-busqueda/campo-busqueda'
import { Casilla } from '@aportaya/ui/casilla/casilla'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { EstadoDePantalla } from '@aportaya/ui/estado-de-pantalla/estado-de-pantalla'
import { EstadoVacio } from '@aportaya/ui/estado-vacio/estado-vacio'
import { formatearFecha } from '@aportaya/ui/fecha/fecha'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import { DialogoDeFreno } from './dialogo-de-freno'
import { ESTADOS, textosDeVotaciones, TIPOS, votosDe } from './textos'
import { TEXTO_MAXIMO, TEXTO_MINIMO, votacionesDe, type Busqueda, type Votacion } from '../dominio/cu63-votaciones'

/**
 * CU-63 — **Las votaciones de un grupo, para detener una con problemas.** Exige `VOTACION_FRENAR` (Soporte y Riesgos). La
 * búsqueda vive en memoria: el nombre de un grupo puede llevar el de una persona (regla 90.2.2).
 */
@Component({
  selector: 'ap-pantalla-de-votaciones',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Boton, CabeceraDePagina, CampoBusqueda, Casilla, ChipEstado, DialogoDeFreno, EstadoDePantalla, EstadoVacio],
  templateUrl: './pantalla-de-votaciones.html',
  styleUrl: './pantalla-de-votaciones.css',
})
export class PantallaDeVotaciones {
  protected readonly t = textosDeVotaciones
  protected readonly texto = signal('')
  protected readonly todas = signal(false)
  protected readonly corta = signal(false)
  protected readonly aviso = signal('')
  protected readonly busqueda = signal<Busqueda | null>(null)
  protected readonly votaciones = votacionesDe(this.busqueda)
  private readonly dialogo = viewChild.required(DialogoDeFreno)
  protected readonly filas = computed<Votacion[]>(() => (this.votaciones.hasValue() ? this.votaciones.value() : []))
  protected readonly conTerminadas = computed(() => this.busqueda()?.soloAbiertas === false)
  protected readonly esVacio = (v: Votacion[]): boolean => !v?.length

  constructor() {
    inject(ExplicadorDeVista).fijar(textosDeVotaciones.proposito)
  }

  protected buscar(e: Event): void {
    e.preventDefault()
    this.aviso.set('')
    const texto = this.texto().trim().slice(0, TEXTO_MAXIMO)
    this.corta.set(texto.length < TEXTO_MINIMO)
    if (this.corta()) return
    const antes = this.busqueda()
    if (antes?.texto === texto && antes.soloAbiertas === !this.todas()) this.votaciones.reload()
    else this.busqueda.set({ texto, soloAbiertas: !this.todas() })
  }

  protected conLasTerminadas(si: boolean): void {
    this.todas.set(si)
    this.busqueda.update((b) => b && { ...b, soloAbiertas: !si })
  }

  protected detener(v: Votacion): void {
    this.aviso.set('')
    this.dialogo().abrir(v)
  }

  protected detenida(): void {
    this.aviso.set(this.t.hecho)
    this.votaciones.reload()
  }

  protected readonly tipo = (v: Votacion): string => TIPOS[v.tipo]
  protected readonly estado = (v: Votacion) => ESTADOS[v.estado]
  protected readonly votos = votosDe
  protected readonly fecha = (iso: string): string => formatearFecha(iso)
}
