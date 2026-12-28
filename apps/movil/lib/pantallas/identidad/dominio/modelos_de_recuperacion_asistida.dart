import 'cu09_clave_olvidada.dart' show PedidoDeClave;

enum FotoDeRecuperacion {
  anverso('ANVERSO'),
  reverso('REVERSO'),
  selfie('SELFIE');

  const FotoDeRecuperacion(this.valorApi);
  final String valorApi;
}

/// El pedido abierto en este teléfono; solo con la credencial se lo puede seguir.
class PedidoAsistido {
  const PedidoAsistido({required this.id, required this.credencial});
  final String id;
  final String credencial;
}

class SeguimientoAsistido {
  const SeguimientoAsistido({
    required this.estado,
    required this.fotos,
    this.habilitadaDesde,
    this.resuelvenAntesDe,
    this.faltanVerla,
  });
  final String estado;
  final Set<FotoDeRecuperacion> fotos;
  final DateTime? habilitadaDesde;

  /// En revisión en vivo: el plazo del equipo y cuántas personas faltan verla.
  final DateTime? resuelvenAntesDe;
  final int? faltanVerla;
}

class CodigoDeAsistida {
  const CodigoDeAsistida({required this.pedidoId, required this.pedido});
  final String pedidoId;
  final PedidoDeClave pedido;
}

/// Qué pasó al frenar. Con [resuelvenAntesDe] no se canceló: era la segunda vez y lo resuelve el equipo.
class FrenoHecho {
  const FrenoHecho({this.resuelvenAntesDe, this.alEquipo = false});
  final bool alEquipo;
  final DateTime? resuelvenAntesDe;
}
