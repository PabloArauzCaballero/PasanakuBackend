import { CanMatchFn, Routes } from '@angular/router'
import { requiereAlguno, VEN_AFECTADOS } from '../compartido/acceso'

/** CU-55 · a quiénes afectó (condición 137): los códigos de `consultarAvisoALosAfectados`, sin Auditoría. */
export const rutasDeIncidentes = (bandeja: CanMatchFn): Routes => [
  {
    path: 'seguridad/incidentes',
    pathMatch: 'full',
    canMatch: [bandeja],
    loadComponent: () => import('../colas/pantalla-de-incidentes').then((m) => m.PantallaDeIncidentes),
    title: 'Incidentes de seguridad · AportaYa',
  },
  {
    path: 'seguridad/incidentes/:incidenteId',
    canMatch: [requiereAlguno(...VEN_AFECTADOS)],
    loadComponent: () => import('./pantalla-de-incidente').then((m) => m.PantallaDeIncidente),
    title: 'Aviso a las personas afectadas · AportaYa',
  },
]
