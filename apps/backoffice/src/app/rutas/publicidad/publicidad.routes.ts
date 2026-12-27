import { inject } from '@angular/core'
import { type CanMatchFn, Router, Routes } from '@angular/router'
import { aterrizaje, requierePermiso } from '../../nucleo/permisos'
import { Sesion } from '../../nucleo/sesion'

/** Alcanza con uno: los mismos permisos alternativos que acepta el servidor en esas operaciones. */
const requiereAlguno =
  (...permisos: string[]): CanMatchFn =>
  () => {
    const sesion = inject(Sesion)
    return permisos.some((x) => sesion.puede(x)) || inject(Router).parseUrl('/tablero')
  }

/**
 * Las rutas del dominio publicidad. **Este archivo lo posee el carril B4** (CU-110–114);
 * el shell solo lo carga por `loadChildren` (`app.routes.ts`, sin tocar).
 *
 * Segregación de funciones en campañas (gate del carril, mismo patrón que
 * desembolsos/compras del resto del backoffice): `campanas` (gestión, crear y seguir) la abren
 * `PUBLICIDAD_ANUNCIANTES`, `PUBLICIDAD_ADMINISTRAR` y quien aprueba; `campanas/:campanaId/aprobacion` (aprobar/rechazar) exige
 * `PUBLICIDAD_APROBAR_CAMPANA`. El `canMatch` decide **antes** de montar el componente
 * — quien no tiene el permiso de aprobar nunca ve ni carga el panel de aprobación.
 */
export const rutasPublicidad: Routes = [
  // Quien solo modera no puede abrir Anunciantes: la raíz aterriza en la primera pestaña que la sesión puede abrir.
  { path: '', pathMatch: 'full', redirectTo: aterrizaje('publicidad', 'anunciantes') },
  {
    path: 'anunciantes',
    canMatch: [requiereAlguno('PUBLICIDAD_ANUNCIANTES', 'PUBLICIDAD_ADMINISTRAR')],
    loadComponent: () => import('./anunciantes/pantalla-de-anunciantes').then((m) => m.PantallaDeAnunciantes),
    title: 'Anunciantes · AportaYa',
  },
  {
    path: 'campanas',
    canMatch: [requiereAlguno('PUBLICIDAD_ANUNCIANTES', 'PUBLICIDAD_APROBAR_CAMPANA', 'PUBLICIDAD_ADMINISTRAR')],
    loadComponent: () => import('./campanas/pantalla-de-campanas').then((m) => m.PantallaDeCampanas),
    title: 'Campañas · AportaYa',
  },
  {
    path: 'campanas/:campanaId/aprobacion',
    canMatch: [requierePermiso('PUBLICIDAD_APROBAR_CAMPANA')],
    loadComponent: () => import('./campanas/panel-de-aprobacion').then((m) => m.PanelDeAprobacionDeCampana),
    title: 'Aprobar campaña · AportaYa',
  },
  // CU-183 (ADR-087): anuncios en palabras. «nuevo» va antes que la ficha, o se leería como un identificador.
  {
    path: 'anuncios',
    canMatch: [requiereAlguno('PUBLICIDAD_ANUNCIANTES', 'PUBLICIDAD_APROBAR_CAMPANA', 'PUBLICIDAD_ADMINISTRAR')],
    loadComponent: () => import('./anuncios/pantalla-de-anuncios').then((m) => m.PantallaDeAnuncios),
    title: 'Anuncios · AportaYa',
  },
  {
    path: 'anuncios/nuevo',
    canMatch: [requiereAlguno('PUBLICIDAD_ANUNCIANTES', 'PUBLICIDAD_ADMINISTRAR')],
    loadComponent: () => import('./anuncios/editor-de-anuncio').then((m) => m.EditorDeAnuncio),
    title: 'Armar un anuncio · AportaYa',
  },
  {
    path: 'anuncios/:anuncioId',
    canMatch: [requiereAlguno('PUBLICIDAD_ANUNCIANTES', 'PUBLICIDAD_APROBAR_CAMPANA', 'PUBLICIDAD_ADMINISTRAR')],
    loadComponent: () => import('./anuncios/ficha-de-anuncio').then((m) => m.FichaDeAnuncio),
    title: 'Anuncio · AportaYa',
  },
  {
    path: 'moderacion',
    canMatch: [requierePermiso('PUBLICIDAD_MODERAR')],
    loadComponent: () => import('./moderacion/cola-de-moderacion').then((m) => m.ColaDeModeracion),
    title: 'Moderación de piezas creativas · AportaYa',
  },
  // MKT Ola 3 · H3.S5.M2 (CU-158): las denuncias de mensajes del chat. Listar y resolver exigen CONVERSACIONES_MODERAR en el servidor.
  {
    path: 'chat',
    canMatch: [requierePermiso('CONVERSACIONES_MODERAR')],
    loadComponent: () => import('./chat/pantalla-de-denuncias-del-chat').then((m) => m.PantallaDeDenunciasDelChat),
    title: 'Denuncias del chat · AportaYa',
  },
  {
    path: 'desempeno',
    canMatch: [requiereAlguno('PUBLICIDAD_ANUNCIANTES', 'PUBLICIDAD_ADMINISTRAR')],
    loadComponent: () => import('./desempeno/pantalla-de-desempeno').then((m) => m.PantallaDeDesempeno),
    title: 'Desempeño publicitario · AportaYa',
  },
  // MKT Ola 2 · L3 (CU-143/144/145): el alta del socio. Las tres exigen PUBLICIDAD_ANUNCIANTES; aprobar lo vuelve a
  // exigir el servidor y además impide que apruebe quien abrió el expediente (AP-CU143-06).
  {
    path: 'socios',
    canMatch: [requierePermiso('PUBLICIDAD_ANUNCIANTES')],
    loadComponent: () => import('./socios/bandeja-de-socios').then((m) => m.BandejaDeSocios),
    title: 'Socios comerciales · AportaYa',
  },
  // E7 (CU-143, CU-175): van ANTES de `:socioId`, que si no se las lleva.
  {
    path: 'socios/nuevo',
    canMatch: [requierePermiso('PUBLICIDAD_ANUNCIANTES')],
    loadComponent: () => import('./socios/alta-de-socio').then((m) => m.AltaDeSocio),
    title: 'Nuevo socio comercial · AportaYa',
  },
  {
    path: 'socios/paquetes',
    canMatch: [requierePermiso('PUBLICIDAD_ANUNCIANTES')],
    loadComponent: () => import('./socios/pantalla-de-paquetes').then((m) => m.PantallaDePaquetes),
    title: 'Paquetes de socios · AportaYa',
  },
  {
    path: 'socios/:socioId',
    canMatch: [requierePermiso('PUBLICIDAD_ANUNCIANTES')],
    loadComponent: () => import('./socios/ficha-de-socio').then((m) => m.FichaDeSocio),
    title: 'Expediente del socio · AportaYa',
  },
  {
    path: 'socios/:socioId/importacion',
    canMatch: [requierePermiso('PUBLICIDAD_ANUNCIANTES')],
    loadComponent: () => import('./socios/pantalla-de-importacion').then((m) => m.PantallaDeImportacion),
    title: 'Importar catálogo · AportaYa',
  },
  // E8 (CU-180 a CU-182): los avisos comerciales al teléfono. Escribe quien gestiona; aprueba otra persona, desde la ficha.
  {
    path: 'avisos',
    canMatch: [requiereAlguno('PUSH_CAMPANA_GESTIONAR', 'PUSH_CAMPANA_APROBAR')],
    loadComponent: () => import('./avisos/pantalla-de-avisos').then((m) => m.PantallaDeAvisos),
    title: 'Avisos al teléfono · AportaYa',
  },
  {
    path: 'avisos/nuevo',
    canMatch: [requierePermiso('PUSH_CAMPANA_GESTIONAR')],
    loadComponent: () => import('./avisos/editor-de-aviso').then((m) => m.EditorDeAviso),
    title: 'Escribir un aviso · AportaYa',
  },
  {
    path: 'avisos/:avisoId/corregir',
    canMatch: [requierePermiso('PUSH_CAMPANA_GESTIONAR')],
    loadComponent: () => import('./avisos/editor-de-aviso').then((m) => m.EditorDeAviso),
    title: 'Corregir un aviso · AportaYa',
  },
  {
    path: 'avisos/:avisoId',
    canMatch: [requiereAlguno('PUSH_CAMPANA_GESTIONAR', 'PUSH_CAMPANA_APROBAR')],
    loadComponent: () => import('./avisos/ficha-de-aviso').then((m) => m.FichaDeAviso),
    title: 'Aviso al teléfono · AportaYa',
  },
  {
    path: 'liquidacion',
    canMatch: [requierePermiso('PUBLICIDAD_ANUNCIANTES')],
    loadComponent: () => import('./liquidacion/pantalla-de-liquidacion').then((m) => m.PantallaDeLiquidacion),
    title: 'Liquidación y facturación · AportaYa',
  },
  {
    path: 'facturas',
    canMatch: [requierePermiso('PUBLICIDAD_LIQUIDAR')],
    loadComponent: () => import('./facturas/pantalla-de-facturas').then((m) => m.PantallaDeFacturas),
    title: 'Facturas de publicidad · AportaYa',
  },
]
