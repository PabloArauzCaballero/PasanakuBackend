import 'dominio/sucursal.dart';

/// Los textos de dónde y cuándo se retira.
abstract final class TextosDeRetiro {
  static const titulo = 'Dónde retirar';
  static const cargando = 'Cargando las sucursales';
  static const sinSucursales =
      'Este comercio no publicó sucursales. Escribile antes de comprar para acordar dónde y '
      'cuándo te lo entrega.';
  static const fallo =
      'No pudimos traer las sucursales. Probá de nuevo en un momento.';
  static const reintentar = 'Probar de nuevo';
  static const faltanSucursales =
      'Antes de comprar tenemos que saber dónde se retira. Tocá «Probar de nuevo».';
  static const faltaElegir = 'Elegí en qué sucursal lo retirás.';
  static const horarioAConsultar = 'Horario a consultar';
  static String verTodas(int n) => 'Ver las $n sucursales';
  static const comoLlegar = 'Cómo llegar';
  static const elegir = '¿Dónde lo retirás?';
  static String mapaDe(String nombre) => 'Mapa de la sucursal $nombre';

  static String direccion(SucursalDeRetiro s) =>
      [s.direccion, ?s.referencia, s.ciudad].join(' · ');

  static ({bool abierta, String texto})? ahora(
    SucursalDeRetiro s,
    DateTime ahora,
  ) {
    final a = atiendeAhora(s, ahora);
    if (a == null) return null;
    final hasta = a.hasta;
    return (
      abierta: a.abierta,
      texto: hasta == null ? 'Cerrado ahora' : 'Abierto · cierra a las $hasta',
    );
  }

  static const _dias = ['Lun', 'Mar', 'Mié', 'Jue', 'Vie', 'Sáb', 'Dom'];

  /// El horario por renglones, juntando los días seguidos iguales: «Lun a Vie: 09:00 a 18:30».
  static List<String> horarios(SucursalDeRetiro s) {
    if (s.horario.isEmpty) return const [horarioAConsultar];
    String delDia(int dia) => [
      for (final h in s.horario)
        if (h.dia == dia) '${h.abre} a ${h.cierra}',
    ].join(' y ');
    final renglones = <String>[];
    var desde = 1;
    for (var dia = 1; dia <= 7; dia++) {
      final sigueIgual = dia < 7 && delDia(dia + 1) == delDia(desde);
      if (sigueIgual) continue;
      final horas = delDia(desde);
      if (horas.isNotEmpty) {
        final quienes = desde == dia
            ? _dias[dia - 1]
            : '${_dias[desde - 1]} a ${_dias[dia - 1]}';
        renglones.add('$quienes: $horas');
      }
      desde = dia + 1;
    }
    return renglones;
  }
}
