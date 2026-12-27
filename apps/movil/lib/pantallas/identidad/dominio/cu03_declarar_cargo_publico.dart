import 'package:aportaya_cliente_cumplimiento/aportaya_cliente_cumplimiento.dart';
import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../dominio/cliente.dart';
import '../../../dominio/errores.dart';
import '../../../proveedores/sesion.dart';
import '../textos_de_tramites.dart';

/// Lo que admite el contrato (`EntradaPep`) para el cargo y para la institución.
const largoDelCargoPublico = 120;

/// Cómo terminó la declaración. [DeclaracionEnDuda]: no hubo respuesta y pudo haber quedado
/// registrada. Volver a mandar lo mismo no cambia nada en la cuenta.
sealed class ResultadoDeLaDeclaracion {
  const ResultadoDeLaDeclaracion();
}

class DeclaracionRegistrada extends ResultadoDeLaDeclaracion {
  const DeclaracionRegistrada();
}

class DeclaracionRechazada extends ResultadoDeLaDeclaracion {
  const DeclaracionRechazada(this.mensaje);
  final String mensaje;
}

class DeclaracionEnDuda extends ResultadoDeLaDeclaracion {
  const DeclaracionEnDuda();
}

typedef DeclararCargoPublico =
    Future<ResultadoDeLaDeclaracion> Function({
      required bool esPep,
      required String cargo,
      required String institucion,
    });

/// CU-03 · `POST /cumplimiento/usuarios/{usuarioId}/pep`. Manda solo lo que el servidor exige:
/// la respuesta y, si es que sí, el cargo y la institución. Lo que el servidor deduce (riesgo,
/// diligencia) no se muestra ni se guarda.
final declararCargoPublicoProvider = Provider<DeclararCargoPublico>(
  (ref) => ({required esPep, required cargo, required institucion}) async {
    final usuarioId = await ref.read(sesionProvider).usuarioId();
    if (usuarioId == null) {
      return const DeclaracionRechazada(TextosDeTramites.pepSinSesion);
    }
    try {
      // Sin leer la respuesta: que haya quedado lo dice el estado, y el servidor va dejando de
      // contar lo que dedujo. Con el modelo generado, un campo menos parecería un corte.
      await ref
          .read(dioProvider)
          .post<Object?>(
            '/cumplimiento/usuarios/$usuarioId/pep',
            data: EntradaPep(
              esPep: esPep,
              cargo: esPep ? cargo.trim() : null,
              institucion: esPep ? institucion.trim() : null,
            ).toJson(),
          );
      ref.read(declaracionRegistradaProvider.notifier).registrar();
      return const DeclaracionRegistrada();
    } on DioException catch (e) {
      final error = errorDeDominio(e);
      if (error is! ErrorDeApi || error.estado >= 500) {
        return const DeclaracionEnDuda();
      }
      return DeclaracionRechazada(
        error.codigo == 'AP-CU03-01'
            ? TextosDeTramites.pepFaltaDetalle
            : error.mensaje,
      );
    }
  },
);

/// Si en esta sesión ya quedó registrada. Guarda **que** respondió, nunca **qué**: el servidor
/// no ofrece una lectura de la declaración, así que al volver a abrir la app no se sabe.
class DeclaracionRegistradaNotifier extends Notifier<bool> {
  @override
  bool build() {
    ref.watch(generacionDeSesionProvider);
    return false;
  }

  void registrar() => state = true;
}

final declaracionRegistradaProvider =
    NotifierProvider<DeclaracionRegistradaNotifier, bool>(
      DeclaracionRegistradaNotifier.new,
    );
