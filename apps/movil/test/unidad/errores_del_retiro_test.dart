import 'package:aportaya_movil/dominio/errores.dart';
import 'package:aportaya_movil/dominio/errores_del_retiro_del_grupo.dart';
import 'package:flutter_test/flutter_test.dart';

/// CU-65 · los rechazos al salir de un grupo (`grupos.yaml`, `solicitarRetiro`).
void main() {
  test('cada código tiene su texto y ninguno cae en el genérico', () {
    final generico = mensajeDe('AP-DESCONOCIDO', estado: 422);
    for (final n in ['01', '02', '04', '05', '06', '07']) {
      final codigo = 'AP-CU65-$n';
      expect(tieneMensajePropio(codigo), isTrue, reason: codigo);
      expect(mensajeDe(codigo, estado: 422), isNot(generico), reason: codigo);
    }
    expect(retiroDelGrupo.values.toSet(), hasLength(retiroDelGrupo.length));
  });

  test('correcto: el importe sale con su moneda', () {
    expect(importeDelDetalle({'monto': '250.00', 'moneda': 'BOB'}), (
      monto: '250.00',
      moneda: 'BOB',
    ));
  });

  test('inválido: un importe a medias o mal formado no se muestra', () {
    for (final detalle in <Object?>[
      null,
      'monto',
      {'monto': '250.00'},
      {'moneda': 'BOB'},
      {'monto': 250.0, 'moneda': 'BOB'},
      {'monto': '-1.00', 'moneda': 'BOB'},
      {'monto': '250', 'moneda': 'BOB'},
      {'monto': '250.00', 'moneda': 'bolivianos'},
    ]) {
      expect(importeDelDetalle(detalle), isNull, reason: '$detalle');
    }
  });
}
