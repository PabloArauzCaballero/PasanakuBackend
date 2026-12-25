import { ChangeDetectionStrategy, Component, inject } from '@angular/core'
import { Router } from '@angular/router'
import { formatearFecha } from '@aportaya/ui/fecha/fecha'
import type { Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import type { IncidenteEnLista } from 'clientes/angular/cumplimiento'
import { Sesion } from '../../../nucleo/sesion'
import { tieneAlguno, VEN_AFECTADOS } from '../compartido/acceso'
import { crearBandeja } from '../compartido/bandeja-por-cursor'
import { opcionesDe } from '../compartido/campos'
import { cargadorDeIncidentes } from '../dominio/colas-de-lectura'
import { situaciones } from '../incidentes/textos'
import { textosColas } from '../textos-colas'
import { camposDeCelda, ColaDeLectura, type Celda } from './cola-de-lectura'

const T = textosColas.incidentes
const COLUMNAS: Columna<IncidenteEnLista>[] = [
  { clave: 'codigo', titulo: T.columnas.codigo, mono: true },
  { clave: 'tipo', titulo: T.columnas.tipo },
  { clave: 'severidad', titulo: T.columnas.severidad },
  { clave: 'detectadoEn', titulo: T.columnas.detectadoEn },
  { clave: 'plazoReporte', titulo: T.columnas.plazoReporte },
  { clave: 'reportadoAlOrganismoEn', titulo: T.columnas.reportadoAlOrganismoEn },
  { clave: 'aviso', titulo: T.columnas.aviso },
  { clave: 'estado', titulo: T.columnas.estado },
]
const celda = (i: IncidenteEnLista, clave: string): Celda => {
  switch (clave) {
    case 'severidad': return textosColas.severidades[i.severidad] ?? i.severidad
    case 'detectadoEn': return formatearFecha(i.detectadoEn)
    case 'plazoReporte': return formatearFecha(i.plazoReporte)
    case 'reportadoAlOrganismoEn': return i.reportadoAlOrganismoEn ? formatearFecha(i.reportadoAlOrganismoEn) : T.sinReportar
    case 'aviso': return i.aviso ? situaciones[i.aviso].corto : ''
    case 'estado': return textosColas.estadosDeIncidente[i.estado] ?? i.estado
    default: return String(i[clave as keyof IncidenteEnLista] ?? '')
  }
}

/** CU-55 · incidentes de seguridad (`listarIncidentesDeSeguridad`), solo lectura, con sus plazos guardados y cómo va el aviso a los afectados. */
@Component({
  selector: 'ap-pantalla-de-incidentes',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ColaDeLectura],
  template: `
    <ap-cola-de-lectura [titulo]="t.titulo" [proposito]="t.proposito" icono="escudo" [tabla]="t.tabla" [vacio]="t.vacio" [columnas]="COLUMNAS" [bandeja]="bandeja" [identidad]="identidad" [celda]="celda" [alVer]="alVer" [nombreDeFila]="nombreDeFila" nombreDeRegistros="incidentes" ayudaDeBusqueda="Busca por código, tipo, severidad o estado en la página cargada: el servidor no admite búsqueda. El estado filtra en el servidor." />
  `,
})
export class PantallaDeIncidentes {
  protected readonly t = T
  protected readonly COLUMNAS = COLUMNAS
  protected readonly celda = celda
  protected readonly bandeja = crearBandeja<IncidenteEnLista>({
    cargador: cargadorDeIncidentes(),
    camposDeBusqueda: camposDeCelda(COLUMNAS, celda),
    filtros: [{ nombre: 'estados', etiqueta: 'Estado', opciones: opcionesDe(textosColas.estadosDeIncidente) }],
  })
  protected readonly identidad = (i: IncidenteEnLista) => i.incidenteId
  protected readonly nombreDeFila = (i: IncidenteEnLista) => `incidente ${i.codigo}`
  private readonly router = inject(Router)
  /** Auditoría ve la cola con el estado del aviso, pero no el detalle: el servidor le respondería 403. */
  protected readonly alVer = tieneAlguno(inject(Sesion), VEN_AFECTADOS)
    ? (i: IncidenteEnLista) => void this.router.navigate(['/cumplimiento/seguridad/incidentes', i.incidenteId])
    : undefined
}
