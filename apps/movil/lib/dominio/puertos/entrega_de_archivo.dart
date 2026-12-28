import 'dart:typed_data';

/// Dejarle un archivo a la persona: en el teléfono abre la hoja para guardarlo o
/// mandarlo; en la web, lo descarga. Devuelve `false` si no se pudo.
abstract interface class EntregaDeArchivo {
  Future<bool> entregar({
    required String nombre,
    required String tipo,
    required Uint8List bytes,
  });

  /// Borra lo que haya quedado en el teléfono de un archivo entregado antes.
  Future<void> descartar();
}
