import 'dart:typed_data';

/// Estado de un reproductor para la vista.
class EstadoDeReproduccion {
  const EstadoDeReproduccion({
    this.reproduciendo = false,
    this.cargando = false,
    this.posicion = Duration.zero,
  });
  final bool reproduciendo;
  final bool cargando;
  final Duration posicion;
}

/// Reproduce un audio a partir de sus bytes (brecha B3: el puerto vive en el chat porque la
/// lista del lote no trae uno general de reproducción).
abstract interface class ReproductorDeAudios {
  Stream<EstadoDeReproduccion> get estados;

  /// Carga el audio y lo reproduce desde el principio.
  Future<void> cargar(Uint8List bytes, {required String tipo});

  /// Sigue con el ya cargado; si terminó, vuelve a empezar.
  Future<void> seguir();
  Future<void> pausar();
  Future<void> cerrar();
}
