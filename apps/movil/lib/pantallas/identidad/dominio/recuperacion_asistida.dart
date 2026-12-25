import 'dart:convert';

import 'package:aportaya_cliente_identidad/aportaya_cliente_identidad.dart';
import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:image_picker/image_picker.dart' show XFile;

import '../../../dominio/cliente.dart';
import '../../../dominio/errores.dart' show ErrorDeRed;
import '../../../proveedores/sesion.dart';
import 'cu09_clave_olvidada.dart' show PedidoDeClave;

enum FotoDeRecuperacion {
  anverso('ANVERSO'),
  reverso('REVERSO'),
  selfie('SELFIE');

  const FotoDeRecuperacion(this.valorApi);
  final String valorApi;
}

/// El pedido abierto en este teléfono; solo con la credencial se lo puede seguir.
class PedidoAsistido {
  const PedidoAsistido({required this.id, required this.credencial});
  final String id;
  final String credencial;
}

class SeguimientoAsistido {
  const SeguimientoAsistido({
    required this.estado,
    required this.fotos,
    this.habilitadaDesde,
  });
  final String estado;
  final Set<FotoDeRecuperacion> fotos;
  final DateTime? habilitadaDesde;
}

class CodigoDeAsistida {
  const CodigoDeAsistida({required this.pedidoId, required this.pedido});
  final String pedidoId;
  final PedidoDeClave pedido;
}

/// CU-09 §4b · quien perdió el teléfono o el correo recupera su cuenta con revisión de identidad.
class RecuperacionConAyuda {
  RecuperacionConAyuda(this._ref);
  final Ref _ref;
  static const _clave = 'recuperacion-asistida';
  CuentaApi get _api => CuentaApi(_ref.read(dioProvider));

  Future<PedidoAsistido?> guardado() async {
    final crudo = await _ref.read(almacenSeguroProvider).leer(_clave);
    if (crudo == null) return null;
    try {
      final j = jsonDecode(crudo) as Map<String, dynamic>;
      final (id, cred) = (j['id'] as String, j['credencial'] as String);
      return PedidoAsistido(id: id, credencial: cred);
    } on Object {
      return null;
    }
  }

  Future<void> olvidar() => _ref.read(almacenSeguroProvider).borrar(_clave);

  Future<PedidoDeClave> pedir({
    required String pedidoId,
    required String identificador,
    required String correoNuevo,
    required bool perdioAutenticador,
  }) => _conErrores(() async {
    final porCorreo = identificador.contains('@');
    final r = await _api.pedirRecuperacionAsistida(
      entradaPedidoDeRecuperacionAsistida: EntradaPedidoDeRecuperacionAsistida(
        pedidoId: pedidoId,
        telefonoE164: porCorreo ? null : identificador,
        correo: porCorreo ? identificador : null,
        correoNuevo: correoNuevo,
        perdioAutenticador: perdioAutenticador,
      ),
    );
    final s = _dato(r.data);
    return PedidoDeClave(
      vigencia: Duration(seconds: s.vigenciaSegundos),
      espera: Duration(seconds: s.esperaParaReenviarSegundos),
    );
  });

  Future<PedidoAsistido> confirmarCorreo(String id, String codigo) =>
      _conErrores(() async {
        final r = await _api.confirmarCorreoDeRecuperacion(
          id: id,
          entradaCodigoDeRecuperacion: EntradaCodigoDeRecuperacion(
            codigo: codigo,
          ),
        );
        final credencial = _dato(r.data).credencial;
        await _ref
            .read(almacenSeguroProvider)
            .guardar(_clave, jsonEncode({'id': id, 'credencial': credencial}));
        return PedidoAsistido(id: id, credencial: credencial);
      });

  Future<SeguimientoAsistido> subirFoto(
    PedidoAsistido p,
    FotoDeRecuperacion cara,
    String ruta,
  ) => _conErrores(() async {
    final bytes = await XFile(ruta).readAsBytes();
    // El cliente generado no manda el cuerpo de un multipart (igual que en `cu02_subir_foto`).
    final r = await _ref
        .read(dioProvider)
        .post<Map<String, dynamic>>(
          '/cuenta/recuperacion-asistida/${p.id}/fotos',
          data: FormData.fromMap({
            'cara': cara.valorApi,
            'archivo': MultipartFile.fromBytes(bytes, filename: 'foto.jpg'),
          }),
          options: Options(
            headers: {'Credencial-De-Recuperacion': p.credencial},
          ),
        );
    return _seguimiento(EstadoDeRecuperacionAsistida.fromJson(_dato(r.data)));
  });

  Future<SeguimientoAsistido> enviar(PedidoAsistido p) => _conErrores(
    () async => _seguimiento(
      _dato(
        (await _api.enviarRecuperacionAsistida(
          id: p.id,
          credencialDeRecuperacion: p.credencial,
        )).data,
      ),
    ),
  );

  Future<SeguimientoAsistido> consultar(PedidoAsistido p) => _conErrores(
    () async => _seguimiento(
      _dato(
        (await _api.consultarRecuperacionAsistida(
          id: p.id,
          credencialDeRecuperacion: p.credencial,
        )).data,
      ),
    ),
  );

  Future<CodigoDeAsistida> pedirCodigo(PedidoAsistido p) =>
      _conErrores(() async {
        final r = await _api.pedirCodigoDeRecuperacionAsistida(
          id: p.id,
          credencialDeRecuperacion: p.credencial,
        );
        final s = _dato(r.data);
        return CodigoDeAsistida(
          pedidoId: s.pedidoId,
          pedido: PedidoDeClave(
            vigencia: Duration(seconds: s.vigenciaSegundos),
            espera: Duration(seconds: s.esperaParaReenviarSegundos),
          ),
        );
      });

  /// Con sesión: desde cuándo podría entrar quien pidió MI cuenta. `null` si nadie.
  Future<DateTime?> enEspera() => _conErrores(
    () async =>
        (await _api.consultarRecuperacionEnEspera()).data?.habilitadaDesde,
  );

  /// `true` si no se canceló: era la segunda vez y lo resuelve el equipo.
  Future<bool> frenar() => _conErrores(() async {
    final r = await _api.frenarRecuperacionAsistida();
    return _dato(r.data).pasoAlEquipo ?? false;
  });

  static SeguimientoAsistido _seguimiento(EstadoDeRecuperacionAsistida e) =>
      SeguimientoAsistido(
        estado: e.estado.value,
        fotos: {
          for (final f in FotoDeRecuperacion.values)
            if (e.fotos.any((x) => x.value == f.valorApi)) f,
        },
        habilitadaDesde: e.habilitadaDesde,
      );

  static T _dato<T>(T? valor) => valor ?? (throw ErrorDeRed());

  static Future<T> _conErrores<T>(Future<T> Function() acto) async {
    try {
      return await acto();
    } on DioException catch (e) {
      throw errorDeDominio(e);
    }
  }
}

final recuperacionConAyudaProvider = Provider<RecuperacionConAyuda>(
  RecuperacionConAyuda.new,
);
