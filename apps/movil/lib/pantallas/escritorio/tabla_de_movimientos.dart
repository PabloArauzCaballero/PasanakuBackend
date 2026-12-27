import 'package:aportaya_cliente_nucleofinanciero/aportaya_cliente_nucleofinanciero.dart';
import '../../dominio/dia_boliviano.dart';
import 'package:aportaya_diseno/atomos/fecha.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/monto.dart';
import 'package:aportaya_diseno/dinero/formatear.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import '../soporte/tickets/ayuda_con_movimiento.dart';

/// Los movimientos de la billetera como tabla, para la web de escritorio (H7): fecha,
/// concepto, sentido e importe en columnas alineadas, el importe a la derecha con cifras
/// tabulares para comparar de un vistazo. En el celular siguen siendo filas apiladas.
///
/// El sentido va con palabra e ícono, no solo con el signo o el color (regla 95.4.6). Los
/// datos son los mismos que la fila del celular: el contrato solo dice el sentido, así que
/// la tabla tampoco adivina un tipo por la glosa.
class TablaDeMovimientos extends StatelessWidget {
  const TablaDeMovimientos({super.key, required this.movimientos});

  final List<MovimientoBilletera> movimientos;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final encabezado = Tipo.etiqueta.copyWith(color: t.text3);
    final separador = BoxDecoration(
      border: Border(
        bottom: BorderSide(color: t.border, width: Borde.fino),
      ),
    );
    Widget celda(Widget hijo, {bool derecha = false}) => Padding(
      padding: const EdgeInsets.symmetric(
        vertical: Espacio.s3,
        horizontal: Espacio.s2,
      ),
      child: Align(
        alignment: derecha ? Alignment.centerRight : Alignment.centerLeft,
        child: hijo,
      ),
    );
    return Table(
      columnWidths: const {
        0: IntrinsicColumnWidth(),
        1: FlexColumnWidth(),
        2: IntrinsicColumnWidth(),
        3: IntrinsicColumnWidth(),
      },
      defaultVerticalAlignment: TableCellVerticalAlignment.middle,
      children: [
        TableRow(
          decoration: separador,
          children: [
            for (final (i, titulo) in const [
              'Fecha',
              'Concepto',
              'Sentido',
              'Importe',
            ].indexed)
              celda(
                Semantics(header: true, child: Text(titulo, style: encabezado)),
                derecha: i == 3,
              ),
          ],
        ),
        for (final m in movimientos) _fila(context, m, separador, celda),
      ],
    );
  }

  TableRow _fila(
    BuildContext context,
    MovimientoBilletera m,
    BoxDecoration separador,
    Widget Function(Widget, {bool derecha}) celda,
  ) {
    final t = Tokens.of(context);
    final entra = m.sentido == MovimientoBilleteraSentidoEnum.CREDITO;
    final crudo = m.monto.monto;
    final absoluto = crudo.startsWith('-') ? crudo.substring(1) : crudo;
    final cifra = Tipo.cuerpoFuerte.copyWith(
      color: t.text,
      fontFeatures: const [FontFeature.tabularFigures()],
    );
    final hablado =
        '${_fecha(m.registradoEn)}, ${m.descripcion ?? m.glosa}, ${entra ? 'entrada' : 'salida'}, '
        '${entra ? '' : 'menos '}${formatearMonto(monto: absoluto, moneda: m.monto.moneda.value)}';
    // CU-160: como la fila del celular, abre el movimiento con «Pedir ayuda».
    void abrir() => verMovimientoYPedirAyuda(
      context,
      movimientoId: m.id,
      concepto: m.glosa,
      importe:
          '${entra ? '+' : '\u2212'}${formatearMonto(monto: absoluto, moneda: m.monto.moneda.value)}',
      cuando: Fecha.formatear(m.registradoEn.toIso8601String()),
    );
    // Toda la fila responde al toque; con teclado, una sola parada por fila (la de la fecha).
    Widget tocable(Widget hijo, {bool derecha = false}) => GestureDetector(
      behavior: HitTestBehavior.opaque,
      excludeFromSemantics: true,
      onTap: abrir,
      child: celda(hijo, derecha: derecha),
    );
    return TableRow(
      decoration: separador,
      children: [
        // R-D-12: el lector lee la fila entera de una vez (fecha, concepto, sentido e
        // importe); las demás celdas no se anuncian sueltas.
        InkWell(
          onTap: abrir,
          child: celda(
            Semantics(
              label: hablado,
              button: true,
              onTap: abrir,
              excludeSemantics: true,
              child: Text(
                _fecha(m.registradoEn),
                style: Tipo.cuerpoChico.copyWith(
                  color: t.text2,
                  fontFeatures: const [FontFeature.tabularFigures()],
                ),
              ),
            ),
          ),
        ),
        tocable(
          ExcludeSemantics(
            child: Text(
              m.descripcion ?? m.glosa,
              maxLines: 2,
              overflow: TextOverflow.ellipsis,
              style: Tipo.cuerpo.copyWith(color: t.text),
            ),
          ),
        ),
        tocable(
          ExcludeSemantics(
            child: Row(
              mainAxisSize: MainAxisSize.min,
              children: [
                Icon(
                  entra ? IconosDeMarca.entra : IconosDeMarca.sale,
                  size: Espacio.s4,
                  color: entra ? t.okTexto : t.text2,
                ),
                const SizedBox(width: Espacio.s1),
                Text(
                  entra ? 'Entrada' : 'Salida',
                  style: Tipo.cuerpoChico.copyWith(color: t.text2),
                ),
              ],
            ),
          ),
        ),
        tocable(
          ExcludeSemantics(
            child: Row(
              mainAxisSize: MainAxisSize.min,
              children: [
                Text(entra ? '+' : '−', style: cifra),
                Monto(
                  monto: absoluto,
                  moneda: m.monto.moneda.value,
                  estilo: cifra,
                ),
              ],
            ),
          ),
          derecha: true,
        ),
      ],
    );
  }
}

/// La misma hora de Bolivia que la fila del celular (`lista_de_movimientos.dart`), con el año:
/// en una tabla que cruza períodos, «03/11» solo no alcanza.
String _fecha(DateTime registrado) {
  final l = enBolivia(registrado);
  String dos(int n) => n.toString().padLeft(2, '0');
  return '${dos(l.day)}/${dos(l.month)}/${l.year} · ${dos(l.hour)}:${dos(l.minute)}';
}
