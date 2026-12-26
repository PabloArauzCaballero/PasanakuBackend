import 'textos.dart';

/// Un aviso de la bandeja. **`/notificaciones/bandeja` es la fuente de verdad**
/// (ADR-035): lo que llega por push solo avisa que hay algo nuevo acá — si el push
/// no llega, el aviso sigue estando en la lista.
class Notificacion {
  const Notificacion({
    required this.id,
    required this.titulo,
    required this.detalle,
    required this.cuando,
    required this.tono,
    required this.leida,
    this.ruta,
  });

  final String id;
  final String titulo;
  final String detalle;
  final DateTime cuando;

  /// `Tono` de `aportaya_diseno` como cadena (`info`, `exito`, `alerta`, `error`):
  /// este archivo es dominio puro y no importa Flutter.
  final String tono;
  final bool leida;

  /// A dónde navega `go_router` si se toca el aviso. `null` si es informativo.
  final String? ruta;

  Notificacion leidaComo(bool valor) => Notificacion(
    id: id,
    titulo: titulo,
    detalle: detalle,
    cuando: cuando,
    tono: tono,
    leida: valor,
    ruta: ruta,
  );
}

/// La publicidad va aparte de lo que pasó con la cuenta (CU-184).
enum GrupoDeAvisos { cuenta, publicidad }

/// **Eventos que nunca producen un aviso** (regla del shell, D-11): LGI/FT y el
/// límite de intentos de acceso. La lista es cerrada a propósito — agregar un
/// evento que no debe notificar es una línea acá, no un `if` disperso por cada
/// pantalla que dispara notificaciones.
const Set<String> eventosSinAviso = {
  'ROS_GENERADO',
  'ALERTA_LGI_FT',
  'CASO_CUMPLIMIENTO_ABIERTO',
  'BLOQUEO_POR_INTENTOS',
};

bool notifica(String evento) => !eventosSinAviso.contains(evento);

/// El aviso agrupado por el día en que llegó, del más nuevo al más viejo. Puro: recibe
/// el «ahora» para poder probarse sin reloj.
List<({DateTime dia, List<Notificacion> avisos})> agruparPorDia(
  List<Notificacion> avisos,
) {
  final grupos = <DateTime, List<Notificacion>>{};
  for (final a in avisos) {
    // El servidor manda la hora universal; el día es el de la persona.
    final c = a.cuando.toLocal();
    grupos.putIfAbsent(DateTime(c.year, c.month, c.day), () => []).add(a);
  }
  final dias = grupos.keys.toList()..sort((a, b) => b.compareTo(a));
  return [for (final d in dias) (dia: d, avisos: grupos[d]!)];
}

/// «Hoy», «Ayer» o `dd/mm/aaaa`. Compara por día de calendario, no por 24 horas.
String etiquetaDeDia(DateTime dia, DateTime ahora) {
  final hoy = DateTime(ahora.year, ahora.month, ahora.day);
  final dias = hoy.difference(DateTime(dia.year, dia.month, dia.day)).inDays;
  if (dias == 0) return TextosNotificaciones.hoy;
  if (dias == 1) return TextosNotificaciones.ayer;
  return '${dia.day.toString().padLeft(2, '0')}/'
      '${dia.month.toString().padLeft(2, '0')}/${dia.year}';
}
