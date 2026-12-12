// Filas: rediseno-bancario H6.S2.M10 · enlace-de-grupo-qr H6.M3 (parte QR).
// CA: visor de QR con marco animado y tarjeta de vista previa del grupo antes de unirse; la persona escanea un QR real.

import '_telefono.dart';

void main() {
  recorrido(
    'visor de QR: marco animado, permiso de cámara y vista previa del grupo',
    ['rediseno-bancario/H6.S2.M10', 'enlace-de-grupo-qr/H6.M3'],
    (t, filas) async {
      final f = filas.first;
      await entrar(t);
      irA(t, '/pasanaku/escanear');
      for (var i = 0; i < 20; i++) {
        await t.pump(const Duration(milliseconds: 200));
      }
      await f.captura(t, '1-visor');
      await exigirManos(
        t,
        f,
        'Aceptá el permiso de cámara si lo pide. Verificá que el marco de esquinas se cierra al abrir.',
      );
      await exigirManos(
        t,
        f,
        'Con otro teléfono (o pantalla) mostrá el QR de un grupo de PRUEBA y escanealo. Debe aparecer la tarjeta de vista previa del grupo antes de unirse.',
      );
      await f.captura(t, '2-vista-previa');
      await exigirManos(
        t,
        f,
        'Con «Reducir movimiento» activado en el sistema, volvé a abrir el visor: el marco debe quedar quieto.',
      );
      await f.captura(t, '3-reducir-movimiento');
      f.paso('visor', detalle: 'textos=${textosVisibles().length}');
      for (final o in filas.skip(1)) {
        o.paso('comparte-recorrido-con', detalle: f.id);
      }
    },
  );
}
