import 'package:aportaya_cliente_aportes/aportaya_cliente_aportes.dart';
import 'package:aportaya_diseno/atomos/chip_estado.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moviles/celebracion_de_exito.dart';
import 'package:aportaya_diseno/organismos/estado_de_tramite.dart';
import 'package:flutter/material.dart';

import 'textos.dart';

/// El aporte ya registrado: qué pasó y en qué estado quedó la obligación, en palabras. Antes se
/// mostraba el nombre del enum («PAGADO») y «misma clave», que no le dicen nada a nadie.
class AporteRegistrado extends StatelessWidget {
  const AporteRegistrado({super.key, required this.resultado});

  final SalidaCobro resultado;

  @override
  Widget build(BuildContext context) {
    return EstadoDeTramite(
      icono: IconosDeMarca.tramiteListo,
      tono: Tono.ok,
      titulo: TextosPasanaku.aporteConfirmado,
      // La idempotencia dicha en cristiano: un reintento no cobra dos veces.
      detalle: resultado.esNuevo ? null : TextosPasanaku.pagoYaRegistrado,
      // H5.S2.M8: el tilde se dibuja solo la primera vez. Un reintento que el servidor
      // reconoce («ya estaba registrado») no celebra de nuevo un pago que ya ocurrió.
      // El confeti solo con el cobro CONFIRMADO por el servidor (pagado o pago parcial): un
      // aporte nuevo que quedó pendiente se registra, pero no se festeja (regla 91.3).
      marca: resultado.esNuevo
          ? CelebracionDeExito(
              etiqueta: TextosPasanaku.aporteConfirmado,
              confeti: _cobroConfirmado(resultado.estadoObligacion),
            )
          : null,
      extra: ChipEstado(
        texto: _estadoDeObligacion(resultado.estadoObligacion),
        tono: _tonoDeObligacion(resultado.estadoObligacion),
      ),
    );
  }
}

bool _cobroConfirmado(SalidaCobroEstadoObligacionEnum e) =>
    e == SalidaCobroEstadoObligacionEnum.PAGADO ||
    e == SalidaCobroEstadoObligacionEnum.PAGADO_PARCIAL;

String _estadoDeObligacion(SalidaCobroEstadoObligacionEnum e) => switch (e) {
  SalidaCobroEstadoObligacionEnum.PENDIENTE => 'Pendiente',
  SalidaCobroEstadoObligacionEnum.PAGADO_PARCIAL => 'Pago parcial',
  SalidaCobroEstadoObligacionEnum.PAGADO => 'Pagado',
  SalidaCobroEstadoObligacionEnum.EN_MORA => 'En mora',
  SalidaCobroEstadoObligacionEnum.VENCIDO => 'Vencida',
};

Tono _tonoDeObligacion(SalidaCobroEstadoObligacionEnum e) => switch (e) {
  SalidaCobroEstadoObligacionEnum.PAGADO => Tono.ok,
  SalidaCobroEstadoObligacionEnum.PAGADO_PARCIAL => Tono.info,
  SalidaCobroEstadoObligacionEnum.PENDIENTE => Tono.neutro,
  SalidaCobroEstadoObligacionEnum.EN_MORA ||
  SalidaCobroEstadoObligacionEnum.VENCIDO => Tono.aviso,
};
