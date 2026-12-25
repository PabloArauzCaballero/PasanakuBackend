import '../dominio/modelo.dart';
import '../textos.dart';

/// «0:42» desde milisegundos.
String duracionCorta(int ms) {
  final s = ms ~/ 1000;
  return '${s ~/ 60}:${(s % 60).toString().padLeft(2, '0')}';
}

/// Lo que se ve del último mensaje en la lista, en palabras (nunca solo un ícono).
String resumenDe(Mensaje? m) {
  if (m == null) return '';
  if (m.estado == EstadoMensaje.retirado) return TextosDelChat.retirado;
  if (!m.estado.tieneContenido) return TextosDelChat.eliminado;
  final cuerpo = switch (m.tipo) {
    TipoMensaje.texto || TipoMensaje.sistema => m.texto ?? '',
    TipoMensaje.imagen => TextosDelChat.foto,
    TipoMensaje.instantanea => TextosDelChat.instantanea,
    TipoMensaje.audio => TextosDelChat.audio(
      duracionCorta(m.adjunto?.duracionMs ?? 0),
    ),
    TipoMensaje.ubicacion => m.ubicacion?.etiqueta ?? TextosDelChat.ubicacion,
  };
  // Un aviso del sistema no lo escribió nadie, aunque el servidor lo guarde del lado de quien abrió.
  final loEscribi = m.esMio && m.tipo != TipoMensaje.sistema;
  return loEscribi ? TextosDelChat.vos(cuerpo) : cuerpo;
}

/// Como [resumenDe] pero sin «Vos:», para dentro de la burbuja.
String resumenSinVos(Mensaje m) {
  final r = resumenDe(m);
  final prefijo = TextosDelChat.vos('');
  return r.startsWith(prefijo) ? r.substring(prefijo.length) : r;
}

/// «10:42» si es de hoy, «ayer», o «5/12».
String horaDeLista(DateTime? cuando, DateTime ahora) {
  if (cuando == null) return '';
  final c = cuando.toLocal();
  final a = ahora.toLocal();
  final hoy = DateTime(a.year, a.month, a.day);
  final dia = DateTime(c.year, c.month, c.day);
  final dias = hoy.difference(dia).inDays;
  if (dias == 0) {
    return '${c.hour.toString().padLeft(2, '0')}:'
        '${c.minute.toString().padLeft(2, '0')}';
  }
  if (dias == 1) return TextosDelChat.ayer;
  return '${c.day}/${c.month}';
}
