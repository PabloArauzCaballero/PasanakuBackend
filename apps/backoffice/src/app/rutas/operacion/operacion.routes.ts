import { inject } from '@angular/core'
import { CanMatchFn, Router, Routes } from '@angular/router'
import { aterrizaje, requierePermiso } from '../../nucleo/permisos'
import { Sesion } from '../../nucleo/sesion'
import { PERMISO_DE_PARTE } from './pagos-simulados/dominio/partes'
import { SimuladorDePagos } from './pagos-simulados/dominio/simulador-de-pagos'

/**
 * R18-01 · la pantalla del simulador monta SOLO si el servidor lo tiene (perfil local/test, la única fuente de verdad):
 * `SimuladorDePagos` sondea las listas que el permiso alcanza, con el `?grupo=` de la navegación. Si ninguna contesta 200
 * devuelve `false` y el router sigue con la ruta hermana «no encontrada». Ninguna bandera paralela en el front.
 */
const simuladorDisponible: CanMatchFn = (_ruta, segmentos) =>
  // El router suscribe todas las guardas a la vez: sin permiso no se sondea (gana el redirect de `requiereAlguno`).
  // Sin segmentos no hay navegación: es la precarga (`PrecargaSegunSesion`) probando la guarda. No se pregunta por eso.
  segmentos.length === 0
    ? inject(Sesion).haySimulador()
    : inject(SimuladorDePagos).consultar(inject(Router).currentNavigation()?.extractedUrl.queryParamMap.get('grupo') ?? undefined)

/** Como `requierePermiso`, pero basta con UNO de los permisos (el contrato de `listarDesembolsos` acepta dos). */
const requiereAlguno =
  (...permisos: string[]): CanMatchFn =>
  () =>
    permisos.some((p) => inject(Sesion).puede(p)) || inject(Router).parseUrl('/tablero')

/**
 * Las rutas del dominio operación. **Este archivo lo posee el carril B1**; el shell
 * solo lo carga por `loadChildren`. Agregar una pantalla es agregar una carpeta acá al
 * lado y una entrada en esta lista: nada de `app.routes.ts`, `nucleo/` ni `layout/` cambia.
 *
 * `requierePermiso` (de `nucleo/permisos.ts`, del shell) es la segregación de funciones
 * del lado del cliente: monta solo la ruta que el permiso del operador habilita, y
 * redirige al tablero si no — nunca una pantalla vacía sin explicación. El 403 real del
 * backend respalda esto, nunca al revés — cada pantalla vuelve a chequear el permiso
 * antes de montar sus acciones (ver `puedeAtender` / `puedeResolver` en cada componente),
 * porque el guard evita la navegación pero no protege un enlace pegado directo si el
 * permiso cambió después de montar.
 */
export const rutasOperacion: Routes = [
  // H12.S1.M1 · antes redirigía a la billetera de una cuenta FIJA (un UUID de ejemplo) a cualquier operador que
  // entrara a la sección: la puerta de entrada de operación es la pantalla que no depende de ninguna cuenta ni
  // permiso fino. La billetera de un tercero se abre por enlace, con su cuenta, y la gobierna su permiso.
  // 2026-10-26 (A1) · la raíz aterriza en la primera pestaña que la sesión puede abrir; `estado` queda como respaldo y
  // sigue respondiendo por URL, aunque salió de las pestañas (repetía «Servicios y SLO» de Sistemas).
  { path: '', pathMatch: 'full', redirectTo: aterrizaje('operacion', 'estado') },
  {
    path: 'billetera/:cuentaId',
    loadComponent: () => import('./billetera/pantalla-de-billetera').then((m) => m.PantallaDeBilletera),
    title: 'Billetera · AportaYa',
    // H12.S1.M1 · ver la billetera de OTRA persona exige su permiso (`BILLETERA_VER_TERCEROS`, con segundo factor):
    // pertenecer a la sección no alcanza (quien solo atiende reclamos no mira saldos ajenos). El servidor vuelve a decidir.
    canMatch: [requierePermiso('BILLETERA_VER_TERCEROS')],
  },
  {
    // EJEC-18 · solo donde el servidor tiene el proveedor SIMULADO (local/test). R18-01: primero el permiso (sin él, al
    // tablero), después la sonda al servidor; si el simulador no existe, la ruta hermana de abajo dice «no encontrada».
    path: 'pagos-simulados',
    loadComponent: () => import('./pagos-simulados/pantalla-de-pagos-simulados').then((m) => m.PantallaDePagosSimulados),
    title: 'Pagos simulados · AportaYa',
    canMatch: [requiereAlguno(...Object.values(PERMISO_DE_PARTE)), simuladorDisponible],
  },
  {
    path: 'pagos-simulados',
    loadComponent: () => import('./pagos-simulados/pagina-no-encontrada').then((m) => m.PaginaNoEncontrada),
    title: 'No encontrada · AportaYa',
  },
  {
    path: 'reclamos',
    loadComponent: () => import('./reclamos/bandeja-de-reclamos').then((m) => m.BandejaDeReclamos),
    title: 'Reclamos · AportaYa',
    canMatch: [requierePermiso('RECLAMO_VER')],
  },
  { path: 'restricciones-de-cobranza', title: 'Restricciones de cobranza · AportaYa', canMatch: [requierePermiso('COBRANZA_GESTIONAR')], loadComponent: () => import('./restricciones-de-cobranza/restricciones-de-cobranza').then((m) => m.RestriccionesDeCobranza) },
  {
    path: 'solicitudes-escaladas',
    loadComponent: () => import('./solicitudes-escaladas/cola-de-solicitudes-escaladas').then((m) => m.ColaDeSolicitudesEscaladas),
    title: 'Solicitudes escaladas · AportaYa',
    canMatch: [requierePermiso('SOLICITUD_INGRESO_VER')],
  },
  {
    // CU-10 · bandeja `listarRecargas` (exige RECARGA_VER). Solo lectura.
    path: 'recargas',
    pathMatch: 'full',
    loadComponent: () => import('./recargas/bandeja-de-recargas').then((m) => m.BandejaDeRecargas),
    title: 'Recargas de saldo · AportaYa',
    canMatch: [requierePermiso('RECARGA_VER')],
  },
  {
    // CU-10 · ficha de una recarga para operación (`verRecargaParaOperacion`, exige RECARGA_VER). Solo lectura.
    path: 'recargas/:ordenId',
    loadComponent: () => import('./recargas/ficha-de-recarga').then((m) => m.FichaDeRecarga),
    title: 'Recarga de saldo · AportaYa',
    canMatch: [requierePermiso('RECARGA_VER')],
  },
  {
    // CU-11 / CU-149 · `listarRetirosPendientes` exige AUDITORIA_LEER; liberar los de negocio, TESORERIA_OPERAR y dos personas.
    path: 'retiros-pendientes',
    loadComponent: () => import('./retiros/retiros-pendientes').then((m) => m.RetirosPendientes),
    title: 'Retiros pendientes · AportaYa',
    canMatch: [requierePermiso('AUDITORIA_LEER')],
  },
  {
    // CU-173 y CU-174 · las dos listas exigen TESORERIA_OPERAR o AUDITORIA_LEER; resolver, TESORERIA_OPERAR y dos personas.
    path: 'pagos-sin-aplicar',
    loadComponent: () => import('./pagos-sin-aplicar/pantalla-de-pagos-sin-aplicar').then((m) => m.PantallaDePagosSinAplicar),
    title: 'Pagos sin aplicar · AportaYa',
    canMatch: [requiereAlguno('TESORERIA_OPERAR', 'AUDITORIA_LEER')],
  },
  {
    // CU-50 · `listarConciliaciones` exige AUDITORIA_LEER; registrar (`conciliarCustodia`) exige CUSTODIA_CONCILIAR y la
    // pantalla lo vuelve a chequear antes de montar el formulario.
    path: 'custodia',
    loadComponent: () => import('./custodia/pantalla-de-conciliaciones').then((m) => m.PantallaDeConciliaciones),
    title: 'Conciliación de custodia · AportaYa',
    canMatch: [requierePermiso('AUDITORIA_LEER')],
  },
  {
    // Condición 102 · la cotización del dólar: tarifas exige TESORERIA_OPERAR para verla, pedirla y resolverla.
    path: 'cotizacion-del-dolar',
    loadComponent: () => import('./cotizacion/pantalla-de-cotizacion-del-dolar').then((m) => m.PantallaDeCotizacionDelDolar),
    title: 'Cotización del dólar · AportaYa',
    canMatch: [requierePermiso('TESORERIA_OPERAR')],
  },
  {
    // CU-51 · `listarCierresDiarios` exige AUDITORIA_LEER; cerrar (`ejecutarCierreDiario`) exige el rol CONTABILIDAD.
    path: 'cierres-diarios',
    loadComponent: () => import('./cierres/pantalla-de-cierres').then((m) => m.PantallaDeCierres),
    title: 'Cierres diarios · AportaYa',
    canMatch: [requierePermiso('AUDITORIA_LEER')],
  },
  {
    // Lo que espera a una segunda persona. Cada sección pide su permiso; la pantalla se abre con cualquiera de ellos.
    path: 'por-autorizar',
    loadComponent: () => import('./por-autorizar/pantalla-por-autorizar').then((m) => m.PantallaPorAutorizar),
    title: 'Esperan una segunda persona · AportaYa',
    canMatch: [requierePermiso('REVERSO_AUTORIZAR', 'PROVEEDOR_PAGO_REGISTRAR', 'INVERSIONES_PROCESAR', 'GRUPO_ADMINISTRADOR_SUSTITUIR')],
  },
  {
    // CU-215 · `listarRepartosPorRevisar` (solo lectura) exige TESORERIA_OPERAR.
    path: 'repartos',
    loadComponent: () => import('./repartos/repartos-por-revisar').then((m) => m.RepartosPorRevisar),
    title: 'Pagos al terminar un grupo · AportaYa',
    canMatch: [requierePermiso('TESORERIA_OPERAR')],
  },
  {
    // CU-29 · las dos firmas del reparto de recargos sobrantes: una prepara y la otra autoriza.
    path: 'recargos-sobrantes',
    loadComponent: () => import('./recargos-sobrantes/reparto-de-recargos').then((m) => m.RepartoDeRecargosSobrantes),
    title: 'Recargos que sobraron · AportaYa',
    canMatch: [requiereAlguno('REPARTO_RECARGOS_PREPARAR', 'REPARTO_RECARGOS_AUTORIZAR')],
  },
  // CU-29 · partidas a aclarar: la lectura abre con cualquiera de las dos firmas.
  { path: 'partidas-a-aclarar', title: 'Partidas a aclarar · AportaYa', canMatch: [requiereAlguno('REPARTO_RECARGOS_PREPARAR', 'REPARTO_RECARGOS_AUTORIZAR')], loadComponent: () => import('./partidas-a-aclarar/partidas-a-aclarar').then((m) => m.PartidasAAclarar) },
  {
    // CU-14 · `listarReversos` (solo lectura) exige AUDITORIA_LEER.
    path: 'reversos',
    loadComponent: () => import('./reversos/listado-de-reversos').then((m) => m.ListadoDeReversos),
    title: 'Reversos · AportaYa',
    canMatch: [requierePermiso('AUDITORIA_LEER')],
  },
  {
    // CU-19 · `listarReembolsosPorDevolver` exige TESORERIA_OPERAR o AUDITORIA_LEER.
    path: 'reembolsos-por-devolver',
    loadComponent: () => import('./reembolsos/reembolsos-por-devolver').then((m) => m.ReembolsosPorDevolver),
    title: 'Reembolsos por devolver · AportaYa',
    canMatch: [requiereAlguno('TESORERIA_OPERAR', 'AUDITORIA_LEER')],
  },
  {
    // CU-28 · `listarDesembolsos` (entregas) exige ENTREGA_EJECUTAR o AUDITORIA_LEER.
    path: 'desembolsos',
    loadComponent: () => import('./desembolsos/bandeja-de-desembolsos').then((m) => m.BandejaDeDesembolsos),
    title: 'Desembolsos · AportaYa',
    canMatch: [requiereAlguno('ENTREGA_EJECUTAR', 'AUDITORIA_LEER')],
  },
  {
    // CU-22 + CU-28 · entregas. D35: el pozo se mide, se autoriza y se ordena solo; la pantalla explica el camino y no
    // escribe. Monta con cualquiera de los dos permisos (solo lectura: el enlace a desembolsos lo vuelve a validar).
    path: 'entregas',
    loadComponent: () => import('./entregas/mesa-de-entrega').then((m) => m.MesaDeEntrega),
    title: 'Entregas · AportaYa',
    canMatch: [requiereAlguno('ENTREGA_EJECUTAR', 'ENTREGA_AUTORIZAR')],
  },
  {
    // CU-22 · condición 181 · `listarEntregasDetenidas`; pedir exige ENTREGA_EJECUTAR y confirmar ENTREGA_AUTORIZAR (otra persona).
    path: 'entregas-detenidas',
    loadComponent: () => import('./entregas-detenidas/entregas-detenidas').then((m) => m.EntregasDetenidas),
    title: 'Entregas detenidas · AportaYa',
    canMatch: [requiereAlguno('ENTREGA_EJECUTAR', 'ENTREGA_AUTORIZAR', 'AUDITORIA_LEER')],
  },
  // `estado/` es de F6 (ficha F6, estructura congelada): la ficha se lo asigna al shell
  // aunque viva dentro del dominio `operacion` que B1 posee. Es la única entrada de esta
  // lista que F6 agrega; el resto de `operacion.routes.ts` lo llena B1.
  {
    // `consultarSaludDeServicios` es de Sistemas: el permiso de auditoría no la abre.
    path: 'estado',
    canMatch: [requierePermiso('TABLERO_SISTEMAS_VER')],
    loadComponent: () => import('./estado/pantalla-de-estado').then((m) => m.PantallaDeEstado),
    title: 'Arquitectura y estado · AportaYa',
  },
]
