@Tags(['capturas'])
library;

import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_movil/pantallas/pasanaku/aporte/dominio/obligaciones_simuladas.dart';
import 'package:aportaya_movil/pantallas/pasanaku/aporte/dominio/proveedores_de_obligaciones.dart';
import 'package:aportaya_movil/pantallas/pasanaku/pantalla_aportar.dart';
import 'package:aportaya_movil/pantallas/pasanaku/textos_de_pago_simulado.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import '../comun_retiro.dart';
import 'ayudas_de_captura.dart';

/// EJEC-18 · evidencia visual del panel «Simular pago recibido» en la pantalla de aportar,
/// por ancho (360/768/1280) y tema, en tres estados: esperando el aviso, confirmado (releído
/// del servidor) y error al simular. Servidor DOBLADO y datos SINTÉTICOS (regla 65). Se
/// generan con `--update-goldens` en Linux; no son goldens de comparación.
const _salida =
    '../../../../docs/trabajo/2026-12-03-ejec18-pasarela-simulada/evidencia/movil';
const _obligacion = '68a98585-2854-4b71-80fd-5ef490fe60f6';

void main() {
  setUpAll(cargarFuentesReales);
  final cobro =
      ejemplo('aportes', 'pagarCuotaConSaldo', 'ok')['cuerpo']
          as Map<String, dynamic>;
  final pagoId = cobro['pagoId'] as String;
  final ruta = '/qr/simulador/pagos/$pagoId';
  Map<String, Object?> pago(String estado) => {
    'pagoId': pagoId,
    'obligacionId': _obligacion,
    'periodoId': '5f0c1a6e-2b0e-4c1d-9a51-7d7a2b9e0c03',
    'monto': {'monto': '250.00', 'moneda': 'BOB'},
    'estadoAviso': estado,
  };

  for (final MapEntry(key: ancho, value: tam) in tamanosDeCaptura.entries) {
    for (final (brillo, tema) in [
      (Brightness.light, 'claro'),
      (Brightness.dark, 'oscuro'),
    ]) {
      for (final estado in ['esperando', 'confirmado', 'error']) {
        testWidgets('pago simulado · $estado · $ancho · $tema', (t) async {
          final (:dio, :adaptador) = dioSimulado();
          adaptador.onPost(
            '/aportes/obligaciones/$_obligacion/pago-con-saldo',
            (s) => s.reply(201, cobro),
          );
          adaptador.onGet(ruta, (s) => s.reply(200, pago('SIN_AVISO')));
          await montarParaCaptura(
            t,
            const PantallaAportar(obligacionId: _obligacion),
            dio,
            brillo,
            tam,
            escalaDeTexto: 1.0,
            // UX-M-02 (EJEC-3): el monto sale de la cuota leída del servidor, no de un
            // parámetro; doble declarado de la lectura (regla 65).
            extra: [
              puertoDeObligacionesProvider.overrideWithValue(
                ObligacionesSimuladas(EscenarioDeObligaciones.correcto),
              ),
            ],
          );
          await asentar(t);
          conSegundoFactor(adaptador);
          await t.tap(find.byType(Boton).last);
          await asentar(t);
          await escribirCodigo(t);
          expect(find.text(TextosDePagoSimulado.rotulo), findsOneWidget);
          if (estado != 'esperando') {
            adaptador.onPost(
              '$ruta/aviso',
              (s) => estado == 'error'
                  ? s.reply(422, {
                      'codigo': 'AP-CU100-12',
                      'mensaje': 'crudo',
                      'trazaId': 'traza-captura',
                    })
                  : s.reply(200, {
                      'estado': 'PROCESADO',
                      'webhookId': '5f0c1a6e-2b0e-4c1d-9a51-7d7a2b9e0c04',
                      'pagoId': pagoId,
                    }),
            );
            if (estado == 'confirmado') {
              adaptador.onGet(ruta, (s) => s.reply(200, pago('PROCESADO')));
            }
            await t.ensureVisible(
              find.widgetWithText(Boton, TextosDePagoSimulado.boton),
            );
            await t.tap(find.widgetWithText(Boton, TextosDePagoSimulado.boton));
            await asentar(t);
          }
          await fotoDeCaptura(
            t,
            '$_salida/pago-simulado-$estado-$ancho-$tema.png',
            '$estado $ancho $tema',
          );
        });
      }
    }
  }
}
