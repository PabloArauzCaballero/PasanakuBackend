import type { Routes } from '@angular/router'
import { conSesion, paraRol, sinSesion } from './nucleo/guardas'

const T = (titulo: string) => `${titulo} · Portal del socio · AportaYa`

/** Cada vista es lazy y lleva su guarda de rol (que ordena la navegación; la autorización la hace el servidor). */
export const routes: Routes = [
  { path: 'ingreso', title: T('Ingresar'), canMatch: [sinSesion], loadComponent: () => import('./rutas/acceso/pantalla-de-ingreso').then((m) => m.PantallaDeIngreso) },
  { path: 'invitacion', title: T('Invitación'), loadComponent: () => import('./rutas/acceso/pantalla-de-invitacion').then((m) => m.PantallaDeInvitacion) },
  // El correo de invitación de identidad puede traer la ruta del backoffice (`/acceso/invitacion#token=…`): la misma pantalla,
  // sin redirigir, para que el token del fragmento no se pierda.
  { path: 'acceso/invitacion', title: T('Invitación'), loadComponent: () => import('./rutas/acceso/pantalla-de-invitacion').then((m) => m.PantallaDeInvitacion) },
  {
    path: '',
    canMatch: [conSesion],
    loadComponent: () => import('./layout/shell').then((m) => m.Shell),
    children: [
      { path: '', pathMatch: 'full', redirectTo: 'analitica' },
      { path: 'analitica', title: T('Analítica y sentimiento'), canMatch: [paraRol('analitica')], loadComponent: () => import('./rutas/analitica/vista-de-analitica').then((m) => m.VistaDeAnalitica) },
      { path: 'productos', title: T('Productos'), canMatch: [paraRol('productos')], loadComponent: () => import('./rutas/productos/vista-de-productos').then((m) => m.VistaDeProductos) },
      { path: 'importar', title: T('Importar catálogo'), canMatch: [paraRol('importar')], loadComponent: () => import('./rutas/importar/vista-de-importacion').then((m) => m.VistaDeImportacion) },
      { path: 'ventas', title: T('Ventas'), canMatch: [paraRol('ventas')], loadComponent: () => import('./rutas/ventas/vista-de-ventas').then((m) => m.VistaDeVentas) },
      { path: 'billetera', title: T('Billetera'), canMatch: [paraRol('billetera')], loadComponent: () => import('./rutas/billetera/vista-de-billetera').then((m) => m.VistaDeBilletera) },
      { path: 'retirar', title: T('Retirar'), canMatch: [paraRol('retirar')], loadComponent: () => import('./rutas/retirar/vista-de-retiro').then((m) => m.VistaDeRetiro) },
      { path: 'resenas', title: T('Reseñas'), canMatch: [paraRol('resenas')], loadComponent: () => import('./rutas/resenas/vista-de-resenas').then((m) => m.VistaDeResenas) },
      { path: 'sugerencias', title: T('Sugerencias'), canMatch: [paraRol('sugerencias')], loadComponent: () => import('./rutas/sugerencias/vista-de-sugerencias').then((m) => m.VistaDeSugerencias) },
      { path: 'chats', title: T('Chats con clientes'), canMatch: [paraRol('chats')], loadComponent: () => import('./rutas/chats/vista-de-chats').then((m) => m.VistaDeChats) },
      { path: 'perfil', title: T('Perfil del negocio'), canMatch: [paraRol('perfil')], loadComponent: () => import('./rutas/perfil/vista-de-perfil').then((m) => m.VistaDePerfil) },
      { path: 'sucursales', title: T('Sucursales'), canMatch: [paraRol('sucursales')], loadComponent: () => import('./rutas/sucursales/vista-de-sucursales').then((m) => m.VistaDeSucursales) },
      { path: 'usuarios', title: T('Usuarios'), canMatch: [paraRol('usuarios')], loadComponent: () => import('./rutas/usuarios/vista-de-usuarios').then((m) => m.VistaDeUsuarios) },
      { path: 'sin-acceso', title: T('Sin acceso'), loadComponent: () => import('./layout/sin-acceso').then((m) => m.SinAcceso) },
    ],
  },
  { path: '**', redirectTo: '' },
]
