import 'package:flutter_riverpod/flutter_riverpod.dart';

/// Por qué el servidor no puede dar de baja la cuenta todavía. Son condiciones de negocio, no
/// fallos: la persona puede resolverlas y volver a pedir.
enum MotivoDeNoBaja { saldoPendiente, cuposActivos }

/// H6.S4.M3 · lo que contesta «dar de baja mi cuenta» (CU-09).
sealed class ResultadoDeBaja {
  const ResultadoDeBaja();
}

/// El servidor registró el pedido; la cuenta queda inhabilitada.
final class BajaSolicitada extends ResultadoDeBaja {
  const BajaSolicitada();
}

/// El servidor rechazó por una condición que la persona puede resolver.
final class BajaRechazada extends ResultadoDeBaja {
  const BajaRechazada(this.motivo);
  final MotivoDeNoBaja motivo;
}

/// No hay contrato de baja propia en `identidad`: solo existe la baja de un usuario interno
/// (`SalidaBajaUsuarioInterno`, exige otro actor). No se simula un éxito.
final class BajaNoDisponible extends ResultadoDeBaja {
  const BajaNoDisponible();
}

/// El contrato que la pantalla consume: «pedir la baja de MI cuenta». **Hueco declarado
/// (regla 65):** `identidad` no publica CU-09 para el propio titular; dueño: `identidad`. Un
/// fallo de red se propaga como excepción y la pantalla lo muestra con reintento. La clave de
/// idempotencia viaja para que un reintento no pida dos bajas.
abstract interface class PuertoDeBajaPropia {
  Future<ResultadoDeBaja> solicitar({required String claveDeIdempotencia});
}

/// Puerto de producción mientras no haya contrato: dice que no está, no inventa un éxito.
class PuertoDeBajaPropiaSinContrato implements PuertoDeBajaPropia {
  const PuertoDeBajaPropiaSinContrato();
  @override
  Future<ResultadoDeBaja> solicitar({
    required String claveDeIdempotencia,
  }) async => const BajaNoDisponible();
}

final puertoDeBajaPropiaProvider = Provider<PuertoDeBajaPropia>(
  (ref) => const PuertoDeBajaPropiaSinContrato(),
);
