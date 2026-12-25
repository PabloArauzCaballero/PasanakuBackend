import 'package:go_router/go_router.dart';

import 'dominio/responder_el_caso.dart';
import 'pantalla_escrito_del_caso.dart';
import 'pantalla_expediente.dart';
import 'pantalla_mis_expedientes.dart';

/// La lista: a la que lleva el aviso.
const rutaDeMisExpedientes = '/pasanaku/expedientes';
String rutaDelExpediente(String id) =>
    '$rutaDeMisExpedientes/${Uri.encodeComponent(id)}';
String rutaDelEscrito(String id, TipoDeEscrito tipo) =>
    '${rutaDelExpediente(id)}/${tipo.name}';

final List<RouteBase> rutasDelExpediente = [
  GoRoute(
    path: rutaDeMisExpedientes,
    name: 'pasanaku.expedientes',
    builder: (context, state) => const PantallaMisExpedientes(),
  ),
  GoRoute(
    path: '$rutaDeMisExpedientes/:expedienteId',
    name: 'pasanaku.expediente',
    builder: (context, state) =>
        PantallaExpediente(expedienteId: state.pathParameters['expedienteId']!),
  ),
  for (final tipo in TipoDeEscrito.values)
    GoRoute(
      path: '$rutaDeMisExpedientes/:expedienteId/${tipo.name}',
      name: 'pasanaku.expediente.${tipo.name}',
      builder: (context, state) => PantallaEscritoDelCaso(
        pedido: (
          expedienteId: state.pathParameters['expedienteId']!,
          tipo: tipo,
        ),
      ),
    ),
];
