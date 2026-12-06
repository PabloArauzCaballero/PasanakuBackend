/// El permiso de la cámara, detrás de un puerto: Linux no tiene cámara ni diálogo
/// del sistema, así que las pruebas dan un doble (regla 65).
abstract interface class PermisoDeCamara {
  /// `true` si se puede abrir la cámara; pide el permiso si todavía no se decidió.
  /// `false` si la persona lo negó (el sistema no vuelve a preguntar). Nunca lanza.
  Future<bool> concedido();
}
