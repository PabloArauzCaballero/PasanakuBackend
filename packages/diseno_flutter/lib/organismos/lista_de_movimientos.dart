import 'package:flutter/material.dart';

import '../atomos/monto.dart';
import '../dinero/formatear.dart';
import '../moleculas/fila_de_movimiento.dart';
import '../organismos/movimiento.dart';
import '../tokens/tokens.dart';

/// El extracto: **agrupado por día**, con el neto del día en la cabecera y **un saldo
/// por día** (en un celular el saldo corrido en cada fila es ruido). Perezoso.
class ListaDeMovimientos extends StatelessWidget {
  const ListaDeMovimientos({
    super.key,
    required this.movimientos,
    required this.moneda,
    this.onTap,
  });
  final List<Movimiento> movimientos;
  final String moneda;
  final void Function(Movimiento m)? onTap;

  /// Suma de cadenas del contrato sin pasar por `double`: centavos enteros.
  static String neto(Iterable<String> montos) {
    var centavos = BigInt.zero;
    for (final m in montos) {
      final negativo = m.startsWith('-');
      final partes = (negativo ? m.substring(1) : m).split('.');
      final valor =
          BigInt.parse(partes[0]) * BigInt.from(100) + BigInt.parse(partes[1]);
      centavos += negativo ? -valor : valor;
    }
    final signo = centavos.isNegative ? '-' : '';
    final abs = centavos.abs();
    final enteros = abs ~/ BigInt.from(100);
    final resto = (abs % BigInt.from(100)).toString().padLeft(2, '0');
    return '$signo$enteros.$resto';
  }

  List<(String dia, List<Movimiento>)> get _porDia {
    final grupos = <String, List<Movimiento>>{};
    for (final m in movimientos) {
      grupos.putIfAbsent(m.fechaIso.substring(0, 10), () => []).add(m);
    }
    final dias = grupos.keys.toList()..sort((a, b) => b.compareTo(a));
    return [for (final d in dias) (d, grupos[d]!)];
  }

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final grupos = _porDia;
    return CustomScrollView(
      slivers: [
        for (final (dia, lista) in grupos)
          SliverMainAxisGroup(
            slivers: [
              // El encabezado del día queda fijo arriba mientras se recorren sus filas.
              // `SliverResizingHeader` toma su alto del contenido: con texto grande el
              // encabezado crece, no se recorta.
              SliverResizingHeader(
                minExtentPrototype: _encabezado(
                  context,
                  dia,
                  lista,
                  medida: true,
                ),
                maxExtentPrototype: _encabezado(
                  context,
                  dia,
                  lista,
                  medida: true,
                ),
                child: _encabezado(context, dia, lista),
              ),
              SliverList.builder(
                itemCount: lista.length + 1,
                itemBuilder: (context, i) => i == lista.length
                    ? Divider(color: t.border, height: Espacio.s3)
                    : FilaDeMovimiento(
                        tipo: lista[i].tipo,
                        concepto: lista[i].concepto,
                        monto: lista[i].monto,
                        moneda: moneda,
                        pendiente: lista[i].pendiente,
                        onTap: onTap == null ? null : () => onTap!(lista[i]),
                      ),
              ),
            ],
          ),
      ],
    );
  }

  Widget _encabezado(
    BuildContext context,
    String dia,
    List<Movimiento> lista, {
    bool medida = false,
  }) {
    final t = Tokens.of(context);
    final texto = Theme.of(context).textTheme;
    final saldoDelDia = lista.first.saldoCorrido;
    // La copia `medida` solo da el alto al encabezado fijo: mismo texto, sin `Monto`,
    // para no duplicar en el árbol el importe real (ni su semántica).
    Widget cifra(String monto, String etiqueta) => medida
        ? Text(
            formatearMonto(monto: monto, moneda: moneda),
            style: texto.bodySmall?.copyWith(color: t.text2),
          )
        : Monto(
            monto: monto,
            moneda: moneda,
            etiqueta: etiqueta,
            estilo: texto.bodySmall?.copyWith(color: t.text2),
          );
    return Semantics(
      header: true,
      container: true,
      child: Container(
        // Opaco: las filas pasan por debajo y no se ven a través.
        color: t.bg,
        width: double.infinity,
        padding: const EdgeInsets.symmetric(
          vertical: Espacio.s2,
          horizontal: Espacio.s1,
        ),
        child: Wrap(
          alignment: WrapAlignment.spaceBetween,
          crossAxisAlignment: WrapCrossAlignment.center,
          spacing: Espacio.s2,
          runSpacing: Espacio.s1,
          children: [
            Text(
              _diaLegible(dia),
              style: texto.labelLarge?.copyWith(color: t.text2),
            ),
            Wrap(
              crossAxisAlignment: WrapCrossAlignment.center,
              children: [
                Text('Neto ', style: texto.bodySmall?.copyWith(color: t.text3)),
                cifra(neto(lista.map((m) => m.monto)), 'Neto del día'),
                if (saldoDelDia != null) ...[
                  Text(
                    '  · Saldo ',
                    style: texto.bodySmall?.copyWith(color: t.text3),
                  ),
                  cifra(saldoDelDia, 'Saldo al cierre del día'),
                ],
              ],
            ),
          ],
        ),
      ),
    );
  }

  static const _meses = [
    'ene',
    'feb',
    'mar',
    'abr',
    'may',
    'jun',
    'jul',
    'ago',
    'sep',
    'oct',
    'nov',
    'dic',
  ];
  static String _diaLegible(String d) {
    final f = DateTime.parse(d);
    return '${f.day} ${_meses[f.month - 1]} ${f.year}';
  }
}
