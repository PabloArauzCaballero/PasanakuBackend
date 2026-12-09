import 'package:aportaya_cliente_aportes/aportaya_cliente_aportes.dart';
import 'package:aportaya_diseno/atomos/chip_estado.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moviles/celebracion_de_exito.dart';
import 'package:aportaya_diseno/organismos/estado_de_tramite.dart';
import 'package:flutter/material.dart';

import 'package:aportaya_diseno/dinero/formatear.dart';

import 'textos.dart';

/// El aporte ya registrado: qué pasó y en qué estado quedó la obligación, en palabras. Antes se
/// mostraba el nombre del enum («PAGADO») y «misma clave», que no le dicen nada a nadie.
class AporteRegistrado extends StatefulWidget {
  const AporteRegistrado({super.key, required this.resultado});

  final SalidaCobro resultado;

  /// El confeti es solo para un éxito de dinero CONFIRMADO por el servidor (regla 91.3): la
  /// obligación vuelve `PAGADO` y el aporte es nuevo. Un reintento idempotente (`esNuevo`
  /// falso), un pago parcial o uno pendiente de la pasarela no celebran.
  static bool celebra(SalidaCobro r) =>
      r.esNuevo && r.estadoObligacion == SalidaCobroEstadoObligacionEnum.PAGADO;

  @override
  State<AporteRegistrado> createState() => _AporteRegistradoState();
}

class _AporteRegistradoState extends State<AporteRegistrado> {
  @override
  void initState() {
    super.initState();
    if (!AporteRegistrado.celebra(widget.resultado)) return;
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!mounted) return;
      showDialog<void>(
        context: context,
        barrierDismissible: false,
        barrierColor: Colors.transparent,
        builder: (contexto) => Dialog(
          backgroundColor: Colors.transparent,
          elevation: 0,
          child: CelebracionDeExito(
            etiqueta: TextosPasanaku.aporteConfirmado,
            confeti: true,
            onCompleto: () => Navigator.of(contexto).pop(),
          ),
        ),
      );
    });
  }

  @override
  Widget build(BuildContext context) {
    final resultado = widget.resultado;
    final estado = resultado.estadoObligacion;
    final confirmado = estado == SalidaCobroEstadoObligacionEnum.PAGADO;
    final parcial = estado == SalidaCobroEstadoObligacionEnum.PAGADO_PARCIAL;
    return EstadoDeTramite(
      // Solo `PAGADO` del servidor dice que está pagado: lo demás es una espera dicha como tal.
      icono: confirmado ? IconosDeMarca.tramiteListo : IconosDeMarca.enEspera,
      tono: confirmado ? Tono.ok : Tono.info,
      titulo: confirmado
          ? TextosPasanaku.aporteConfirmado
          : parcial
          ? TextosPasanaku.aporteParcial
          : TextosPasanaku.aporteEnProceso,
      // La idempotencia dicha en cristiano: un reintento no cobra dos veces.
      detalle: confirmado
          ? (resultado.esNuevo ? null : TextosPasanaku.pagoYaRegistrado)
          : parcial
          ? TextosPasanaku.aporteParcialDetalle(
              formatearMonto(
                monto: resultado.pendiente.monto,
                moneda: resultado.pendiente.moneda.value,
              ),
            )
          : TextosPasanaku.aporteEnProcesoDetalle,
      extra: ChipEstado(
        texto: _estadoDeObligacion(estado),
        tono: _tonoDeObligacion(estado),
      ),
      pasos: confirmado
          ? const []
          : const [
              TextosPasanaku.pasoPedidoRegistrado,
              TextosPasanaku.pasoConfirmaLaPasarela,
              TextosPasanaku.pasoAporteAcreditado,
            ],
      pasoActual: 1,
    );
  }
}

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
