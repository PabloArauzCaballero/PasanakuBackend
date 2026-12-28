import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../dominio/errores.dart' show ErrorDeApi;
import '../../../proveedores/idempotencia.dart';
import 'cu09_clave_olvidada.dart';
import 'recuperacion_asistida.dart' show CodigoDeAsistida;
import 'estado_sesion.dart' show mensajeDeError, trazaDeError;

/// Los tres momentos de recuperar la clave: decir quién es, escribir el código con la clave
/// nueva, y listo.
enum PasoDeClaveOlvidada { quien, codigo, lista }

class EstadoClaveOlvidada {
  const EstadoClaveOlvidada({
    this.paso = PasoDeClaveOlvidada.quien,
    this.identificador = '',
    this.pedidoId,
    this.pedidosAnteriores = const [],
    this.reenviarDesde,
    this.minutosDeVigencia = 15,
    this.enviando = false,
    this.reenviado = false,
    this.error,
    this.trazaId,
    this.errorDeClave,
    this.retirosDesde,
  });

  final PasoDeClaveOlvidada paso;
  final String identificador;
  final String? pedidoId;

  /// Los de antes de reenviar, del más nuevo al más viejo: su código puede seguir sirviendo.
  final List<String> pedidosAnteriores;

  /// Antes de esta hora el servidor no manda otro código: el botón espera con un reloj.
  final DateTime? reenviarDesde;

  /// Lo dice el servidor al recibir el pedido.
  final int minutosDeVigencia;
  final bool enviando;
  final bool reenviado;
  final String? error;
  final String? trazaId;

  /// El rechazo que es de la clave nueva, no del código: va en su campo.
  final String? errorDeClave;
  final DateTime? retirosDesde;
}

class ClaveOlvidadaNotifier extends Notifier<EstadoClaveOlvidada> {
  static const _formulario = 'cu09-clave-olvidada';

  @override
  EstadoClaveOlvidada build() => const EstadoClaveOlvidada();

  /// Pide el código. Si se corta la red, reintentar repite el MISMO pedido.
  Future<void> pedir(String identificador) =>
      _pedir(identificador, reenvio: false);

  /// Otro código: es otro pedido, con otro identificador.
  Future<void> reenviar() => _pedir(state.identificador, reenvio: true);

  Future<void> _pedir(String identificador, {required bool reenvio}) async {
    if (state.enviando) return;
    final previo = state;
    final idempotencia = ref.read(idempotenciaProvider.notifier);
    final pedidoId = idempotencia.claveDe(
      _formulario,
      contenido: identificador,
    );
    state = EstadoClaveOlvidada(
      paso: previo.paso,
      identificador: identificador,
      pedidoId: previo.pedidoId,
      pedidosAnteriores: previo.pedidosAnteriores,
      reenviarDesde: previo.reenviarDesde,
      minutosDeVigencia: previo.minutosDeVigencia,
      enviando: true,
    );
    try {
      final pedido = await ref
          .read(claveOlvidadaProvider)
          .pedir(pedidoId: pedidoId, identificador: identificador);
      idempotencia.cerrar(_formulario);
      if (!ref.mounted) return;
      state = EstadoClaveOlvidada(
        paso: PasoDeClaveOlvidada.codigo,
        identificador: identificador,
        pedidoId: pedidoId,
        pedidosAnteriores: [
          if (reenvio) ...[?previo.pedidoId, ...previo.pedidosAnteriores],
        ].take(2).toList(),
        reenviarDesde: DateTime.now().add(pedido.espera),
        minutosDeVigencia: pedido.vigencia.inMinutes,
        reenviado: reenvio,
      );
    } on Object catch (e) {
      if (!ref.mounted) return;
      state = EstadoClaveOlvidada(
        paso: previo.paso,
        identificador: identificador,
        pedidoId: previo.pedidoId,
        pedidosAnteriores: previo.pedidosAnteriores,
        reenviarDesde: previo.reenviarDesde,
        minutosDeVigencia: previo.minutosDeVigencia,
        error: _mensaje(e),
        trazaId: trazaDeError(e),
      );
    }
  }

  Future<void> confirmar({
    required String codigo,
    required String claveNueva,
  }) async {
    final pedidoId = state.pedidoId;
    if (state.enviando || pedidoId == null) return;
    final previo = state;
    EstadoClaveOlvidada con({
      bool enviando = false,
      String? error,
      String? errorDeClave,
      String? trazaId,
    }) => EstadoClaveOlvidada(
      paso: previo.paso,
      identificador: previo.identificador,
      pedidoId: pedidoId,
      pedidosAnteriores: previo.pedidosAnteriores,
      reenviarDesde: previo.reenviarDesde,
      minutosDeVigencia: previo.minutosDeVigencia,
      enviando: enviando,
      error: error,
      errorDeClave: errorDeClave,
      trazaId: trazaId,
    );
    state = con(enviando: true);
    try {
      final desde = await ref
          .read(claveOlvidadaProvider)
          .confirmarConAlguno(
            pedidoId: pedidoId,
            anteriores: previo.pedidosAnteriores,
            codigo: codigo,
            claveNueva: claveNueva,
          );
      if (!ref.mounted) return;
      state = EstadoClaveOlvidada(
        paso: PasoDeClaveOlvidada.lista,
        identificador: previo.identificador,
        retirosDesde: desde,
      );
    } on Object catch (e) {
      if (!ref.mounted) return;
      final esDeLaClave =
          e is ErrorDeApi &&
          (e.codigo == 'AP-CU09-02' || e.codigo == 'AP-CU09-03');
      state = con(
        error: esDeLaClave ? null : _mensaje(e),
        errorDeClave: esDeLaClave ? _mensaje(e) : null,
        trazaId: trazaDeError(e),
      );
    }
  }

  /// El código ya salió por una recuperación con ayuda: falta escribirlo con la clave nueva.
  void continuarCon(CodigoDeAsistida codigo) => state = EstadoClaveOlvidada(
    paso: PasoDeClaveOlvidada.codigo,
    pedidoId: codigo.pedidoId,
    reenviarDesde: DateTime.now().add(codigo.pedido.espera),
    minutosDeVigencia: codigo.pedido.vigencia.inMinutes,
  );

  /// Se equivocó de celular o de correo: vuelve atrás con lo escrito.
  void volverAEmpezar() =>
      state = EstadoClaveOlvidada(identificador: state.identificador);

  static String _mensaje(Object e) => mensajeDeError(
    e,
    mensajeDesconocido: 'No pudimos completar el pedido. Probá de nuevo.',
  );
}

final estadoClaveOlvidadaProvider =
    NotifierProvider.autoDispose<ClaveOlvidadaNotifier, EstadoClaveOlvidada>(
      ClaveOlvidadaNotifier.new,
    );
