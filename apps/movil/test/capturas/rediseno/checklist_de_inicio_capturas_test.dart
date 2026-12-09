@Tags(['capturas'])
library;

import 'package:aportaya_cliente_nucleofinanciero/aportaya_cliente_nucleofinanciero.dart';
import 'package:aportaya_movil/pantallas/billetera/checklist_de_inicio.dart';
import 'package:aportaya_movil/pantallas/pasanaku/dominio/mis_grupos.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

import '../../comun.dart';
import '../ayudas_de_captura.dart';
import 'adaptador_por_contrato.dart';
import 'inventario.dart';
import 'matriz.dart';

/// Evidencia H7.S2.M1: la checklist de activación de Inicio en tres progresos (0 de 2, 1 de 2,
/// completa = oculta) y el Inicio real con la persona nueva (vacío) y con datos.
/// `flutter test test/capturas/rediseno/checklist_de_inicio_capturas_test.dart --update-goldens`.
const _salida =
    '../../../../../docs/trabajo/2026-10-21-rediseno-bancario/evidencia/despues/billetera';

Dinero _bs(String m) => Dinero(monto: m, moneda: DineroMonedaEnum.BOB);

MovimientoBilletera _credito() => MovimientoBilletera(
  id: '22222222-2222-4222-8222-222222222222',
  sentido: MovimientoBilleteraSentidoEnum.CREDITO,
  monto: _bs('10.00'),
  saldoDisponiblePosterior: _bs('10.00'),
  saldoRetenidoPosterior: _bs('0.00'),
  glosa: 'sintético',
  registradoEn: DateTime.utc(2026, 1, 15, 10, 30),
);

void main() {
  setUpAll(cargarFuentesReales);

  for (final MapEntry(key: vp, value: tam) in viewportsDeCaptura.entries) {
    for (final MapEntry(key: tema, value: brillo) in temasDeCaptura.entries) {
      for (final (progreso, grupos, creditos) in [
        ('0-de-2', <GrupoMio>[], false),
        (
          '1-de-2',
          [const GrupoMio(grupoId: 'g', participanteId: 'p', estado: 'ACTIVO')],
          false,
        ),
        (
          '2-de-2-oculta',
          [const GrupoMio(grupoId: 'g', participanteId: 'p', estado: 'ACTIVO')],
          true,
        ),
      ]) {
        testWidgets('checklist · $progreso · $vp · $tema', (t) async {
          await montarParaCaptura(
            t,
            Scaffold(
              body: SafeArea(
                child: Padding(
                  padding: const EdgeInsets.all(16),
                  child: ChecklistDeInicio(
                    cuentaId: 'c',
                    movimientos: AsyncData(
                      ListaMovimientosBilletera(
                        cuentaId: 'c',
                        movimientos: creditos ? [_credito()] : [],
                      ),
                    ),
                  ),
                ),
              ),
            ),
            dioSimulado().dio,
            brillo,
            tam,
            escalaDeTexto: 1,
            extra: [misGruposProvider.overrideWith((ref) async => grupos)],
          );
          await t.pumpAndSettle();
          await fotoSinExigir(
            t,
            '$_salida/checklist-$progreso${'__'}${vp}__$tema.png',
          );
        });
      }

      for (final estado in [EstadoDeCaptura.vacio, EstadoDeCaptura.datos]) {
        testWidgets('inicio real · ${estado.name} · $vp · $tema', (t) async {
          final p = pantallasDeCaptura.firstWhere(
            (p) => p.flujo == 'billetera' && p.nombre == 'inicio',
          );
          final (_, salir) = await montarRuta(t, p, estado, tam, brillo);
          await fotoSinExigir(
            t,
            '$_salida/inicio-con-checklist__${estado.name}__${vp}__$tema.png',
          );
          await salir();
        });
      }
    }
  }
}
