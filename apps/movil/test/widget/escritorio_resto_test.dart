import 'package:aportaya_movil/navegacion/escritorio/shell_a_la_vista.dart';
import 'package:flutter_test/flutter_test.dart';

/// CORR-D2: el resto de las pantallas de la web del participante en escritorio. Cada ruta
/// de arriba (fuera del shell) tiene su composición: menú, columna de entrada o marco.
void main() {
  group('clasificación', () {
    const conMenu = ComposicionDeEscritorio.conMenu;
    const entrada = ComposicionDeEscritorio.entrada;
    const marco = ComposicionDeEscritorio.marco;
    const esperado = <String, ComposicionDeEscritorio>{
      // Con sesión, abiertas desde el ciclo central.
      '/sesion/verificacion': conMenu,
      '/identidad/verificar': conMenu,
      '/identidad/requerida': conMenu,
      '/pasanaku/escanear': conMenu,
      '/notificaciones/bandeja': conMenu,
      '/alianzas/tienda': conMenu,
      // Entrada: se ven sin sesión o durante el alta.
      '/portada': entrada,
      '/tour': entrada,
      '/ingreso': entrada,
      '/registro': entrada,
      '/registro/pautas': entrada,
      '/registro/subida': entrada,
      '/registro/estado': entrada,
      '/identidad/mfa': entrada,
      '/identidad/contrato': entrada,
      '/identidad/bienvenida': entrada,
      '/pasanaku/unirse/ABC123': entrada,
      // La cámara del alta, en vertical (AD6).
      '/registro/camara': marco,
      '/registro/prueba-de-vida': marco,
      // Lo que no está en el inventario cae en el marco, como antes.
      '/una/ruta/nueva': marco,
      '/portadas': marco,
      '/registros': marco,
    };
    for (final MapEntry(key: camino, value: composicion) in esperado.entries) {
      test('$camino → ${composicion.name}', () {
        expect(composicionDeCamino(camino), composicion);
      });
    }
  });
}
