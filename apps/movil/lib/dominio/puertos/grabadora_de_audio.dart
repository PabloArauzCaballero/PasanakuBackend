/// Qué respondió el sistema al pedir el micrófono.
enum PermisoDeMicrofono { concedido, denegado }

/// Un audio terminado, listo para subir con `subirAdjunto`.
class AudioGrabado {
  const AudioGrabado({
    required this.bytes,
    required this.nombre,
    required this.duracionMs,
  });
  final List<int> bytes;
  final String nombre;
  final int duracionMs;
}

/// Graba audio del micrófono (AAC/m4a) a un archivo temporal del dispositivo. El
/// archivo se borra al detener o cancelar: el audio solo sale del teléfono cuando
/// la persona lo envía.
abstract interface class GrabadoraDeAudio {
  /// Pide el permiso si hace falta. Nunca lanza.
  Future<PermisoDeMicrofono> pedirPermiso();

  Future<void> empezar();

  /// Termina y devuelve los bytes; `null` si no había nada grabado.
  Future<List<int>?> detener();

  Future<void> cancelar();
}
