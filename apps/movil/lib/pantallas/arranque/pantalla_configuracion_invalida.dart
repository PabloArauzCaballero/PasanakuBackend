import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/organismos/estado_de_tramite.dart';
import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

/// Lo que ve quien abre la app cuando `resultadoGateway.valida` (ver
/// `dominio/cliente.dart` y `dominio/configuracion.dart`) es `false`: `main.dart`
/// construye esto en vez de `AppAportaYa`, así que ningún provider que dependa de
/// `dioProvider` llega a crearse y no sale ninguna petición.
///
/// Nunca muestra la URL rechazada — no ayuda a quien instaló la app (no puede
/// arreglar el build desde acá) y sí ayuda a quien mira por encima del hombro.
///
/// H6.S4.M6: con la marca (tema claro u oscuro según el sistema) y con una referencia
/// fija que la persona puede citar a soporte: acá no hay petición, así que no hay traza.
class PantallaConfiguracionInvalida extends StatelessWidget {
  const PantallaConfiguracionInvalida({super.key});

  /// Lo que se cita a soporte: estable, sin datos de la instalación.
  static const referencia = 'Referencia: CONFIGURACION_INVALIDA';

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      debugShowCheckedModeBanner: false,
      theme: temaDesde(Tokens.claro, Brightness.light),
      darkTheme: temaDesde(Tokens.oscuro, Brightness.dark),
      home: Scaffold(
        body: SafeArea(
          child: Center(
            child: SingleChildScrollView(
              padding: const EdgeInsets.all(Espacio.s5),
              child: ConstrainedBox(
                constraints: const BoxConstraints(maxWidth: 480),
                child: Semantics(
                  liveRegion: true,
                  child: const EstadoDeTramite(
                    icono: IconosDeMarca.estadoError,
                    tono: Tono.error,
                    fallo: true,
                    titulo: 'AportaYa no puede arrancar',
                    detalle:
                        'Esta instalación no tiene una configuración válida. '
                        'No se hizo ninguna petición a ningún servidor. '
                        'Si sos parte del equipo, avisá a la persona de guardia de '
                        'infraestructura con la hora y la versión instalada.',
                    caso: referencia,
                  ),
                ),
              ),
            ),
          ),
        ),
      ),
    );
  }
}
