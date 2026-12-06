import 'lectura_json.dart';

/// Lo que el dispositivo manda (`EntradaMensaje`). El [idCliente] se genera
/// **antes** del primer intento y viaja igual en cada reintento (REST o marco
/// `enviar`): así el servidor no duplica.
class EntradaMensaje {
  const EntradaMensaje({
    required this.idCliente,
    required this.tipo,
    this.texto,
    this.adjuntoId,
    this.ubicacion,
  });

  final String idCliente;
  final TipoMensaje tipo;
  final String? texto;
  final String? adjuntoId;
  final Ubicacion? ubicacion;

  /// Solo los campos del contrato (`additionalProperties: false`).
  Json aJson() => {
    'idCliente': idCliente,
    'tipo': tipo.codigo,
    if (texto != null && texto!.trim().isNotEmpty) 'texto': texto,
    if (adjuntoId != null) 'adjuntoId': adjuntoId,
    if (ubicacion != null) 'ubicacion': ubicacionAJson(ubicacion!),
  };
}

enum AlcanceDeBorrado {
  paraMi('PARA_MI'),
  paraTodos('PARA_TODOS');

  const AlcanceDeBorrado(this.codigo);
  final String codigo;
}
