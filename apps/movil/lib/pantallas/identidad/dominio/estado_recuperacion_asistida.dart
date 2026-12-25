import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../dominio/errores.dart' show ErrorDeApi;
import '../../../proveedores/idempotencia.dart';
import 'estado_sesion.dart' show mensajeDeError, trazaDeError;
import 'recuperacion_asistida.dart';

/// Los momentos del pedido: de quién es la cuenta, el código del correo nuevo, las fotos, y
/// seguirlo hasta que se habilite.
enum PasoAsistido { abriendo, datos, codigo, fotos, seguimiento }

class EstadoAsistida {
  const EstadoAsistida({
    this.paso = PasoAsistido.abriendo,
    this.pedidoId,
    this.pedido,
    this.seguimiento,
    this.correoNuevo = '',
    this.enviando = false,
    this.subiendo,
    this.error,
    this.trazaId,
  });

  final PasoAsistido paso;
  final String? pedidoId;
  final PedidoAsistido? pedido;
  final SeguimientoAsistido? seguimiento;
  final String correoNuevo;
  final bool enviando;

  /// La foto que se está mandando ahora.
  final FotoDeRecuperacion? subiendo;
  final String? error;
  final String? trazaId;

  Set<FotoDeRecuperacion> get fotos => seguimiento?.fotos ?? const {};
  bool get fotosCompletas => fotos.length == FotoDeRecuperacion.values.length;
  bool get ocupado => enviando || subiendo != null;

  EstadoAsistida con({
    PasoAsistido? paso,
    String? pedidoId,
    PedidoAsistido? pedido,
    SeguimientoAsistido? seguimiento,
    String? correoNuevo,
    bool enviando = false,
    FotoDeRecuperacion? subiendo,
    String? error,
    String? trazaId,
  }) => EstadoAsistida(
    paso: paso ?? this.paso,
    pedidoId: pedidoId ?? this.pedidoId,
    pedido: pedido ?? this.pedido,
    seguimiento: seguimiento ?? this.seguimiento,
    correoNuevo: correoNuevo ?? this.correoNuevo,
    enviando: enviando,
    subiendo: subiendo,
    error: error,
    trazaId: trazaId,
  );
}

class AsistidaNotifier extends Notifier<EstadoAsistida> {
  static const _formulario = 'cu09-recuperacion-asistida';
  RecuperacionConAyuda get _ayuda => ref.read(recuperacionConAyudaProvider);

  @override
  EstadoAsistida build() {
    Future<void>.microtask(retomar);
    return const EstadoAsistida();
  }

  /// Si este teléfono ya tenía un pedido, sigue por donde iba.
  Future<void> retomar() async {
    final guardado = await _ayuda.guardado();
    if (!ref.mounted) return;
    if (guardado == null) {
      state = const EstadoAsistida(paso: PasoAsistido.datos);
      return;
    }
    state = EstadoAsistida(
      paso: PasoAsistido.seguimiento,
      pedido: guardado,
      seguimiento: state.seguimiento,
      enviando: true,
    );
    await actualizar();
  }

  Future<void> actualizar() => _hacer(() async {
    final s = await _ayuda.consultar(state.pedido!);
    return state.con(
      seguimiento: s,
      paso: s.estado == 'FOTOS_PENDIENTES'
          ? PasoAsistido.fotos
          : PasoAsistido.seguimiento,
    );
  });

  Future<void> pedir(
    String identificador,
    String correoNuevo, {
    bool perdioAutenticador = false,
  }) => _hacer(() async {
    final idempotencia = ref.read(idempotenciaProvider.notifier);
    final id = idempotencia.claveDe(
      _formulario,
      contenido: '$identificador|$correoNuevo|$perdioAutenticador',
    );
    await _ayuda.pedir(
      pedidoId: id,
      identificador: identificador,
      correoNuevo: correoNuevo,
      perdioAutenticador: perdioAutenticador,
    );
    idempotencia.cerrar(_formulario);
    return state.con(
      paso: PasoAsistido.codigo,
      pedidoId: id,
      correoNuevo: correoNuevo,
    );
  });

  Future<void> confirmarCorreo(String codigo) => _hacer(() async {
    final pedido = await _ayuda.confirmarCorreo(state.pedidoId!, codigo);
    return state.con(paso: PasoAsistido.fotos, pedido: pedido);
  });

  Future<void> subir(FotoDeRecuperacion cara, String ruta) async {
    if (state.ocupado) return;
    state = state.con(subiendo: cara);
    await _hacer(
      () async => state.con(
        seguimiento: await _ayuda.subirFoto(state.pedido!, cara, ruta),
      ),
      yaMarcado: true,
    );
  }

  Future<void> enviar() => _hacer(
    () async => state.con(
      paso: PasoAsistido.seguimiento,
      seguimiento: await _ayuda.enviar(state.pedido!),
    ),
  );

  /// El código para elegir la clave. `null` si no se pudo: el motivo queda en el estado.
  Future<CodigoDeAsistida?> pedirCodigo() async {
    CodigoDeAsistida? codigo;
    await _hacer(() async {
      codigo = await _ayuda.pedirCodigo(state.pedido!);
      return state.con();
    });
    return codigo;
  }

  /// Vuelve a los datos con otro correo, o empieza un pedido nuevo después de uno cerrado.
  Future<void> empezarDeNuevo() async {
    await _ayuda.olvidar();
    if (!ref.mounted) return;
    state = const EstadoAsistida(paso: PasoAsistido.datos);
  }

  Future<void> _hacer(
    Future<EstadoAsistida> Function() acto, {
    bool yaMarcado = false,
  }) async {
    if (!yaMarcado) state = state.con(enviando: true);
    try {
      final siguiente = await acto();
      if (ref.mounted) state = siguiente;
    } on Object catch (e) {
      if (!ref.mounted) return;
      // El pedido ya no existe para el servidor: guardarlo dejaría a la persona sin salida.
      if (e is ErrorDeApi && e.codigo == 'AP-CU09-15') await _ayuda.olvidar();
      if (!ref.mounted) return;
      state = state.con(
        error: mensajeDeError(
          e,
          mensajeDesconocido: 'No pudimos completar el pedido. Probá de nuevo.',
        ),
        trazaId: trazaDeError(e),
      );
    }
  }
}

final asistidaProvider =
    NotifierProvider.autoDispose<AsistidaNotifier, EstadoAsistida>(
      AsistidaNotifier.new,
    );
