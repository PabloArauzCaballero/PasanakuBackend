// Filas: alta-atlas-sesion-premium H6.S2.M3 · dec7-atlas-premium H1.S1.M6 · CA: al menos 10 altas de prueba
// con `JuezDePose` en teléfono real y luces distintas; se anota cuántas poses correctas se rechazaron.

import '_telefono.dart';

const _condiciones = [
  'luz de interior',
  'luz de día',
  'con lentes',
  'con barba',
  'contraluz',
  'luz de interior',
  'luz de día',
  'con lentes',
  'con barba',
  'sin accesorios',
];

void main() {
  recorrido(
    'umbrales de JuezDePose en 10 altas de prueba',
    ['alta-atlas-sesion-premium/H6.S2.M3', 'dec7-atlas-premium/H1.S1.M6'],
    (t, filas) async {
      final f = filas.first;
      await montar(t, inicial: '/identidad/verificar');
      var rechazadas = 0;
      for (var i = 0; i < _condiciones.length; i++) {
        final ok = await pedirManos(
          t,
          f,
          'Alta ${i + 1}/10 (${_condiciones[i]}): hacé la prueba de vida con la pose CORRECTA. '
          'Tocá «Listo» si la app la aceptó; «No pude» si la rechazó.',
        );
        if (!ok) rechazadas++;
        f.paso('alta-${i + 1}', detalle: '${_condiciones[i]} aceptada=$ok');
        await f.captura(t, 'alta-${i + 1}');
      }
      f.paso(
        'resumen',
        detalle: 'altas=10 pose_correcta_rechazada=$rechazadas',
      );
      if (rechazadas > 0) {
        f.falla(
          '$rechazadas poses correctas rechazadas: ajustar umbral y anotar antes/después en NOTAS.md',
        );
      }
      for (final o in filas.skip(1)) {
        o.paso('comparte-recorrido-con', detalle: f.id);
      }
    },
  );
}
