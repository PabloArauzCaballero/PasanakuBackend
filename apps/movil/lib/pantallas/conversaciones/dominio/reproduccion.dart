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

/// Reproduce un audio desde la URL temporal de `verAdjunto` (brecha B3: el puerto
/// vive en el chat porque la lista del lote no trae uno general de reproducción).
abstract interface class ReproductorDeAudios {
  Stream<EstadoDeReproduccion> get estados;
  Future<void> reproducir(Uri url);
  Future<void> pausar();
  Future<void> cerrar();
}
