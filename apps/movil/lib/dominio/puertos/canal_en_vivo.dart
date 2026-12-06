/// El transporte del chat en vivo (`aportaya.chat.v1`): un WebSocket con
/// subprotocolo. El puerto solo mueve texto; los marcos, la autenticación y la
/// reconexión los deciden el dominio del chat y su autómata.
abstract interface class CanalEnVivo {
  /// Abre el socket (sin boleto: el boleto viaja en el **primer marco**, nunca en
  /// la URL ni en cabeceras). Lanza [CanalNoDisponible] si no se pudo abrir.
  Future<ConexionEnVivo> conectar();
}

abstract interface class ConexionEnVivo {
  /// Marcos de texto del servidor. Termina cuando el socket se cierra.
  Stream<String> get marcos;

  void enviar(String marco);

  /// Se completa al cerrarse, con el código y el motivo del servidor (si hubo).
  Future<CierreDelCanal> get cerrada;

  Future<void> cerrar([int codigo = 1000]);
}

class CierreDelCanal {
  const CierreDelCanal(this.codigo, [this.motivo]);

  /// `null`: el socket se cayó sin cierre (red).
  final int? codigo;
  final String? motivo;
}

class CanalNoDisponible implements Exception {
  const CanalNoDisponible();
}
