import 'package:aportaya_cliente_cumplimiento/aportaya_cliente_cumplimiento.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../dominio/cliente.dart';
import '../../proveedores/sesion.dart';

/// En qué está el reclamo, en palabras de la persona. «Respondido» no dice si fue a favor:
/// eso lo dice [resultadoDelReclamo].
({String texto, Tono tono}) estadoDelReclamo(MiReclamoEstadoEnum e) =>
    switch (e) {
      MiReclamoEstadoEnum.INGRESADO => (texto: 'Recibido', tono: Tono.info),
      MiReclamoEstadoEnum.EN_ANALISIS => (
        texto: 'Lo estamos analizando',
        tono: Tono.info,
      ),
      MiReclamoEstadoEnum.RESPONDIDO => (texto: 'Respondido', tono: Tono.ok),
      MiReclamoEstadoEnum.CERRADO => (texto: 'Cerrado', tono: Tono.neutro),
      MiReclamoEstadoEnum.ELEVADO => (
        texto: 'En segunda instancia',
        tono: Tono.aviso,
      ),
    };

String resultadoDelReclamo(MiReclamoResultadoEnum r) => switch (r) {
  MiReclamoResultadoEnum.FAVORABLE => 'A tu favor',
  MiReclamoResultadoEnum.PARCIAL => 'En parte a tu favor',
  MiReclamoResultadoEnum.DESFAVORABLE => 'No fue a tu favor',
  MiReclamoResultadoEnum.DESISTIDO => 'Lo retiraste',
};

/// CU-52 · los reclamos de la persona (`GET /reclamos/propios`), el más nuevo primero.
/// De quién son lo resuelve el servidor por la sesión.
class MisReclamos extends AsyncNotifier<PaginaDeMisReclamos> {
  @override
  Future<PaginaDeMisReclamos> build() {
    ref.watch(generacionDeSesionProvider);
    return _pedir();
  }

  Future<PaginaDeMisReclamos> _pedir([PaginaDeMisReclamos? tras]) async {
    try {
      final r = await DefaultApi(ref.read(dioProvider)).listarMisReclamos(
        despuesDeFecha: tras?.proximaFecha,
        despuesDeId: tras?.proximoId,
      );
      return r.data!;
    } on Object catch (e) {
      throw errorDeDominio(e);
    }
  }

  /// Agrega la página siguiente sin repetir; lo cargado se conserva si falla.
  Future<void> cargarMas() async {
    final actual = state.value;
    if (actual?.proximoId == null) return;
    final mas = await _pedir(actual);
    // Si mientras tanto se actualizó la lista, esta página ya no le sigue.
    if (!ref.mounted || !identical(state.value, actual)) return;
    final vistos = {for (final r in actual!.items) r.reclamoId};
    state = AsyncData(
      PaginaDeMisReclamos(
        items: [
          ...actual.items,
          ...mas.items.where((r) => !vistos.contains(r.reclamoId)),
        ],
        proximaFecha: mas.proximaFecha,
        proximoId: mas.proximoId,
      ),
    );
  }
}

final misReclamosProvider =
    AsyncNotifierProvider.autoDispose<MisReclamos, PaginaDeMisReclamos>(
      MisReclamos.new,
    );
