import 'package:aportaya_movil/pantallas/conversaciones/dominio/lectura_json.dart';
import 'package:flutter_test/flutter_test.dart';

import '../apoyo/ejemplos.dart';

/// L3.S1.M1 — los DTO escritos a mano leen lo que el contrato 0.1.0 promete
/// (ejemplos del simulado generados del YAML congelado), en tres niveles.
void main() {
  group('correcto', () {
    test('lista de conversaciones del ejemplo «ok»', () {
      final j = cuerpo('listarMisConversaciones');
      final c = conversacionDesde(
        (j['elementos']! as List).first as Map<String, Object?>,
      );
      expect(c.miLado, Lado.cliente);
      expect(c.ultimoMensaje?.tipo, TipoMensaje.texto);
      expect(c.ultimoMensaje?.reacciones.single.reaccion, Reaccion.meGusta);
      expect(c.preferencias.silencio, Silencio.ninguno);
    });

    test('mensaje enviado, página de mensajes y página de eventos', () {
      final m = mensajeDesde(cuerpo('enviarMensaje'));
      expect(m.esMio, isTrue);
      expect(m.ubicacion?.punto.latitud, '4.00000');
      final pagina = paginaDeMensajesDesde(cuerpo('listarMensajes'));
      expect(pagina.elementos, isNotEmpty);
      final eventos = paginaDeEventosDesde(
        cuerpo('listarEventosDeConversacion'),
      );
      expect(eventos.eventos.first.tipo, isA<TipoEvento>());
      expect(conversacionDesde(cuerpo('verConversacion')).socioId, isNotEmpty);
      expect(adjuntoDesde(cuerpo('subirAdjunto')).tipoDetectado, 'image/jpeg');
    });
  });

  group('límite', () {
    test('lista vacía y mensaje sin reacciones', () {
      final j = cuerpo('listarMisConversaciones', 'vacio');
      expect(j['elementos'], isEmpty);
      final m = mensajeDesde(cuerpo('enviarMensaje', 'vacio'));
      expect(m.reacciones, isEmpty);
      expect(m.ubicacion?.punto.longitud, '0.00000');
    });

    test('un borrado pierde el contenido también en el dispositivo', () {
      final m = mensajeDesde(cuerpo('enviarMensaje'));
      final borrado = m.con(estado: EstadoMensaje.borradoParaTodos);
      expect(borrado.texto, isNull);
      expect(borrado.adjunto, isNull);
      expect(borrado.reacciones, isEmpty);
    });
  });

  group('inválido', () {
    test('campo obligatorio ausente → FormatException', () {
      final j = Map<String, Object?>.of(cuerpo('enviarMensaje'))
        ..remove('secuencia');
      expect(() => mensajeDesde(j), throwsFormatException);
    });

    test('enumerado fuera del contrato → FormatException', () {
      final j = Map<String, Object?>.of(cuerpo('enviarMensaje'))
        ..['tipo'] = 'VIDEO';
      expect(() => mensajeDesde(j), throwsFormatException);
    });

    test('ubicación con 6 decimales → FormatException', () {
      expect(
        () => ubicacionDesde({'latitud': '-16.500001', 'longitud': '-68.1'}),
        throwsFormatException,
      );
    });
  });
}
