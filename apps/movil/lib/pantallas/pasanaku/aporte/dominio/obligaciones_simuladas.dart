import '../../cobro/dominio/mi_cobro.dart' show Importe;
import 'obligacion_abierta.dart';

/// DOBLE DECLARADO de [PuertoDeObligaciones] (regla 65): la lectura de la cuota no existe en
/// `aportes`. Se enciende con `--dart-define=OBLIGACIONES_SIMULADAS=<escenario>` o en pruebas.
/// Datos SINTÉTICOS. Tres niveles: `correcto` (una cuota de Bs 500,00 que vence),
/// `pagada` (límite: pendiente 0,00) y `invalido` (el servicio falla).
enum EscenarioDeObligaciones { correcto, pagada, sinCuotas, invalido }

EscenarioDeObligaciones? escenarioDeObligacionesDesde(String crudo) =>
    EscenarioDeObligaciones.values.where((e) => e.name == crudo).firstOrNull;

const obligacionSintetica = '00000000-0000-4000-8000-0000000000b1';

class ObligacionesSimuladas implements PuertoDeObligaciones {
  ObligacionesSimuladas(this.escenario);
  final EscenarioDeObligaciones escenario;

  ObligacionAbierta get _cuota => ObligacionAbierta(
    obligacionId: obligacionSintetica,
    grupoId: '00000000-0000-4000-8000-0000000000f1',
    nombreDelGrupo: 'Pasanaku del barrio',
    pendiente: Importe(
      monto: escenario == EscenarioDeObligaciones.pagada ? '0.00' : '500.00',
      moneda: 'BOB',
    ),
    estado: escenario == EscenarioDeObligaciones.pagada
        ? 'PAGADO'
        : 'PENDIENTE',
    vence: '2026-12-05',
  );

  @override
  Future<ObligacionAbierta> obligacion(String obligacionId) async {
    if (escenario == EscenarioDeObligaciones.invalido) {
      throw StateError('doble: aportes no respondió');
    }
    return _cuota;
  }

  @override
  Future<List<ObligacionAbierta>> abiertas(String participanteId) async {
    return switch (escenario) {
      EscenarioDeObligaciones.invalido => throw StateError(
        'doble: aportes no respondió',
      ),
      EscenarioDeObligaciones.sinCuotas ||
      EscenarioDeObligaciones.pagada => const [],
      EscenarioDeObligaciones.correcto => [_cuota],
    };
  }
}
