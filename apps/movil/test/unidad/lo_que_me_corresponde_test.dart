import 'package:aportaya_cliente_grupos/aportaya_cliente_grupos.dart'
    show MiRetiroDeGrupo;
import 'package:aportaya_cliente_nucleofinanciero/aportaya_cliente_nucleofinanciero.dart'
    show Reparto;
import 'package:aportaya_movil/pantallas/pasanaku/reparto/dominio/lo_que_me_corresponde.dart';
import 'package:flutter_test/flutter_test.dart';

Reparto _reparto(
  String id,
  String grupo, {
  String tipo = 'DEVOLUCION',
  String estado = 'PENDIENTE',
  String? motivo,
}) => Reparto.fromJson({
  'repartoId': id,
  'grupoId': grupo,
  'tipo': tipo,
  'monto': {'monto': '100.00', 'moneda': 'BOB'},
  'estado': estado,
  'motivoDeEspera': ?motivo,
  'creadoEn': '2026-12-20T12:00:00Z',
  if (estado == 'PAGADO') 'pagadoEn': '2026-12-21T12:00:00Z',
});

MiRetiroDeGrupo _retiro(String id, String grupo, String estado) =>
    MiRetiroDeGrupo.fromJson({
      'solicitudId': id,
      'grupoId': grupo,
      'grupo': 'Grupo $grupo',
      'solicitadoEn': '2026-11-01T12:00:00Z',
      'estado': estado,
      if (estado != 'SIN_DEVOLUCION')
        'estimado': {'monto': '120.00', 'moneda': 'BOB'},
      if (estado == 'ESPERA_AL_CIERRE') 'desde': '2027-02-01',
    });

void main() {
  test(
    'un retiro que ya está en el reparto aparece una vez, con el importe del libro',
    () {
      final l = loQueCorresponde(
        repartos: [_reparto('r1', 'a')],
        retiros: [_retiro('s1', 'a', 'EN_REPARTO')],
      );
      expect(l, hasLength(1));
      expect(l.single.importe!.monto, '100.00');
      expect(l.single.grupo, 'Grupo a');
    },
  );

  test(
    'límite: completar la bolsa de un grupo no tapa el retiro del mismo grupo',
    () {
      final l = loQueCorresponde(
        repartos: [_reparto('r1', 'a', tipo: 'COMPLETA_BOLSA')],
        retiros: [_retiro('s1', 'a', 'EN_REPARTO')],
      );
      expect(l.map((c) => c.porQue), [PorQue.completaBolsa, PorQue.devolucion]);
    },
  );

  test(
    'primero lo que falta, después lo pagado y al final lo que no devuelve nada',
    () {
      final l = loQueCorresponde(
        repartos: [
          _reparto('pagado', 'a', estado: 'PAGADO'),
          _reparto('camino', 'b'),
          _reparto('plata', 'c', motivo: 'SIN_PLATA_EN_EL_GRUPO'),
          _reparto('billetera', 'd', motivo: 'SIN_BILLETERA'),
        ],
        retiros: [
          _retiro('nada', 'e', 'SIN_DEVOLUCION'),
          _retiro('cierre', 'f', 'ESPERA_AL_CIERRE'),
        ],
      );
      expect(l.map((c) => c.id), [
        'billetera',
        'plata',
        'camino',
        'cierre',
        'pagado',
        'nada',
      ]);
      expect(l.where((c) => c.enQueEsta.falta), hasLength(4));
    },
  );

  test('inválido: sin nombre conocido no lo inventa', () {
    final l = loQueCorresponde(
      repartos: [_reparto('r1', 'a', tipo: 'COMPLETA_BOLSA')],
      retiros: const [],
    );
    expect(l.single.grupo, isNull);
  });
}
