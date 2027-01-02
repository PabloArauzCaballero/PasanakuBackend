import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../dominio/cliente.dart';
import '../../../proveedores/idempotencia.dart';
import '../../../proveedores/sesion.dart';
import '../textos_del_alta.dart';
import 'canales_de_verificacion.dart';
import 'estado_alta.dart';
import 'estado_celular.dart';
import 'estado_sesion.dart' show mensajeDeError;
import 'validaciones.dart';
import 'verificacion_correo.dart';

export 'estado_celular.dart';

const porWhatsApp = 'WHATSAPP';

/// Por dónde se puede confirmar, según el servidor. Si no contesta, solo correo: el alta
/// queda como siempre.
final canalesDelAltaProvider = FutureProvider.autoDispose<List<String>>((
  ref,
) async {
  try {
    final r = await ref
        .read(dioProvider)
        .get<Map<String, dynamic>>('/usuarios/verificaciones/canales');
    final canales = (r.data?['canales'] as List?)?.whereType<String>().toList();
    return canales == null || canales.isEmpty
        ? canalesDeVerificacionDelAlta
        : canales;
  } on Object {
    return canalesDeVerificacionDelAlta;
  }
});

/// El código del celular (CU-01, ADR-100). La app no lo valida: lo decide el servidor.
class CelularNotifier extends Notifier<EstadoCelular> {
  static const _formulario = 'cu01-verificacion-celular';

  @override
  EstadoCelular build() {
    ref.watch(generacionDeSesionProvider);
    return const EstadoCelular();
  }

  /// `true` si quedó un código pedido para [telefono].
  Future<bool> pedir(String telefono, {bool nuevo = false}) async {
    if (state.enviando) return false;
    if (!nuevo && state.id != null && state.telefono == telefono) return true;
    final idempotencia = ref.read(idempotenciaProvider.notifier);
    if (nuevo || state.telefono != telefono) idempotencia.cerrar(_formulario);
    state = state.copiarCon(telefono: telefono, enviando: true);
    try {
      final r = await ref
          .read(dioProvider)
          .post<Map<String, dynamic>>(
            '/usuarios/verificaciones/telefono',
            options: Options(
              headers: {'Idempotency-Key': idempotencia.claveDe(_formulario)},
            ),
            data: {'telefonoE164': telefono},
          );
      if (!ref.mounted) return false;
      state = EstadoCelular(
        telefono: telefono,
        id: r.data?['verificacionId'] as String?,
        destino: r.data?['destinoEnmascarado'] as String?,
        venceEn: DateTime.tryParse('${r.data?['expiraEn']}'),
        espera: (r.data?['reenviarEnSegundos'] as num?)?.toInt() ?? 60,
        envios: state.envios + 1,
      );
      return state.id != null;
    } on DioException catch (e) {
      // Con respuesta del servidor el pedido terminó: el siguiente es otro.
      if (e.response != null) idempotencia.cerrar(_formulario);
      return _fallo(
        mensajeDeError(e, mensajeDesconocido: TextosDelCelular.sinEnvio),
      );
    } on Object {
      return _fallo(TextosDelCelular.sinEnvio);
    }
  }

  /// `true` solo si el servidor confirmó el número.
  Future<bool> confirmar(String codigo) async {
    final id = state.id;
    if (id == null || state.verificando) return false;
    state = state.copiarCon(verificando: true);
    try {
      final r = await ref
          .read(dioProvider)
          .post<Map<String, dynamic>>(
            '/usuarios/verificaciones/telefono/$id/confirmacion',
            data: {'telefonoE164': state.telefono, 'codigo': codigo},
          );
      if (!ref.mounted) return false;
      if (r.data?['verificada'] != true) {
        return _fallo(TextosDelCelular.sinComprobar);
      }
      state = state.copiarCon();
      return true;
    } on DioException catch (e) {
      return _fallo(
        mensajeDeError(e, mensajeDesconocido: TextosDelCelular.sinComprobar),
      );
    } on Object {
      return _fallo(TextosDelCelular.sinComprobar);
    }
  }

  /// Lo confirmado venció: hay que pedir otro código.
  void caducar() => state = EstadoCelular(
    telefono: state.telefono,
    destino: state.destino,
    envios: state.envios,
  );

  bool _fallo(String mensaje) {
    if (ref.mounted) state = state.copiarCon(error: mensaje);
    return false;
  }
}

final celularProvider = NotifierProvider<CelularNotifier, EstadoCelular>(
  CelularNotifier.new,
);

/// Por WhatsApp no se pide correo: lo escrito antes no cuenta.
String? errorCorreoDelAlta(WidgetRef ref, String correo) =>
    ref.read(altaProvider).datos.canalVerificacion == porWhatsApp
    ? null
    : errorCorreo(correo);

/// El código del contacto elegido en el primer paso.
Future<bool> pedirCodigoDelAlta(WidgetRef ref) {
  final datos = ref.read(altaProvider).datos;
  return datos.canalVerificacion == porWhatsApp
      ? ref.read(celularProvider.notifier).pedir(datos.telefono)
      : ref.read(altaProvider.notifier).solicitarCodigoCorreo();
}

/// `true` si lo confirmado deja de valer: cambió el contacto que se confirmó.
bool cambioElContacto(Ref ref, DatosPersonales antes, DatosPersonales despues) {
  final correo =
      antes.correo.trim().toLowerCase() != despues.correo.trim().toLowerCase();
  final celular =
      antes.canalVerificacion != despues.canalVerificacion ||
      (despues.canalVerificacion == porWhatsApp &&
          antes.telefono != despues.telefono);
  if (correo) ref.read(verificacionCorreoProvider).reiniciar();
  if (celular) ref.invalidate(celularProvider);
  return celular || (correo && despues.canalVerificacion != porWhatsApp);
}
