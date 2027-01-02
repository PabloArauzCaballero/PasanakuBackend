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
    this.errorDeClave,
    this.error,
    this.reenviarDesde,
  });

  final PasoDelCorreo paso;
  final String correo;
  final String? id;
  final String destino;
  final bool enCurso;
  final String? errorDeClave;
  final String? error;
  final DateTime? reenviarDesde;

  EstadoCorreoDelPerfil copiarCon({
    PasoDelCorreo? paso,
    bool enCurso = false,
    String? errorDeClave,
    String? error,
  }) => EstadoCorreoDelPerfil(
    paso: paso ?? this.paso,
    correo: correo,
    id: id,
    destino: destino,
    enCurso: enCurso,
    errorDeClave: errorDeClave,
    error: error,
    reenviarDesde: reenviarDesde,
  );
}

/// CU-09 §6 · agregar o cambiar el correo: clave actual, código al correo nuevo y listo.
class CorreoDelPerfilNotifier extends Notifier<EstadoCorreoDelPerfil> {
  static const _formulario = 'cu09-correo-del-perfil';

  @override
  EstadoCorreoDelPerfil build() => const EstadoCorreoDelPerfil();

  Future<void> pedir(String correo, String clave) async {
    if (state.enCurso) return;
    final idempotencia = ref.read(idempotenciaProvider.notifier);
    state = state.copiarCon(enCurso: true);
    try {
      final r = await DefaultApi(ref.read(dioProvider))
          .pedirCodigoDeCorreoDelPerfil(
            idempotencyKey: idempotencia.claveDe(_formulario),
            solicitudDeCorreoDelPerfil: SolicitudDeCorreoDelPerfil(
              correo: correo.trim(),
              claveActual: clave,
            ),
          );
      idempotencia.cerrar(_formulario);
      if (!ref.mounted) return;
      state = EstadoCorreoDelPerfil(
        paso: PasoDelCorreo.codigo,
        correo: correo.trim(),
        id: r.data!.verificacionId,
        destino: r.data!.destinoEnmascarado,
        reenviarDesde: DateTime.now().add(
          ref.read(esperaParaOtroCorreoProvider),
        ),
      );
    } on DioException catch (e) {
      if (e.response != null) idempotencia.cerrar(_formulario);
      _fallo(errorDeDominio(e));
    }
  }

  Future<void> confirmar(String codigo) async {
    final id = state.id;
    if (id == null || state.enCurso) return;
    state = state.copiarCon(enCurso: true);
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
      state = state.copiarCon(paso: PasoDelCorreo.listo);
    } on DioException catch (e) {
      _fallo(errorDeDominio(e));
    }
  }

  void otroCorreo() => state = const EstadoCorreoDelPerfil();

  void _fallo(Object error) {
    if (!ref.mounted) return;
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
