import 'package:aportaya_cliente_identidad/aportaya_cliente_identidad.dart';
import 'package:aportaya_diseno/errores.dart' show ErrorPresentable;
import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../dominio/cliente.dart';
import '../../../dominio/errores.dart';
import '../../../proveedores/idempotencia.dart';
import '../textos_del_correo.dart';
import 'estado_cuenta.dart';

enum PasoDelCorreo { datos, codigo, listo }

/// La espera de la política `VERIFICACION_CORREO` entre dos códigos: pedirlo antes el servidor lo rechaza.
final esperaParaOtroCorreoProvider = Provider<Duration>(
  (_) => const Duration(seconds: 60),
);

class EstadoCorreoDelPerfil {
  const EstadoCorreoDelPerfil({
    this.paso = PasoDelCorreo.datos,
    this.correo = '',
    this.id,
    this.destino = '',
    this.enCurso = false,
    this.comprobando = false,
    this.errorDeClave,
    this.error,
    this.reenviarDesde,
  });

  final PasoDelCorreo paso;
  final String correo;
  final String? id;
  final String destino;
  final bool enCurso;

  /// Lo que está en camino es la comprobación del código y no un pedido.
  final bool comprobando;
  final String? errorDeClave;
  final String? error;
  final DateTime? reenviarDesde;

  EstadoCorreoDelPerfil copiarCon({
    PasoDelCorreo? paso,
    bool enCurso = false,
    bool comprobando = false,
    String? errorDeClave,
    String? error,
  }) => EstadoCorreoDelPerfil(
    paso: paso ?? this.paso,
    correo: correo,
    id: id,
    destino: destino,
    enCurso: enCurso,
    comprobando: comprobando,
    errorDeClave: errorDeClave,
    error: error,
    reenviarDesde: reenviarDesde,
  );
}

/// Rechazos que el contrato da a este pedido: identidad no mandó nada y la clave de idempotencia se suelta. Van acá
/// porque la lista común no los trae (`AP-CU09-15` y `-16` significan otra cosa en la recuperación).
const _rechazosDelPedido = {
  'AP-CU01-07',
  'AP-CU01-08',
  'AP-CU09-01',
  'AP-CU09-15',
  'AP-CU09-16',
  'AP-CU09-17',
};

bool _noSeHizo(DioException e) {
  final r = respuestaDelRechazo(e);
  return esRechazoDefinitivo(e) ||
      (r?.estado == 422 && _rechazosDelPedido.contains(r?.codigo));
}

/// CU-09 §6 · agregar o cambiar el correo: clave actual, código al correo nuevo y listo.
class CorreoDelPerfilNotifier extends Notifier<EstadoCorreoDelPerfil> {
  static const _formulario = 'cu09-correo-del-perfil';

  @override
  EstadoCorreoDelPerfil build() => const EstadoCorreoDelPerfil();

  Future<void> pedir(String correo, String clave) async {
    if (state.enCurso) return;
    final destino = correo.trim();
    final idempotencia = ref.read(idempotenciaProvider.notifier);
    // Otro correo es otro intento: con la clave del anterior, identidad lo rechaza.
    final llave = idempotencia.claveDe(
      _formulario,
      contenido: destino.toLowerCase(),
    );
    final enviado = state = state.copiarCon(enCurso: true);
    try {
      final r = await DefaultApi(ref.read(dioProvider))
          .pedirCodigoDeCorreoDelPerfil(
            idempotencyKey: llave,
            solicitudDeCorreoDelPerfil: SolicitudDeCorreoDelPerfil(
              correo: destino,
              claveActual: clave,
            ),
          );
      final cuerpo = r.data;
      // Un 2xx sin cuerpo: la clave se conserva, repetir devuelve el mismo pedido.
      if (cuerpo == null) {
        if (_sigueEn(enviado)) {
          state = state.copiarCon(error: TextosDelCorreo.noSePudoPedir);
        }
        return;
      }
      idempotencia.cerrar(_formulario, clave: llave);
      if (!_sigueEn(enviado)) return;
      state = EstadoCorreoDelPerfil(
        paso: PasoDelCorreo.codigo,
        correo: destino,
        id: cuerpo.verificacionId,
        destino: cuerpo.destinoEnmascarado,
        reenviarDesde: DateTime.now().add(
          ref.read(esperaParaOtroCorreoProvider),
        ),
      );
    } on DioException catch (e) {
      // Ante la duda (5xx, sin respuesta) la clave se conserva.
      if (_noSeHizo(e)) idempotencia.cerrar(_formulario, clave: llave);
      if (_sigueEn(enviado)) _fallo(errorDeDominio(e));
    }
  }

  Future<void> confirmar(String codigo) async {
    final id = state.id;
    if (id == null || state.enCurso) return;
    final enviado = state = state.copiarCon(enCurso: true, comprobando: true);
    try {
      await DefaultApi(ref.read(dioProvider)).confirmarCorreoDelPerfil(
        confirmacionDeCorreoDelPerfil: ConfirmacionDeCorreoDelPerfil(
          verificacionId: id,
          correo: state.correo,
          codigo: codigo,
        ),
      );
      if (!ref.mounted) return;
      ref.invalidate(correoDeLaCuentaProvider);
      if (!_sigueEn(enviado)) return;
      state = state.copiarCon(paso: PasoDelCorreo.listo);
    } on DioException catch (e) {
      if (_sigueEn(enviado)) _fallo(errorDeDominio(e));
    }
  }

  void otroCorreo() => state = const EstadoCorreoDelPerfil();

  /// `false` si la persona dejó el paso mientras la respuesta venía en camino: ya no le corresponde.
  bool _sigueEn(EstadoCorreoDelPerfil enviado) =>
      ref.mounted && identical(state, enviado);

  void _fallo(Object error) {
    final codigo = error is ErrorDeApi ? error.codigo : null;
    if (codigo == 'AP-CU09-01') {
      state = state.copiarCon(errorDeClave: TextosDelCorreo.claveNoCoincide);
      return;
    }
    state = state.copiarCon(
      error: switch (codigo) {
        'AP-CU09-15' => TextosDelCorreo.noSePuede,
        'AP-CU09-16' => TextosDelCorreo.muchosPedidos,
        'AP-CU09-17' => TextosDelCorreo.yaEsTuCorreo,
        _ =>
          error is ErrorPresentable
              ? error.mensaje
              : TextosDelCorreo.noSePudoVer,
      },
    );
  }
}

final correoDelPerfilProvider =
    NotifierProvider.autoDispose<
      CorreoDelPerfilNotifier,
      EstadoCorreoDelPerfil
    >(CorreoDelPerfilNotifier.new);
