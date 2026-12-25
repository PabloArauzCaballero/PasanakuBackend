import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_movil/pantallas/notificaciones/icono_de_aviso.dart';
import 'package:flutter_test/flutter_test.dart';

/// El ícono sale de a dónde lleva el aviso; nunca queda sin ícono.
void main() {
  test('correcto: cada sección tiene el suyo', () {
    expect(iconoDeAviso('/billetera/inicio'), IconosDeMarca.billetera);
    expect(iconoDeAviso('/pasanaku'), IconosDeMarca.grupos);
    expect(iconoDeAviso('/alianzas/mis-compras'), IconosDeMarca.tienda);
    expect(iconoDeAviso('/conversaciones/x?y=1'), IconosDeMarca.chat);
    expect(iconoDeAviso('/identidad/dispositivos'), IconosDeMarca.escudo);
    expect(iconoDeAviso('/soporte/ayuda'), IconosDeMarca.ayuda);
  });
  test('límite: sin ruta, vacía o la raíz llevan la campana', () {
    for (final r in [null, '', '/']) {
      expect(iconoDeAviso(r), IconosDeMarca.avisos);
    }
  });
  test('inválido: una ruta desconocida o rota lleva la campana', () {
    for (final r in ['/no-existe', 'http://[', '/billeteras']) {
      expect(iconoDeAviso(r), IconosDeMarca.avisos);
    }
  });
}
