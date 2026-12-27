import { Routes } from '@angular/router'
import { ShellFinanciero } from './layout/shell-financiero'
import { requiereAlguno, requierePermiso, requiereSesion } from './nucleo/permisos'
import { PERMISOS_DE_TABLERO } from './rutas/tablero/propios/permisos-de-tablero'
import { AREAS_PROPIAS, PERMISO_DE_TODOS_LOS_TABLEROS } from './rutas/tablero/dominio/areas-propias'
import { requiereAutenticador } from './rutas/ingreso/autenticador/requiere-autenticador'
import { requiereCorreoConfirmado } from './rutas/ingreso/correo/requiere-correo'

/**
 * **El enchufe por dominio.** Lo escribe el shell (F6) UNA vez y se congela: cada
 * carril de pantallas llena el `<dominio>.routes.ts` de su directorio y este archivo no
 * cambia. La prueba `enchufe-de-rutas.spec.ts` lo verifica agregando una ruta.
 *
 * Todo cuelga de `ShellFinanciero` (menú + cabecera). `sistemas` reutiliza el mismo
 * shell hasta que `B5` (F8.D) dibuje `layout/sistemas/` — ese directorio ya existe,
 * vacío, y cambiarlo no toca este archivo.
 */
export const routes: Routes = [
  // L2 · With a session but without a confirmed TOTP: outside the shell, nothing else is reachable until it is confirmed.
  {
    path: 'ingreso/autenticador',
    loadComponent: () => import('./rutas/ingreso/autenticador/pantalla-de-autenticador-obligatorio').then((m) => m.PantallaDeAutenticadorObligatorio),
    title: 'Activá tu autenticador · AportaYa',
  },
  // CU-194 · Con autenticador pero sin haber confirmado nunca el correo: se le pide antes de entrar, y si el correo falla puede seguir.
  {
    path: 'ingreso/correo',
    loadComponent: () => import('./rutas/ingreso/correo/pantalla-de-mi-correo').then((m) => m.PantallaDeMiCorreo),
    title: 'Confirmá tu correo · AportaYa',
  },
  // CU-04 · Fuera del shell: sin sesión no hay menú que mostrar.
  {
    path: 'ingreso',
    loadComponent: () => import('./rutas/ingreso/pantalla-de-ingreso').then((m) => m.PantallaDeIngreso),
    title: 'Ingresar · AportaYa',
  },
  // GU-C · Acceso sin sesión: la invitación del operador (el token va en el fragmento) y «No puedo entrar». Las de con sesión: `acceso.routes.ts`.
  {
    path: 'acceso/invitacion',
    loadComponent: () => import('./rutas/acceso/invitacion/pantalla-de-invitacion').then((m) => m.PantallaDeInvitacion),
    title: 'Tu invitación · AportaYa',
  },
  {
    path: 'acceso/recuperar',
    loadComponent: () => import('./rutas/acceso/recuperar/pantalla-de-recuperar').then((m) => m.PantallaDeRecuperar),
    title: 'No puedo entrar · AportaYa',
  },
  // H3 (PR11-Sesion) · Restauración de sesión al arrancar o al reintentar tras un ERROR.
  {
    path: 'arranque',
    loadComponent: () => import('./nucleo/restaurando-sesion').then((m) => m.RestaurandoSesion),
    title: 'Restaurando sesión · AportaYa',
  },
  {
    path: '',
    component: ShellFinanciero,
    canMatch: [requiereSesion(), requiereCorreoConfirmado(requiereAutenticador())],
    children: [
      { path: '', pathMatch: 'full', redirectTo: 'tablero' },
      { path: 'tablero', loadComponent: () => import('./rutas/tablero/tablero').then((m) => m.Tablero), title: 'Tablero · AportaYa' },
      {
        // Tableros por rol (CU-98): la guardia oculta, el servidor filtra las familias por el mismo permiso.
        path: 'tablero/financiero',
        canMatch: [requierePermiso('TABLERO_FINANCIERO_VER')],
        loadComponent: () => import('./rutas/tablero/tablero-por-rol').then((m) => m.TableroPorRol),
        data: { tipo: 'financiero' },
        title: 'Tablero financiero · AportaYa',
      },
      // Los tableros de las demás áreas: una sola pantalla, con los indicadores que el servidor diga.
      ...Object.entries(AREAS_PROPIAS).map(([area, a]) => ({
        path: `tablero/${area}`,
        canMatch: [requiereAlguno(a.permiso, PERMISO_DE_TODOS_LOS_TABLEROS)],
        loadComponent: () => import('./rutas/tablero/tablero-de-area').then((m) => m.TableroDeArea),
        data: { area },
        title: `${a.titulo} · AportaYa`,
      })),
      {
        // CU-98 · metas y umbrales propios; qué indicadores ve cada uno y quién propone o aprueba lo decide el servidor.
        path: 'tablero/metas',
        canMatch: [requiereAlguno(...PERMISOS_DE_TABLERO)],
        loadComponent: () => import('./rutas/tablero/metas/metas-y-avisos').then((m) => m.MetasYAvisos),
        title: 'Metas y avisos · AportaYa',
      },
      // CU-240 · los tableros que arma cada persona. `nuevo` va antes que `:id`.
      {
        path: 'tablero/mios',
        canMatch: [requiereAlguno(...PERMISOS_DE_TABLERO)],
        children: [
          { path: '', pathMatch: 'full', loadComponent: () => import('./rutas/tablero/propios/mis-tableros').then((m) => m.MisTableros), title: 'Mis tableros · AportaYa' },
          { path: 'nuevo', loadComponent: () => import('./rutas/tablero/propios/armador').then((m) => m.Armador), title: 'Armar un tablero · AportaYa' },
          { path: ':id/editar', loadComponent: () => import('./rutas/tablero/propios/armador').then((m) => m.Armador), title: 'Cambiar el tablero · AportaYa' },
          { path: ':id', loadComponent: () => import('./rutas/tablero/propios/ver-tablero').then((m) => m.VerTablero), title: 'Tablero propio · AportaYa' },
        ],
      },
      {
        // Tablero de sistemas: NO bajo /sistemas, cuya guardia exige roles PLATAFORMA/SEGURIDAD que no existen en el
        // catálogo (hallazgo H0-05 del trabajo tableros-por-rol); se protege por su permiso, como los otros dos.
        path: 'tablero/sistemas',
        canMatch: [requierePermiso('TABLERO_SISTEMAS_VER')],
        loadComponent: () => import('./rutas/tablero/tablero-por-rol').then((m) => m.TableroPorRol),
        data: { tipo: 'sistemas' },
        title: 'Tablero de sistemas · AportaYa',
      },
      {
        // Catálogo de datos (H7): estructura y narrativa de cada tabla; el servidor lo sirve con el mismo permiso (D14).
        path: 'tablero/catalogo-de-datos',
        canMatch: [requierePermiso('TABLERO_SISTEMAS_VER')],
        loadComponent: () => import('./rutas/tablero/catalogo/pantalla-catalogo').then((m) => m.PantallaCatalogo),
        title: 'Catálogo de datos · AportaYa',
      },
      {
        // CU-130: la edición de la ficha de gobierno en su propia página; el permiso de edición lo exige el servidor también.
        path: 'tablero/catalogo-de-datos/:esquema/:tabla/ficha',
        canMatch: [requierePermiso('CATALOGO_DATOS_EDITAR')],
        loadComponent: () => import('./rutas/tablero/catalogo/pantalla-de-ficha-de-gobierno').then((m) => m.PantallaDeFichaDeGobierno),
        title: 'Configurar tabla · AportaYa',
      },
      {
        // La ficha va por esquema y tabla: la infraestructura de mensajería repite nombres en cada esquema.
        path: 'tablero/catalogo-de-datos/:esquema/:tabla',
        canMatch: [requierePermiso('TABLERO_SISTEMAS_VER')],
        loadComponent: () => import('./rutas/tablero/catalogo/ficha-de-tabla').then((m) => m.FichaDeTabla),
        title: 'Ficha de tabla · AportaYa',
      },
      {
        // Un enlace viejo (`/catalogo-de-datos/pago`) no sabe el esquema: lleva a la lista buscando ese nombre.
        path: 'tablero/catalogo-de-datos/:tabla',
        redirectTo: ({ params }) => `/tablero/catalogo-de-datos?q=${encodeURIComponent(params['tabla'] ?? '')}`,
      },
      {
        path: 'tablero/comercial',
        canMatch: [requierePermiso('TABLERO_COMERCIAL_VER')],
        loadComponent: () => import('./rutas/tablero/tablero-por-rol').then((m) => m.TableroPorRol),
        data: { tipo: 'comercial' },
        title: 'Tablero comercial · AportaYa',
      },
      {
        path: 'operacion',
        canMatch: [requierePermiso('ver:operacion')],
        loadChildren: () => import('./rutas/operacion/operacion.routes').then((m) => m.rutasOperacion),
      },
      {
        // CU-161 (ADR-075): los tickets que las personas abren desde la app.
        path: 'soporte',
        // CU-162: quien confirma un reclamo entra por el enlace a la ficha, sin atender tickets.
        canMatch: [requiereAlguno('ver:soporte', 'RECLAMO_DE_ENTREGA_CONFIRMAR')],
        loadChildren: () => import('./rutas/soporte/soporte.routes').then((m) => m.rutasSoporte),
      },
      {
        path: 'cumplimiento',
        canMatch: [requierePermiso('ver:cumplimiento')],
        loadChildren: () => import('./rutas/cumplimiento/cumplimiento.routes').then((m) => m.rutasCumplimiento),
      },
      {
        path: 'admisiones',
        canMatch: [requierePermiso('ver:admisiones')],
        loadChildren: () => import('./rutas/admisiones/admisiones.routes').then((m) => m.rutasAdmisiones),
      },
      {
        path: 'grupos',
        canMatch: [requierePermiso('ver:grupos')],
        loadChildren: () => import('./rutas/grupos/grupos.routes').then((m) => m.rutasGrupos),
      },
      {
        path: 'sistemas',
        canMatch: [requierePermiso('ver:sistemas')],
        loadChildren: () => import('./rutas/sistemas/sistemas.routes').then((m) => m.rutasSistemas),
      },
      {
        path: 'contabilidad',
        canMatch: [requierePermiso('ver:contabilidad')],
        loadChildren: () => import('./rutas/contabilidad/contabilidad.routes').then((m) => m.rutasContabilidad),
      },
      {
        // El centro de tutoriales. Sin `canMatch` de sección: `ver:ayuda` lo tiene toda
        // sesión abierta, y el catálogo de adentro se filtra por permiso.
        path: 'ayuda',
        loadChildren: () => import('./rutas/ayuda/ayuda.routes').then((m) => m.rutasAyuda),
      },
      {
        path: 'publicidad',
        canMatch: [requierePermiso('ver:publicidad')],
        loadChildren: () => import('./rutas/publicidad/publicidad.routes').then((m) => m.rutasPublicidad),
      },
      {
        // CU-185 · enlaces cortos con QR: los administra comercial, sin ser de sistemas.
        path: 'enlaces',
        canMatch: [requierePermiso('ver:enlaces')],
        loadChildren: () => import('./rutas/enlaces/enlaces.routes').then((m) => m.rutasEnlaces),
      },
      { path: 'acceso', loadChildren: () => import('./rutas/acceso/acceso.routes').then((m) => m.rutasAcceso) },
      { path: 'perfil', loadChildren: () => import('./rutas/perfil/perfil.routes').then((m) => m.rutasPerfil) },
      {
        // Carril B · L4: tarifario (CU-34), mensajería (CU-80/83) y reportes (CU-58), de solo lectura.
        path: 'configuracion',
        canMatch: [requierePermiso('ver:configuracion')],
        loadChildren: () => import('./rutas/configuracion/configuracion.routes').then((m) => m.rutasConfiguracion),
      },
    ],
  },
]
