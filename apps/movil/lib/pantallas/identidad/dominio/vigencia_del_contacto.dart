import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../textos_del_alta.dart';
import 'estado_alta.dart';
import 'verificacion_celular.dart';
import 'verificacion_correo.dart';

/// El código confirmado vale 10 minutos desde que salió, y el alta se crea después de los
/// datos y las fotos. Pasado ese plazo hay que decirlo y dejar pedir otro (CU-01): el plazo
/// no se alarga, es lo que limita cuánto sirve un código robado.
class VigenciaDelCorreo {
  DateTime? hasta;
}

final vigenciaDelCorreoProvider = Provider<VigenciaDelCorreo>(
  (ref) => VigenciaDelCorreo(),
);

/// El servidor dijo que el contacto ya no está confirmado.
bool faltaConfirmarElContacto(String? codigo) =>
    codigo == 'AP-CU01-28' || codigo == 'AP-CU01-11';

/// Vuelve al paso del código, sin perder nada de lo cargado.
EstadoAlta sinContactoConfirmado(Ref ref, EstadoAlta estado) {
  if (estado.datos.canalVerificacion == porWhatsApp) {
    ref.read(celularProvider.notifier).caducar();
  } else {
    ref.read(verificacionCorreoProvider).reiniciar();
  }
  return estado.copiarCon(
    paso: PasoAlta.correo,
    limpiarVerificacion: true,
    errorCodigo: TextosDelCodigoDeAlta.confirmacionVencida,
  );
}
