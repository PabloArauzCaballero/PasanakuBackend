/// Cada ruta registrada de la app, con el flujo al que pertenece y la sesión con la que
/// se abre. `inventario_test.dart` exige que toda ruta de `lib/**/rutas*.dart` esté acá
/// o en [rutasExcluidas] con su motivo: una pantalla nueva sin captura no pasa.
library;

import 'package:aportaya_movil/pantallas/identidad/dominio/cara_del_carril.dart';
import 'package:aportaya_movil/pantallas/identidad/dominio/juez_de_pose.dart';

import 'adaptador_por_contrato.dart';

enum SesionDeCaptura { anonima, activa }

class PantallaDeCaptura {
  const PantallaDeCaptura(
    this.flujo,
    this.nombre,
    this.ruta, {
    this.patron,
    this.sesion = SesionDeCaptura.activa,
    this.extra,
    this.estados = EstadoDeCaptura.values,
    this.motivoDeOmision,
    this.saleDesmontando = false,
  });

  final String flujo;
  final String nombre;

  /// La ubicación concreta que se abre (con ids sintéticos).
  final String ruta;

  /// La ruta tal como la declara go_router, si difiere de [ruta].
  final String? patron;
  final SesionDeCaptura sesion;

  /// Lo que el flujo real pasa por `extra` al navegar (la ruta no se puede abrir sin eso).
  final Object? extra;

  /// Los estados que se pueden ejercitar en `flutter test`; los demás se declaran.
  final List<EstadoDeCaptura> estados;
  final String? motivoDeOmision;

  /// La pantalla modifica un provider en su `dispose` (`AltaNotifier.abandonar`): al
  /// salir navegando, Riverpod lo rechaza en debug. Hallazgo del REPORTE; la captura sale
  /// desmontando la app entera, que no lo dispara.
  final bool saleDesmontando;

  String get declarada => patron ?? ruta.split('?').first;
}

// Ids sintéticos: los ejemplos del contrato los aceptan todos (el adaptador matchea por patrón).
const _grupo = 'ed65a0cc-a1e4-425c-8c81-b2908f49b328';
const _participante = '55555555-5555-4555-8555-555555555555';
const _sorteo = '22222222-2222-4222-8222-222222222222';
const _cupo = 'b2fd19a1-1568-4d7f-8586-a1b22c866172';
const _conversacion = 'c0a50000-0000-4000-8000-0000000000c1';
const _socio = 'c47a0000-0000-4000-8000-0000000000e5';
const _publicacion = 'c47a0000-0000-4000-8000-0000000000d4';
const _obligacion = '33333333-3333-4333-8333-333333333333';
const _codigo =
    '12345678-1234-4234-8234-123456789abc.'
    '0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef';

/// El usuario sintético del JWT de las capturas (`matriz.dart`).
const usuarioDeCaptura = '44444444-4444-4444-8444-444444444444';

const _anonima = SesionDeCaptura.anonima;

/// Con permiso concedido, la pantalla abre el plugin `camera`, que en `flutter test` no
/// tiene dispositivo: `CamaraEnVivoPlugin.iniciar` lanza y `_inicializar` no lo atrapa
/// (hallazgo registrado en el REPORTE, fuera de alcance). Se fotografían los permisos.
const _soloPermisos = [EstadoDeCaptura.vacio, EstadoDeCaptura.error];
const _sinCamara =
    'concedido requiere cámara real: ver goldens H10 con cámara sintética';

const pantallasDeCaptura = <PantallaDeCaptura>[
  // Entrada
  PantallaDeCaptura('entrada', 'portada', '/portada', sesion: _anonima),
  PantallaDeCaptura('entrada', 'tour', '/tour', sesion: _anonima),
  PantallaDeCaptura('entrada', 'ingreso', '/ingreso', sesion: _anonima),
  PantallaDeCaptura(
    'entrada',
    'clave-olvidada',
    '/ingreso/clave-olvidada',
    sesion: _anonima,
  ),
  PantallaDeCaptura(
    'entrada',
    'recuperar-con-ayuda',
    '/ingreso/recuperar-con-ayuda',
    sesion: _anonima,
  ),
  PantallaDeCaptura('entrada', 'mfa', '/identidad/mfa', sesion: _anonima),
  // Alta y KYC
  PantallaDeCaptura(
    'alta',
    'registro',
    '/registro',
    sesion: _anonima,
    saleDesmontando: true,
  ),
  PantallaDeCaptura('alta', 'pautas', '/registro/pautas', sesion: _anonima),
  PantallaDeCaptura(
    'alta',
    'camara',
    '/registro/camara',
    sesion: _anonima,
    extra: CaraDelCarril.anverso,
    estados: _soloPermisos,
    motivoDeOmision: _sinCamara,
  ),
  PantallaDeCaptura(
    'alta',
    'prueba-de-vida',
    '/registro/prueba-de-vida',
    sesion: _anonima,
    extra: [PoseDeVida.frente, PoseDeVida.izquierda, PoseDeVida.derecha],
    estados: _soloPermisos,
    motivoDeOmision: _sinCamara,
  ),
  PantallaDeCaptura(
    'alta',
    'subida',
    '/registro/subida?usuario=$usuarioDeCaptura',
    sesion: _anonima,
  ),
  PantallaDeCaptura(
    'alta',
    'estado',
    '/registro/estado?usuario=$usuarioDeCaptura',
    sesion: _anonima,
  ),
  PantallaDeCaptura('alta', 'contrato', '/identidad/contrato'),
  PantallaDeCaptura('alta', 'bienvenida', '/identidad/bienvenida'),
  PantallaDeCaptura(
    'alta',
    'verificacion-basica',
    '/identidad/verificacion-basica',
  ),
  PantallaDeCaptura(
    'alta',
    'verificar-identidad',
    '/identidad/verificar',
    saleDesmontando: true,
  ),
  PantallaDeCaptura('alta', 'identidad-requerida', '/identidad/requerida'),
  PantallaDeCaptura('alta', 'verificacion-de-sesion', '/sesion/verificacion'),
  // Billetera
  PantallaDeCaptura('billetera', 'inicio', '/billetera/inicio'),
  PantallaDeCaptura('billetera', 'recargar', '/billetera/recargar'),
  PantallaDeCaptura(
    'billetera',
    'recarga-qr',
    '/billetera/recargas/fbc1eb07-437b-4eeb-88ba-f5ec3f3d09f2',
    patron: '/billetera/recargas/:ordenId',
  ),
  PantallaDeCaptura('billetera', 'pagar', '/billetera/pagar'),
  PantallaDeCaptura(
    'billetera',
    'pagar-confirmar',
    '/billetera/pagar/confirmar',
  ),
  PantallaDeCaptura('billetera', 'retirar', '/billetera/retirar'),
  PantallaDeCaptura(
    'billetera',
    'retiro-seguimiento',
    '/billetera/retiros/fbc1eb07-437b-4eeb-88ba-f5ec3f3d09f2',
    patron: '/billetera/retiros/:ordenId',
  ),
  PantallaDeCaptura('billetera', 'transferir', '/billetera/transferir'),
  PantallaDeCaptura('billetera', 'extracto', '/billetera/extracto'),
  PantallaDeCaptura(
    'billetera',
    'cobros-por-reclamar',
    '/billetera/cobros-por-reclamar',
  ),
  // Grupos
  // Sin sus parámetros estas dos rutas caían en otra pantalla o en un error: se abren como
  // las abre la app (tarjeta del grupo y fila «Tu puntaje»).
  PantallaDeCaptura(
    'grupos',
    'mi-estado',
    '/pasanaku/mi-estado?participante=$_participante&usuario=$usuarioDeCaptura'
        '&grupo=$_grupo&nombre=Grupo%20de%20ejemplo',
  ),
  PantallaDeCaptura(
    'grupos',
    'mi-puntaje',
    '/pasanaku/mi-puntaje?usuario=$usuarioDeCaptura',
  ),
  PantallaDeCaptura('grupos', 'nuevo', '/pasanaku/grupos/nuevo'),
  PantallaDeCaptura(
    'grupos',
    'pedir-cupo',
    '/pasanaku/grupos/$_grupo/pedir-cupo',
    patron: '/pasanaku/grupos/:grupoId/pedir-cupo',
  ),
  PantallaDeCaptura(
    'grupos',
    'invitar',
    '/pasanaku/grupos/$_grupo/invitar',
    patron: '/pasanaku/grupos/:grupoId/invitar',
  ),
  PantallaDeCaptura(
    'grupos',
    'invitar-numero',
    '/pasanaku/grupos/$_grupo/invitar/numero',
    patron: '/pasanaku/grupos/:grupoId/invitar/numero',
  ),
  PantallaDeCaptura(
    'grupos',
    'solicitudes',
    '/pasanaku/grupos/$_grupo/solicitudes',
    patron: '/pasanaku/grupos/:grupoId/solicitudes',
  ),
  PantallaDeCaptura(
    'grupos',
    'retiro',
    '/pasanaku/grupos/$_grupo/retiro',
    patron: '/pasanaku/grupos/:grupoId/retiro',
  ),
  PantallaDeCaptura(
    'grupos',
    'transparencia',
    '/pasanaku/grupos/$_grupo/transparencia',
    patron: '/pasanaku/grupos/:grupoId/transparencia',
  ),
  // El cupo del ejemplo `ok` de `consultarDetalleDelGrupo` (el mío, `soyYo`).
  PantallaDeCaptura(
    'grupos',
    'traspaso',
    '/pasanaku/grupos/$_grupo/cupos/$_cupo/traspaso',
    patron: '/pasanaku/grupos/:grupoId/cupos/:cupoId/traspaso',
  ),
  PantallaDeCaptura(
    'grupos',
    'sorteo-turno',
    '/pasanaku/sorteos/$_sorteo/turno',
    patron: '/pasanaku/sorteos/:sorteoId/turno',
  ),
  PantallaDeCaptura(
    'grupos',
    'sorteo-verificar',
    '/pasanaku/sorteos/$_sorteo/verificar',
    patron: '/pasanaku/sorteos/:sorteoId/verificar',
  ),
  // H12.S2.M2 (EJEC-3y): las tres rutas que `inventario_test` daba sin captura.
  PantallaDeCaptura(
    'grupos',
    'reglamento',
    '/pasanaku/grupos/$_grupo/reglamento',
    patron: '/pasanaku/grupos/:grupoId/reglamento',
  ),
  // Los datos del integrante llegan por la URL, como desde la lista del grupo
  // (nombre sintético).
  PantallaDeCaptura(
    'grupos',
    'integrante',
    '/pasanaku/grupos/$_grupo/integrante/$_cupo'
        '?nombre=Integrante%20de%20prueba&numero=3&turno=3&estado=FIRMADO',
    patron: '/pasanaku/grupos/:grupoId/integrante/:cupoId',
  ),
  PantallaDeCaptura(
    'grupos',
    'unirse-a-un-grupo',
    '/pasanaku/unirse-a-un-grupo',
  ),
  PantallaDeCaptura(
    'grupos',
    'aportar',
    '/pasanaku/obligaciones/$_obligacion/aportar',
    patron: '/pasanaku/obligaciones/:obligacionId/aportar',
  ),
  PantallaDeCaptura(
    'grupos',
    'cuota-por-qr',
    '/pasanaku/obligaciones/$_obligacion/pagar-por-qr',
    patron: '/pasanaku/obligaciones/:obligacionId/pagar-por-qr',
  ),
  PantallaDeCaptura('grupos', 'mis-reclamos', '/pasanaku/reclamos'),
  PantallaDeCaptura('grupos', 'reclamo-nuevo', '/pasanaku/reclamos/nuevo'),
  PantallaDeCaptura('grupos', 'escanear', '/pasanaku/escanear'),
  PantallaDeCaptura(
    'grupos',
    'unirse',
    '/pasanaku/unirse/$_codigo',
    patron: '/pasanaku/unirse/:codigo',
  ),
  PantallaDeCaptura(
    'grupos',
    'enlace-de-grupo',
    '/g/$_codigo',
    patron: '/g/:codigo',
    sesion: _anonima,
  ),
  // Perfil
  PantallaDeCaptura('perfil', 'perfil', '/identidad/perfil'),
  PantallaDeCaptura('perfil', 'verificacion', '/identidad/perfil/verificacion'),
  PantallaDeCaptura(
    'perfil',
    'nivel-completo',
    '/identidad/perfil/nivel-completo',
  ),
  PantallaDeCaptura('perfil', 'dispositivos', '/identidad/dispositivos'),
  PantallaDeCaptura(
    'perfil',
    'verificacion-profunda',
    '/identidad/verificacion-profunda',
  ),
  PantallaDeCaptura('perfil', 'contrasena', '/identidad/contrasena'),
  PantallaDeCaptura('perfil', 'avisos', '/identidad/avisos'),
  PantallaDeCaptura('perfil', 'baja', '/identidad/baja'),
  PantallaDeCaptura('perfil', 'recuperacion', '/identidad/recuperacion'),
  PantallaDeCaptura('perfil', 'mis-datos', '/identidad/mis-datos'),
  PantallaDeCaptura('perfil', 'pedir-derecho', '/identidad/mis-datos/pedir'),
  PantallaDeCaptura('perfil', 'segundo-factor', '/identidad/segundo-factor'),
  // Notificaciones y ayuda
  PantallaDeCaptura('sistema', 'notificaciones', '/notificaciones/bandeja'),
  PantallaDeCaptura('sistema', 'ayuda', '/soporte/ayuda'),
  // Mensajes (chat del cliente) y tienda de alianzas: rutas declaradas en
  // `pantallas/conversaciones/rutas.dart` y `pantallas/alianzas/rutas.dart`. Las
  // anidadas de la tienda se declaran relativas (`patron`), tal como las ve go_router.
  PantallaDeCaptura('mensajes', 'conversaciones', '/conversaciones'),
  PantallaDeCaptura(
    'mensajes',
    'conversacion',
    '/conversaciones/$_conversacion',
    patron: '/conversaciones/:id',
  ),
  PantallaDeCaptura(
    'mensajes',
    'conversacion-ubicacion',
    '/conversaciones/$_conversacion/ubicacion',
    patron: '/conversaciones/:id/ubicacion',
  ),
  PantallaDeCaptura(
    'mensajes',
    'conversacion-ajustes',
    '/conversaciones/$_conversacion/ajustes',
    patron: '/conversaciones/:id/ajustes',
  ),
  PantallaDeCaptura('tienda', 'tienda', '/alianzas/tienda'),
  PantallaDeCaptura(
    'tienda',
    'mis-compras',
    '/alianzas/tienda/mis-compras',
    patron: 'mis-compras',
  ),
  PantallaDeCaptura(
    'tienda',
    'mi-compra',
    '/alianzas/tienda/mis-compras/$_publicacion',
    patron: ':compraId',
  ),
  PantallaDeCaptura(
    'tienda',
    'guardados',
    '/alianzas/tienda/guardados',
    patron: 'guardados',
  ),
  PantallaDeCaptura(
    'tienda',
    'socio',
    '/alianzas/tienda/socios/$_socio',
    patron: 'socios/:socioId',
  ),
  PantallaDeCaptura(
    'tienda',
    'publicacion',
    '/alianzas/tienda/$_publicacion',
    patron: ':publicacionId',
  ),
  PantallaDeCaptura(
    'grupos',
    'mi-cuenta-de-cobro',
    '/pasanaku/mi-cuenta-de-cobro',
  ),
];

/// Rutas registradas que NO se fotografían, con su motivo.
const rutasExcluidas = <String, String>{
  // CU-188: resuelve el enlace corto y sigue de largo a la pantalla que corresponda.
  '/enlace/:via/:codigo':
      'Resuelve el enlace y redirige; sin capturas todavia: sus estados se prueban en test/enlaces/pantalla_enlace_corto_test.dart',
  '/cuenta/suspendida':
      'Tiene sus propias capturas: cuenta_suspendida_capturas_test.dart.',
  r'$rutaDeCuentaSuspendida/:expedienteId/${tipo.name}':
      'Tiene sus propias capturas: cuenta_suspendida_capturas_test.dart.',
  '/pasanaku/expedientes':
      'Tiene sus propias capturas, con cada situación del caso: expediente_capturas_test.dart.',
  r'$rutaDeMisExpedientes/:expedienteId':
      'Tiene sus propias capturas, con cada situación del caso: expediente_capturas_test.dart.',
  r'$rutaDeMisExpedientes/:expedienteId/${tipo.name}':
      'Tiene sus propias capturas, con cada situación del caso: expediente_capturas_test.dart.',
  '/identidad':
      'Marcador del shell (rutas.dart): redirige, no tiene pantalla propia',
  '/pasanaku':
      'Marcador del shell (rutas.dart): redirige, no tiene pantalla propia',
  // EJEC-3: estas dos tienen su matriz de capturas (anchos × temas × estados) en
  // test/capturas/ejec3_capturas_test.dart → docs/trabajo/2026-12-01-ejec3-movil-ciclo/.
  '/pasanaku/grupos/:grupoId/cobrar':
      'Capturada en ejec3_capturas_test (cobrar: datos, neto cero, sin cuenta, vacío, error, cargando)',
  '/pasanaku/grupos/:grupoId':
      'Capturada en ejec3_capturas_test (grupo: datos, cargando, error)',
  '/pasanaku/repartos':
      'Capturada en e11_retiro_y_reparto_capturas_test (datos, vacío, error, cargando)',
  // SEG-005 (dec10 lote6): sin esta entrada el inventario quedaba en rojo en la rama; dec11 lote8 la declara.
  '/pasanaku/unirse/pendiente':
      'Trampolín (SEG-005): lee el código del almacén seguro y muestra PantallaUnirse, que se captura en /pasanaku/unirse/:codigo; sin código redirige al inicio',
  // ADR-075: soporte tiene su propia matriz (anchos × temas × estados) en test/capturas/soporte_capturas_test.dart.
  '/soporte/tickets': 'Capturada en soporte_capturas_test (mis tickets)',
  '/soporte/tickets/nuevo': 'Capturada en soporte_capturas_test (pedir ayuda)',
  '/soporte/tickets/nuevo/seguridad':
      'El mismo formulario de /soporte/tickets/nuevo con el tema elegido',
  '/soporte/tickets/:ticketId': 'Capturada en soporte_capturas_test (el hilo)',
};
