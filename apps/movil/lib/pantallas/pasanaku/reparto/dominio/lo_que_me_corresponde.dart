import 'package:aportaya_cliente_grupos/aportaya_cliente_grupos.dart'
    show MiRetiroDeGrupo, MiRetiroDeGrupoEstadoEnum;
import 'package:aportaya_cliente_nucleofinanciero/aportaya_cliente_nucleofinanciero.dart'
    show Reparto, RepartoEstadoEnum, RepartoMotivoDeEsperaEnum, RepartoTipoEnum;

import '../../cobro/dominio/mi_cobro.dart' show Importe;

const rutaDeRepartos = '/pasanaku/repartos';

/// Por qué le corresponde algo.
enum PorQue {
  /// Cobró su turno con menos que la bolsa completa y esto es lo que faltaba.
  completaBolsa,

  /// Se retiró antes de cobrar y vuelve lo que aportó.
  devolucion,
}

/// En qué está. El orden es el de la pantalla: primero lo que todavía falta.
enum EnQueEsta {
  esperaBilletera,
  esperaPlata,
  enCamino,
  esperaAlCierre,
  pagado,
  sinDevolucion;

  bool get falta => index < pagado.index;
}

/// Una cosa que la persona recibe (o no) de un grupo, con su motivo y su estado.
class Corresponde {
  const Corresponde({
    required this.id,
    required this.grupo,
    required this.porQue,
    required this.enQueEsta,
    this.importe,
    this.fecha,
  });
  final String id;

  /// `null` si ningún servicio dijo cómo se llama: la pantalla no lo inventa.
  final String? grupo;
  final PorQue porQue;
  final EnQueEsta enQueEsta;

  /// Exacto si ya se calculó desde el libro; con [EnQueEsta.esperaAlCierre], el máximo.
  final Importe? importe;

  /// Pagado: cuándo entró. Espera al cierre: la última entrega prevista.
  final DateTime? fecha;
}

/// Junta lo que dice `nucleo-financiero` (lo que ya se calculó) con lo que dice `grupos` (los
/// retiros). Un retiro que ya está en el reparto aparece una sola vez, con el importe del libro.
List<Corresponde> loQueCorresponde({
  required List<Reparto> repartos,
  required List<MiRetiroDeGrupo> retiros,
  Map<String, String> nombres = const {},
}) {
  final deRetiros = {for (final r in retiros) r.grupoId: r.grupo};
  final devueltos = {
    for (final r in repartos)
      if (r.tipo == RepartoTipoEnum.DEVOLUCION) r.grupoId,
  };
  final lista = [
    for (final r in repartos)
      Corresponde(
        id: r.repartoId,
        grupo: nombres[r.grupoId] ?? deRetiros[r.grupoId],
        porQue: r.tipo == RepartoTipoEnum.DEVOLUCION
            ? PorQue.devolucion
            : PorQue.completaBolsa,
        enQueEsta: _enQueEsta(r),
        importe: Importe(monto: r.monto.monto, moneda: r.monto.moneda.value),
        fecha: r.pagadoEn,
      ),
    for (final r in retiros)
      if (!devueltos.contains(r.grupoId))
        Corresponde(
          id: r.solicitudId,
          grupo: r.grupo,
          porQue: PorQue.devolucion,
          enQueEsta: switch (r.estado) {
            MiRetiroDeGrupoEstadoEnum.ESPERA_AL_CIERRE =>
              EnQueEsta.esperaAlCierre,
            MiRetiroDeGrupoEstadoEnum.EN_REPARTO => EnQueEsta.enCamino,
            MiRetiroDeGrupoEstadoEnum.SIN_DEVOLUCION => EnQueEsta.sinDevolucion,
          },
          importe: r.estimado == null
              ? null
              : Importe(
                  monto: r.estimado!.monto,
                  moneda: r.estimado!.moneda.value,
                ),
          fecha: r.desde,
        ),
  ];
  // Orden estable: dentro de cada estado queda el del servidor, lo más nuevo primero.
  return [
    for (final e in EnQueEsta.values) ...lista.where((c) => c.enQueEsta == e),
  ];
}

EnQueEsta _enQueEsta(Reparto r) {
  if (r.estado == RepartoEstadoEnum.PAGADO) return EnQueEsta.pagado;
  return switch (r.motivoDeEspera) {
    RepartoMotivoDeEsperaEnum.SIN_BILLETERA => EnQueEsta.esperaBilletera,
    RepartoMotivoDeEsperaEnum.SIN_PLATA_EN_EL_GRUPO => EnQueEsta.esperaPlata,
    _ => EnQueEsta.enCamino,
  };
}
