import 'package:go_router/go_router.dart';

import '../../navegacion/acceso_a_rutas.dart';
import '../pasanaku/expediente/dominio/responder_el_caso.dart';
import 'pantalla_cuenta_suspendida.dart';
import 'pantalla_escrito_de_la_medida.dart';

String rutaDelEscritoDeLaMedida(String id, TipoDeEscrito tipo) =>
    '$rutaDeCuentaSuspendida/${Uri.encodeComponent(id)}/${tipo.name}';

final List<RouteBase> rutasDeCuentaSuspendida = [
  GoRoute(
    path: rutaDeCuentaSuspendida,
    name: 'cuenta.suspendida',
    builder: (context, state) => const PantallaCuentaSuspendida(),
  ),
  for (final tipo in TipoDeEscrito.values)
    GoRoute(
      path: '$rutaDeCuentaSuspendida/:expedienteId/${tipo.name}',
      name: 'cuenta.suspendida.${tipo.name}',
      builder: (context, state) => PantallaEscritoDeLaMedida(
        pedido: (
          expedienteId: state.pathParameters['expedienteId']!,
          tipo: tipo,
        ),
      ),
    ),
];
