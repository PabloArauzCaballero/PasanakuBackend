import 'obligacion_abierta.dart';
import 'obligaciones_por_api.dart' show obligacionDesdeJson;

/// DOBLE DECLARADO de [PuertoDeObligaciones] (regla 65). Sirve los cuerpos con la forma REAL
/// de `ObligacionDelParticipante` (`aportes.yaml` 1.1.0) y los pasa por el MISMO mapeo que el
/// adaptador real. Se enciende con `--dart-define=OBLIGACIONES_SIMULADAS=<escenario>` o en
/// pruebas. Datos SINTÉTICOS. Tres niveles:
/// - correcto: `correcto` (una cuota PENDIENTE de Bs 500,00 que vence el 5 dic 2026);
/// - límite: `pagada` (estado PAGADO, pendiente 0,00) y `sinCuotas` (página vacía);
///   P-22: `reversadaPendiente` (el pago se reversó antes del vencimiento → PENDIENTE) y
///   `reversadaEnMora` (se reversó después de vencer → EN_MORA, vence el 5 nov 2026);
/// - inválido: `sinPendiente` (el cuerpo no trae `pendiente`), `noEncontrada` (404 del
///   contrato) e `invalido` (el servicio no responde).
enum EscenarioDeObligaciones {
  correcto,
  pagada,
  sinCuotas,
  reversadaPendiente,
  reversadaEnMora,
  sinPendiente,
  noEncontrada,
  invalido,
}

EscenarioDeObligaciones? escenarioDeObligacionesDesde(String crudo) =>
    EscenarioDeObligaciones.values.where((e) => e.name == crudo).firstOrNull;

const obligacionSintetica = '00000000-0000-4000-8000-0000000000b1';

class ObligacionesSimuladas implements PuertoDeObligaciones {
  ObligacionesSimuladas(this.escenario);
  final EscenarioDeObligaciones escenario;

  bool get _pagada => escenario == EscenarioDeObligaciones.pagada;

  Map<String, dynamic> get _cuerpo => {
    'obligacionId': obligacionSintetica,
    'grupoId': '00000000-0000-4000-8000-0000000000f1',
    'periodoId': '00000000-0000-4000-8000-0000000000e1',
    'tipo': 'APORTE_PERIODICO',
    if (escenario != EscenarioDeObligaciones.sinPendiente)
      'pendiente': {'monto': _pagada ? '0.00' : '500.00', 'moneda': 'BOB'},
    'estado': switch (escenario) {
      EscenarioDeObligaciones.pagada => 'PAGADO',
      EscenarioDeObligaciones.reversadaEnMora => 'EN_MORA',
      _ => 'PENDIENTE',
    },
    'vence': escenario == EscenarioDeObligaciones.reversadaEnMora
        ? '2026-11-05'
        : '2026-12-05',
  };

  void _fallar() {
    switch (escenario) {
      case EscenarioDeObligaciones.invalido:
        throw StateError('doble: aportes no respondió');
      case EscenarioDeObligaciones.noEncontrada:
        throw const CuotaNoEncontrada();
      default:
    }
  }

  @override
  Future<ObligacionAbierta> obligacion(String obligacionId) async {
    _fallar();
    return obligacionDesdeJson(_cuerpo);
  }

  @override
  Future<List<ObligacionAbierta>> abiertas(String participanteId) async {
    _fallar();
    // La lista del contrato solo trae las abiertas: la pagada no aparece.
    if (escenario == EscenarioDeObligaciones.sinCuotas || _pagada) return [];
    return [obligacionDesdeJson(_cuerpo)];
  }
}
