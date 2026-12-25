import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/monto.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/dinero/formatear.dart';
import 'package:aportaya_diseno/moleculas/fila_de_dato.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/organismos/estado_de_tramite.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import '../../dominio/cu11_mis_retiros.dart';
import 'comprobante_de_pago.dart' show fechaYHora;
import 'textos_de_retiro.dart';

/// Cómo se cuenta cada etapa: título, detalle, tono, ícono y en qué paso del camino está.
({
  String titulo,
  String detalle,
  Tono tono,
  IconData icono,
  int paso,
  bool fallo,
})
presentacionDe(EtapaDeRetiro etapa) => switch (etapa) {
  EtapaDeRetiro.solicitado => (
    titulo: TextosDeRetiro.solicitado,
    detalle: TextosDeRetiro.solicitadoDetalle,
    tono: Tono.info,
    icono: IconosDeMarca.enEspera,
    paso: 0,
    fallo: false,
  ),
  EtapaDeRetiro.enProceso => (
    titulo: TextosDeRetiro.enProceso,
    detalle: TextosDeRetiro.enProcesoDetalle,
    tono: Tono.info,
    icono: IconosDeMarca.enEspera,
    paso: 1,
    fallo: false,
  ),
  EtapaDeRetiro.acreditado => (
    titulo: TextosDeRetiro.acreditado,
    detalle: TextosDeRetiro.acreditadoDetalle,
    tono: Tono.ok,
    icono: IconosDeMarca.tramiteListo,
    paso: 3,
    fallo: false,
  ),
  EtapaDeRetiro.rechazado => (
    titulo: TextosDeRetiro.rechazado,
    detalle: TextosDeRetiro.rechazadoDetalle,
    tono: Tono.error,
    icono: IconosDeMarca.tramiteFallido,
    paso: 1,
    fallo: true,
  ),
  EtapaDeRetiro.devuelto => (
    titulo: TextosDeRetiro.devuelto,
    detalle: TextosDeRetiro.devueltoDetalle,
    tono: Tono.aviso,
    icono: IconosDeMarca.reverso,
    paso: 2,
    fallo: true,
  ),
  EtapaDeRetiro.desconocido => (
    titulo: TextosDeRetiro.desconocido,
    detalle: TextosDeRetiro.desconocidoDetalle,
    tono: Tono.aviso,
    icono: IconosDeMarca.enEspera,
    paso: 1,
    fallo: false,
  ),
};

/// Un retiro y en qué está: solicitado, en proceso o acreditado; o por qué no llegó. Muestra el
/// importe y el costo tal como los devolvió el servidor: nada se calcula acá.
class ComprobanteDeRetiro extends StatelessWidget {
  const ComprobanteDeRetiro({super.key, required this.retiro, this.accion});
  final RetiroPropio retiro;

  /// Algo para hacer con el retiro, entre su estado y sus datos.
  final Widget? accion;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final p = presentacionDe(retiro.etapa);
    final cuenta = [
      retiro.entidadFinanciera,
      retiro.enmascarado,
    ].nonNulls.where((s) => s.isNotEmpty).join(' · ');
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Semantics(
          liveRegion: true,
          child: EstadoDeTramite(
            icono: p.icono,
            tono: p.tono,
            titulo: p.titulo,
            detalle: p.detalle,
            extra: FittedBox(
              fit: BoxFit.scaleDown,
              child: Monto(
                monto: retiro.cifraPrincipal,
                moneda: retiro.moneda,
                etiqueta: switch (retiro.etapa) {
                  EtapaDeRetiro.rechazado => TextosDeRetiro.volvio,
                  EtapaDeRetiro.devuelto => TextosDeRetiro.montoDelRetiro,
                  _ => TextosDeRetiro.recibis,
                },
                estilo: Tipo.cifraGrande.copyWith(color: t.text),
              ),
            ),
            pasos: const [
              TextosDeRetiro.pasoSolicitado,
              TextosDeRetiro.pasoEnProceso,
              TextosDeRetiro.pasoAcreditado,
            ],
            pasoActual: p.paso,
            fallo: p.fallo,
          ),
        ),
        const SizedBox(height: Espacio.s5),
        if (accion case final accion?) ...[
          accion,
          const SizedBox(height: Espacio.s4),
        ],
        Tarjeta(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              if (cuenta.isNotEmpty)
                FilaDeDato(etiqueta: TextosDeRetiro.cuenta, valor: cuenta),
              // Un retiro que no salió no costó nada: mostrar el costo haría creer que se cobró.
              if (retiro.etapa != EtapaDeRetiro.rechazado)
                FilaDeDato(
                  etiqueta: TextosDeRetiro.costo,
                  valor: formatearMonto(
                    monto: retiro.costo,
                    moneda: retiro.moneda,
                  ),
                ),
              if (retiro.solicitadoEn case final d?)
                FilaDeDato(
                  etiqueta: TextosDeRetiro.fecha,
                  valor: fechaYHora(d),
                ),
              if (retiro.resueltoEn case final d?)
                FilaDeDato(
                  etiqueta: TextosDeRetiro.resuelto,
                  valor: fechaYHora(d),
                ),
              FilaDeDato(
                etiqueta: TextosDeRetiro.numero,
                valor: retiro.ordenId,
              ),
            ],
          ),
        ),
      ],
    );
  }
}
