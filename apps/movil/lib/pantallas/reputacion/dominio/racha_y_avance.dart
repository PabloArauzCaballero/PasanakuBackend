import 'package:flutter_riverpod/flutter_riverpod.dart';

/// Meses seguidos al día de la persona y el hito de la insignia que mide (H3.S7.M4).
class RachaDeLaPersona {
  const RachaDeLaPersona({
    required this.meses,
    required this.hito,
    this.rota = false,
  });
  final int meses;
  final int hito;

  /// Un atraso firme cortó la racha: se dice sin regañar y con la salida al lado.
  final bool rota;
}

/// Una insignia con lo que le falta, o la fecha en que se consiguió.
class InsigniaDeLaPersona {
  const InsigniaDeLaPersona({
    required this.nombre,
    required this.descripcion,
    required this.conseguida,
  });
  final String nombre;
  final String descripcion;
  final bool conseguida;
}

/// «8 de 10 pagaron». Quién falta se ve SOLO si el reglamento que la persona aceptó lo
/// permite ([faltanVisible]): el servidor decide, la pantalla no adivina.
class AvanceDelGrupo {
  const AvanceDelGrupo({
    required this.pagaron,
    required this.total,
    this.faltanVisible = false,
    this.faltan = const [],
  });
  final int pagaron;
  final int total;
  final bool faltanVisible;

  /// Alias de quienes faltan, nunca documentos ni importes.
  final List<String> faltan;

  bool get completo => total > 0 && pagaron >= total;
  double get fraccion => total <= 0 ? 0 : (pagaron / total).clamp(0, 1);
}

class RachaYAvance {
  const RachaYAvance({this.racha, this.insignias = const [], this.avance});
  final RachaDeLaPersona? racha;
  final List<InsigniaDeLaPersona> insignias;
  final AvanceDelGrupo? avance;

  /// Un grupo sin cupos (total 0) no tiene avance que contar: no se pinta «0 de 0 pagaron».
  bool get hayAvance => avance != null && avance!.total > 0;

  /// Vacío de verdad: sin racha, sin insignias y sin avance no hay nada que mostrar.
  bool get vacio => racha == null && insignias.isEmpty && !hayAvance;
}

/// Quien sabe la racha, las insignias y el avance del grupo. Hoy NO existe un endpoint que los
/// exponga (la racha y el logro viven en `transparencia`, el avance en `aportes`): el adaptador real se
/// escribe contra ese contrato cuando exista. Mientras tanto la pantalla se prueba contra un DOBLE
/// declarado (regla 65) y, en la app real, el puerto por omisión falla y se ve el estado de error.
abstract interface class PuertoDeRachaYAvance {
  Future<RachaYAvance> de(String grupoId);
}

class _SinAdaptadorDeRachaYAvance implements PuertoDeRachaYAvance {
  const _SinAdaptadorDeRachaYAvance();

  @override
  Future<RachaYAvance> de(String grupoId) => Future.error(
    StateError('Todavía no hay un servicio que entregue la racha y el avance.'),
  );
}

final puertoDeRachaYAvanceProvider = Provider<PuertoDeRachaYAvance>(
  (ref) => const _SinAdaptadorDeRachaYAvance(),
);

final rachaYAvanceProvider = FutureProvider.autoDispose
    .family<RachaYAvance, String>(
      (ref, grupoId) => ref.watch(puertoDeRachaYAvanceProvider).de(grupoId),
    );
