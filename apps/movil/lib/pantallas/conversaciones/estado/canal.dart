import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../dominio/cliente.dart';
import '../../../dominio/puertos/canal_en_vivo.dart';
import '../../../infraestructura/canal_en_vivo_websocket.dart';
import '../../../proveedores/sesion.dart';
import '../datos/conductor_del_canal.dart';
import '../dominio/marcos.dart';
import '../dominio/ordenador_de_eventos.dart';
import 'proveedores.dart';

/// `wss://<gateway>/api/v1/conversaciones/tiempo-real` (http → ws, https → wss),
/// sin datos en la query: el boleto viaja en el primer marco (ADR-071).
Uri urlDelCanal(String baseDelGateway) {
  final b = Uri.parse(baseDelGateway);
  final ruta = b.path.endsWith('/')
      ? b.path.substring(0, b.path.length - 1)
      : b.path;
  // Uri nuevo y no `replace`: `replace(query: null)` conserva la query original.
  return Uri(
    scheme: b.scheme == 'https' ? 'wss' : 'ws',
    host: b.host,
    port: b.hasPort ? b.port : null,
    path: '$ruta/conversaciones/tiempo-real',
  );
}

/// Las versiones conocidas de cada conversación, compartidas entre los hilos y
/// el `reanudar` del primer marco de cada conexión.
final ordenadorDeEventosProvider = Provider<OrdenadorDeEventos>((ref) {
  ref.watch(generacionDeSesionProvider);
  return OrdenadorDeEventos();
});

final canalEnVivoProvider = Provider<CanalEnVivo>((ref) {
  final base = baseDelGateway;
  if (base == null) throw StateError('Sin gateway no hay canal en vivo.');
  return CanalEnVivoWebSocket(urlDelCanal(base));
});

/// El socket vive mientras algún hilo lo mira (autoDispose): al salir del chat se
/// cierra. Boleto nuevo en cada conexión; se rehace al cambiar de sesión.
final conductorDelCanalProvider = Provider.autoDispose<ConductorDelCanal>((
  ref,
) {
  ref.watch(generacionDeSesionProvider);
  final api = ref.watch(apiDeConversacionesProvider);
  final ordenador = ref.watch(ordenadorDeEventosProvider);
  final c = ConductorDelCanal(
    canal: ref.watch(canalEnVivoProvider),
    pedirBoleto: api.emitirBoleto,
    reanudar: ordenador.paraReanudar,
  )..iniciar();
  ref.onDispose(c.cerrarDelTodo);
  return c;
});

final marcosDelCanalProvider = Provider.autoDispose<Stream<MarcoDelServidor>>(
  (ref) => ref.watch(conductorDelCanalProvider).marcos,
);
