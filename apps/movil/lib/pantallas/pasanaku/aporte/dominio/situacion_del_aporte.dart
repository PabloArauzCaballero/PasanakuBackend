import 'package:aportaya_cliente_aportes/aportaya_cliente_aportes.dart';

/// UX-M-10 / R3-13: UN solo estado del aporte por participación, con prioridad
/// deuda > cuota por pagar > al día. Lo usan «mi aporte» (`TarjetaDeAporte`) y la línea de
/// la billetera, para que las dos pantallas no se contradigan.
enum SituacionDelAporte { conDeuda, porPagar, alDia }

SituacionDelAporte situacionDelAporte(EstadoDelParticipante e) {
  if (!e.alDia || !montoEnCero(e.deudaVigente)) {
    return SituacionDelAporte.conDeuda;
  }
  if (!montoEnCero(e.porAportar)) return SituacionDelAporte.porPagar;
  return SituacionDelAporte.alDia;
}

/// `0`, `0.00`: comparación de texto, sin pasar por double (91.1.1).
bool montoEnCero(String monto) =>
    RegExp(r'^-?0+(\.0+)?$').hasMatch(monto.trim());

/// Los textos del estado, los mismos en todas las pantallas.
abstract final class TextosDeSituacion {
  static const conDeuda = 'Con deuda vigente';
  static const porPagar = 'Tenés una cuota por pagar';
  static const alDia = 'Al día';

  static String de(SituacionDelAporte s) => switch (s) {
    SituacionDelAporte.conDeuda => conDeuda,
    SituacionDelAporte.porPagar => porPagar,
    SituacionDelAporte.alDia => alDia,
  };
}
