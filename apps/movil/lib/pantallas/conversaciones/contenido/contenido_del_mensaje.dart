import 'package:flutter/widgets.dart';

import '../dominio/modelo.dart';
import 'audio_del_mensaje.dart';
import 'foto_del_mensaje.dart';
import 'ubicacion_del_mensaje.dart';

/// Arma lo que va dentro de la burbuja según el tipo; `null` si es texto o si el
/// mensaje ya no tiene contenido.
Widget? contenidoDelMensaje(Mensaje m) {
  if (!m.estado.tieneContenido) return null;
  return switch (m.tipo) {
    TipoMensaje.imagen || TipoMensaje.instantanea when m.adjunto != null =>
      FotoDelMensaje(mensaje: m),
    TipoMensaje.audio when m.adjunto != null => AudioDelMensaje(mensaje: m),
    TipoMensaje.ubicacion when m.ubicacion != null => UbicacionDelMensaje(
      ubicacion: m.ubicacion!,
    ),
    _ => null,
  };
}
