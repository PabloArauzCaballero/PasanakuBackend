import 'package:aportaya_cliente_cumplimiento/aportaya_cliente_cumplimiento.dart';
import 'package:aportaya_diseno/atomos/chip_estado.dart';
import 'package:aportaya_diseno/atomos/fecha.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/dinero/formatear.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import 'mis_reclamos.dart';
import 'reclamo_propio.dart';
import 'textos_del_reclamo.dart';

/// Un reclamo propio entero: no hay otra pantalla con más. Los plazos y si se pasaron los
/// dice el servidor; la app no calcula ninguno.
class TarjetaDeReclamo extends StatelessWidget {
  const TarjetaDeReclamo({super.key, required this.reclamo});
  final MiReclamo reclamo;

  static String _dia(DateTime d) =>
      Fecha.formatear(d.toUtc().toIso8601String(), conHora: false);

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final r = reclamo;
    final estado = estadoDelReclamo(r.estado);
    final monto = r.montoReclamado;
    final respuesta = r.respuesta;
    final motivo =
        categoriasDeReclamo[CategoriaDeReclamo.values.byName(r.categoria.name)];
    const aire = SizedBox(height: Espacio.s2);
    return Tarjeta(
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Text(
            motivo ?? r.producto,
            style: Tipo.cuerpoFuerte.copyWith(color: t.text),
          ),
          const SizedBox(height: Espacio.s1),
          Text(
            '${r.codigo} · ${r.producto}',
            style: Tipo.cuerpoChico.copyWith(color: t.text2),
          ),
          aire,
          Wrap(
            spacing: Espacio.s2,
            runSpacing: Espacio.s1,
            children: [
              ChipEstado(texto: estado.texto, tono: estado.tono),
              if (r.resultado case final x?)
                ChipEstado(texto: resultadoDelReclamo(x), tono: Tono.neutro),
            ],
          ),
          aire,
          Text(r.descripcion, style: Tipo.cuerpo.copyWith(color: t.text)),
          aire,
          _Renglon(
            etiqueta: TextosDelReclamo.ingresado,
            valor: _dia(r.fechaIngreso),
          ),
          if (monto != null && r.moneda != null)
            _Renglon(
              etiqueta: TextosDelReclamo.importe,
              valor: formatearMonto(monto: monto, moneda: r.moneda!.value),
            ),
          if (r.fechaRespuesta case final f?)
            _Renglon(etiqueta: TextosDelReclamo.respondido, valor: _dia(f))
          else if (!r.vencido)
            _Renglon(
              etiqueta: TextosDelReclamo.plazo,
              valor: _dia(r.limiteVigente),
            ),
          if (r.prorrogado && r.fechaRespuesta == null && !r.vencido)
            Text(
              TextosDelReclamo.prorrogado,
              style: Tipo.cuerpoChico.copyWith(color: t.text2),
            ),
          if (respuesta != null && respuesta.isNotEmpty) ...[
            aire,
            Alerta(
              titulo: TextosDelReclamo.respuesta,
              detalle: respuesta,
              tono: Tono.neutro,
            ),
          ],
          if (r.vencido) ...[
            aire,
            const Alerta(
              titulo: TextosDelReclamo.vencidoTitulo,
              detalle: TextosDelReclamo.vencido,
              tono: Tono.aviso,
            ),
          ],
        ],
      ),
    );
  }
}

/// Un dato en una línea. No es `FilaDeDato`: esa es para huellas que se copian.
class _Renglon extends StatelessWidget {
  const _Renglon({required this.etiqueta, required this.valor});
  final String etiqueta;
  final String valor;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    return Padding(
      padding: const EdgeInsets.only(bottom: Espacio.s1),
      child: Text.rich(
        TextSpan(
          text: '$etiqueta ',
          children: [
            TextSpan(
              text: valor,
              style: TextStyle(color: t.text, fontWeight: FontWeight.w600),
            ),
          ],
        ),
        style: Tipo.cuerpoChico.copyWith(color: t.text2),
      ),
    );
  }
}
