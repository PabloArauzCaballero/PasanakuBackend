import { Routes } from '@angular/router'
import { requierePermiso } from '../../nucleo/permisos'
import { detectarModoFuentesDeSistemas, provideFuentesDeSistemas } from './dominio/proveedor-fuentes'
import { soloRolesDeSistemas } from './guardia-rol-sistemas'

/**
 * Las rutas del dominio sistemas (F8.D). **Este archivo lo posee el carril B5**; el
 * shell (`app.routes.ts`, congelado por F6) solo lo carga por `loadChildren`, ya detrás
 * de `canMatch: [requierePermiso('ver:sistemas')]` puesto en la ruta padre `sistemas`.
 *
 * Acá se agrega una SEGUNDA barrera, más estricta que un permiso suelto: `canMatch: [
 * soloRolesDeSistemas]` exige además que el `rol` de la sesión sea PLATAFORMA o
 * SEGURIDAD — nunca un rol financiero, aunque por error tuviera el permiso
 * `ver:sistemas`. Ninguna pantalla de acá carga su chunk si cualquiera de las dos
 * barreras corta (delta D-2, doble barrera de interfaz — la de servidor la simula cada
 * pantalla, ver el hueco de contrato en `docs/planes/informes/carril-B5.md`).
 *
 * `providers` en la ruta padre (H2.S2.M1): acá, y no en `app.config.ts`, es donde se
 * resuelve la fuente de las nueve pantallas — este archivo es de este carril,
 * `app.config.ts` no lo es. `provideFuentesDeSistemas` viene de
 * `dominio/proveedor-fuentes` (la versión SEGURA, la que compila `production`);
 * `fileReplacements` (`angular.json`) la cambia por `proveedor-fuentes.demo.ts` solo en
 * las configuraciones `development` y `demo`.
 */
export const rutasSistemas: Routes = [
  {
    path: '',
    canMatch: [soloRolesDeSistemas],
    providers: [...provideFuentesDeSistemas(detectarModoFuentesDeSistemas())],
    loadComponent: () => import('../../layout/sistemas/shell-sistemas').then((m) => m.ShellSistemas),
    children: [
      { path: '', pathMatch: 'full', redirectTo: 'servicios' },
      { path: 'servicios', loadComponent: () => import('./servicios/pantalla-servicios').then((m) => m.PantallaServicios), title: 'Servicios y SLO · Sistemas · AportaYa' },
      { path: 'despliegues', loadComponent: () => import('./despliegues/pantalla-despliegues').then((m) => m.PantallaDespliegues), title: 'Despliegues e interruptores · Sistemas · AportaYa' },
      { path: 'base-de-datos', loadComponent: () => import('./base-datos/pantalla-base-datos').then((m) => m.PantallaBaseDeDatos), title: 'Base de datos · Sistemas · AportaYa' },
      { path: 'respaldos', loadComponent: () => import('./respaldos/pantalla-respaldos').then((m) => m.PantallaRespaldos), title: 'Respaldos · Sistemas · AportaYa' },
      { path: 'proveedores', loadComponent: () => import('./proveedores/pantalla-proveedores').then((m) => m.PantallaProveedores), title: 'Proveedores · Sistemas · AportaYa' },
      { path: 'outbox', loadComponent: () => import('./outbox/pantalla-outbox').then((m) => m.PantallaOutbox), title: 'Outbox por servicio · Sistemas · AportaYa' },
      { path: 'mensajes-sin-procesar', loadComponent: () => import('./colas-muertas/pantalla-colas-muertas').then((m) => m.PantallaColasMuertas), title: 'Mensajes sin procesar · Sistemas · AportaYa' },
      { path: 'webhooks', loadComponent: () => import('./webhooks/pantalla-webhooks').then((m) => m.PantallaWebhooks), title: 'Webhooks · Sistemas · AportaYa' },
      { path: 'accesos', loadComponent: () => import('./accesos/pantalla-accesos').then((m) => m.PantallaAccesos), title: 'Accesos · Sistemas · AportaYa' },
      { path: 'errores', loadComponent: () => import('./errores/pantalla-errores').then((m) => m.PantallaErrores), title: 'Errores · Sistemas · AportaYa' },
      { path: 'incidentes', loadComponent: () => import('./incidentes/pantalla-incidentes').then((m) => m.PantallaIncidentes), title: 'Incidentes · Sistemas · AportaYa' },
      { path: 'usuarios-internos', loadComponent: () => import('./usuarios-internos/pantalla-usuarios-internos').then((m) => m.PantallaUsuariosInternos), title: 'Usuarios internos · Sistemas · AportaYa' },
      { path: 'cuentas-de-servicio', loadComponent: () => import('./cuentas-de-servicio/pantalla-cuentas-de-servicio').then((m) => m.PantallaCuentasDeServicio), title: 'Cuentas de servicio · Sistemas · AportaYa' },
      { path: 'usuarios-internos/:id', loadComponent: () => import('./usuarios-internos/pantalla-usuario-interno-detalle').then((m) => m.PantallaUsuarioInternoDetalle), title: 'Detalle de usuario interno · Sistemas · AportaYa' },
      { path: 'roles-internos', loadComponent: () => import('./roles-internos/pantalla-roles-internos').then((m) => m.PantallaRolesInternos), title: 'Roles internos · Sistemas · AportaYa' },
      { path: 'excepciones-de-segregacion', canMatch: [requierePermiso('SEGREGACION_EXCEPCION_APROBAR')], loadComponent: () => import('./excepciones-de-segregacion/pantalla-excepciones').then((m) => m.PantallaExcepciones), title: 'Excepciones de segregación · Sistemas · AportaYa' },
      { path: 'permisos-internos', loadComponent: () => import('./permisos-internos/pantalla-permisos-internos').then((m) => m.PantallaPermisosInternos), title: 'Permisos internos · Sistemas · AportaYa' },
      { path: 'operaciones', loadComponent: () => import('./operaciones/pantalla-operaciones').then((m) => m.PantallaOperaciones), title: 'Operaciones del sistema · Sistemas · AportaYa' },
      { path: 'operaciones/:id', loadComponent: () => import('./operaciones/pantalla-operacion-detalle').then((m) => m.PantallaOperacionDetalle), title: 'Ficha de operación · Sistemas · AportaYa' },
      { path: 'flujos', loadComponent: () => import('./flujos/pantalla-flujos').then((m) => m.PantallaFlujos), title: 'Mapa de flujos · Sistemas · AportaYa' },
      { path: 'bitacora', loadComponent: () => import('./bitacora/pantalla-bitacora').then((m) => m.PantallaBitacora), title: 'Registro del sistema · Sistemas · AportaYa' },
      { path: 'catalogos-operativos', loadComponent: () => import('./catalogos-operativos/pantalla-catalogos-operativos').then((m) => m.PantallaCatalogosOperativos), title: 'Catálogos operativos · Sistemas · AportaYa' },
      { path: 'catalogos-operativos/:codigo', loadComponent: () => import('./catalogos-operativos/pantalla-catalogo-operativo-detalle').then((m) => m.PantallaCatalogoOperativoDetalle), title: 'Ficha de catálogo operativo · Sistemas · AportaYa' },
    ],
  },
]
