import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/monto.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/dinero/formatear.dart';
import 'package:aportaya_diseno/moleculas/fila_de_dato.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/organismos/estado_de_tramite.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import '../../dominio/cu12_pagar_qr.dart';
import 'textos_de_pago.dart';

/// El comprobante del pago: a quién, cuánto, cuándo, con qué número y qué saldo quedó. Solo se
/// dibuja con la respuesta del servidor en la mano; es lo que se le muestra a quien cobra.
class ComprobanteDePagoVista extends StatelessWidget {
  const ComprobanteDePagoVista({super.key, required this.pago});
  final ComprobanteDePago pago;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final quien =
        pago.nombreDelNegocio ??
        '${TextosDePago.cuentaDelNegocio.toLowerCase()} ${pago.cuentaEnmascarada}';
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Semantics(
          liveRegion: true,
          child: EstadoDeTramite(
            icono: IconosDeMarca.tramiteListo,
            tono: Tono.ok,
            titulo: TextosDePago.pagado,
            detalle: TextosDePago.pagadoA(quien),
            extra: FittedBox(
              fit: BoxFit.scaleDown,
              child: Monto(
                monto: pago.monto,
                moneda: pago.moneda,
                etiqueta: TextosDePago.importe,
                estilo: Tipo.cifraGrande.copyWith(color: t.text),
              ),
            ),
          ),
        ),
        const SizedBox(height: Espacio.s5),
        Tarjeta(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              FilaDeDato(
                etiqueta: TextosDePago.fecha,
                valor: fechaYHora(pago.recibidoEn),
              ),
              if (pago.nombreDelNegocio != null)
                FilaDeDato(
                  etiqueta: TextosDePago.cuentaDelNegocio,
                  valor: pago.cuentaEnmascarada,
                ),
              if (pago.concepto case final concepto?)
                FilaDeDato(etiqueta: TextosDePago.concepto, valor: concepto),
              FilaDeDato(
                etiqueta: TextosDePago.saldoDespues,
                valor: formatearMonto(
                  monto: pago.saldoDespues,
                  moneda: pago.moneda,
                ),
              ),
              FilaDeDato(
                etiqueta: TextosDePago.numero,
                valor: pago.transaccionId,
              ),
            ],
          ),
        ),
      ],
    );
  }
}

/// `25/12/2026 · 14:05`, en la hora del teléfono.
String fechaYHora(DateTime instante) {
  final l = instante.toLocal();
  String dos(int n) => n.toString().padLeft(2, '0');
  return '${dos(l.day)}/${dos(l.month)}/${l.year} · ${dos(l.hour)}:${dos(l.minute)}';
}
