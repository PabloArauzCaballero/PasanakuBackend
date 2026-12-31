part of 'rutas.dart';

/// Retiro, traspaso del cupo, verificación del sorteo, transparencia, estado, puntaje, turno,
/// aporte y reclamo. El orden de cobro lo fija la calificación al iniciar (grupos 2.0.0,
/// ADR-059); el sorteo solo desempata (P-19) y se verifica (CU-61), no se inicia desde la app.
/// Vive aparte solo por tamaño: `rutasPasanaku` la inserta en el mismo lugar, así el orden no cambia.
final List<RouteBase> _rutasDeOperacion = [
  GoRoute(
    path: '/pasanaku/grupos/:grupoId/retiro',
    name: 'pasanaku.retiro',
    builder: (context, state) => PantallaRetiro(
      grupoId: state.pathParameters['grupoId']!,
      participanteId: state.uri.queryParameters['participante'] ?? '',
    ),
  ),
  GoRoute(
    path: '/pasanaku/grupos/:grupoId/cupos/:cupoId/traspaso',
    name: 'pasanaku.traspaso',
    builder: (context, state) => PantallaTraspaso(
      grupoId: state.pathParameters['grupoId']!,
      cupoId: state.pathParameters['cupoId']!,
      acuerdoId: state.uri.queryParameters['acuerdo'],
    ),
  ),
  GoRoute(
    path: '/pasanaku/sorteos/:sorteoId/verificar',
    name: 'pasanaku.verificarSorteo',
    builder: (context, state) =>
        PantallaVerificarSorteo(sorteoId: state.pathParameters['sorteoId']!),
  ),
  GoRoute(
    path: '/pasanaku/grupos/:grupoId/transparencia',
    name: 'pasanaku.transparencia',
    builder: (context, state) =>
        PantallaTransparencia(grupoId: state.pathParameters['grupoId']!),
  ),
  GoRoute(
    path: rutaDeRepartos,
    name: 'pasanaku.repartos',
    builder: (context, state) => const PantallaLoQueMeCorresponde(),
  ),
  GoRoute(
    path: '/pasanaku/mi-estado',
    name: 'pasanaku.miEstado',
    builder: (context, state) => PantallaMiEstadoDeLaSesion(
      participanteId: state.uri.queryParameters['participante'],
      usuarioId: state.uri.queryParameters['usuario'],
      grupoId: state.uri.queryParameters['grupo'],
      nombreDelGrupo: state.uri.queryParameters['nombre'],
    ),
  ),
  ...rutasDelExpediente,
  GoRoute(
    path: '/pasanaku/mi-puntaje',
    name: 'pasanaku.miPuntaje',
    builder: (context, state) => PantallaMiPuntaje(
      usuarioId: state.uri.queryParameters['usuario'] ?? '',
    ),
  ),
  GoRoute(
    path: '/pasanaku/sorteos/:sorteoId/turno',
    name: 'pasanaku.turno',
    builder: (context, state) {
      final q = state.uri.queryParameters;
      return PantallaTurno(
        sorteoId: state.pathParameters['sorteoId']!,
        total: int.parse(q['total'] ?? '0'),
        miTurno: int.parse(q['mio'] ?? '0'),
        turnoActual: int.parse(q['actual'] ?? '0'),
      );
    },
  ),
  GoRoute(
    path: '/pasanaku/obligaciones/:obligacionId/pagar-por-qr',
    name: 'pasanaku.cuotaPorQr',
    builder: (context, state) =>
        PantallaCuotaPorQr(obligacionId: state.pathParameters['obligacionId']!),
  ),
  GoRoute(
    path: '/pasanaku/obligaciones/:obligacionId/aportar',
    name: 'pasanaku.aportar',
    // UX-M-02: el monto NO viaja en la URL; la pantalla lee la cuota por id.
    builder: (context, state) =>
        PantallaAportar(obligacionId: state.pathParameters['obligacionId']!),
  ),
  GoRoute(
    path: '/pasanaku/reclamos/nuevo',
    name: 'pasanaku.reclamo',
    // CU-52 · `POST /reclamos/propios` (cumplimiento). Se llega desde Ayuda.
    builder: (context, state) => const PantallaReclamo(),
  ),
  GoRoute(
    path: '/pasanaku/reclamos',
    name: 'pasanaku.reclamos',
    // CU-52 · `GET /reclamos/propios`: los propios, con su plazo y su respuesta.
    builder: (context, state) => const PantallaMisReclamos(),
  ),
];
