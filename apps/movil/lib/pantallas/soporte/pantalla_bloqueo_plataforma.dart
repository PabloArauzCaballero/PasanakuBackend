import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/organismos/estado_de_tramite.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

/// Se muestra en vez de la app entera cuando, en un RELEASE de iOS, el almacén
/// seguro o la protección de pantalla no están soportados (H2.S2.M3, madre
/// H6.S2.M3). `app.dart` la elige ANTES de construir el router y de leer
/// `verificacionContratoProvider` -- que es lo que crea el cliente HTTP
/// (`dioProvider`, en `dominio/cliente.dart`) -- así que ningún dato de sesión ni
/// ninguna petición sale del teléfono mientras esta pantalla está en foco.
///
/// No tiene botón de "continuar igual": las dos capacidades que protege son las que
/// evitan que el token de sesión quede legible en el dispositivo (almacén) o que una
/// captura de pantalla se lleve el saldo (protección de pantalla). Ninguna de las
/// dos es negociable.
class PantallaBloqueoPlataforma extends StatelessWidget {
  const PantallaBloqueoPlataforma({super.key});

  /// Lo que se cita a soporte (H6.S4.M6): estable, sin datos del teléfono.
  static const referencia = 'Referencia: PLATAFORMA_NO_SOPORTADA';

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      body: SafeArea(
        child: Center(
          child: SingleChildScrollView(
            padding: const EdgeInsets.all(Espacio.s5),
            child: ConstrainedBox(
              constraints: const BoxConstraints(maxWidth: 480),
              child: const EstadoDeTramite(
                icono: IconosDeMarca.candado,
                tono: Tono.aviso,
                titulo: 'AportaYa no puede abrir en este dispositivo',
                detalle:
                    'Esta versión no puede proteger tu sesión ni tu saldo en este '
                    'teléfono todavía. Actualizá la app cuando haya una versión '
                    'nueva, o contactá a soporte si el problema sigue.',
                caso: referencia,
              ),
            ),
          ),
        ),
      ),
    );
  }
}
