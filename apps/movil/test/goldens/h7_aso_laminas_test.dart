import 'package:aportaya_cliente_identidad/aportaya_cliente_identidad.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/pantallas/billetera/pantalla_de_saldo.dart';
import 'package:aportaya_movil/pantallas/identidad/dominio/estado_cuenta.dart';
import 'package:aportaya_movil/pantallas/identidad/dominio/kyc_del_titular.dart';
import 'package:aportaya_movil/pantallas/identidad/pantalla_perfil.dart';
import 'package:aportaya_movil/pantallas/pasanaku/cobro/dominio/mi_cobro.dart';
import 'package:aportaya_movil/pantallas/pasanaku/cobro/tarjeta_de_entrega.dart';
import 'package:aportaya_movil/pantallas/pasanaku/aporte/dominio/proxima_cuota.dart';
import 'package:aportaya_movil/pantallas/pasanaku/dominio/mis_grupos.dart';
import 'cuotas_de_golden.dart';
import 'package:aportaya_movil/pantallas/pasanaku/pantalla_mis_grupos.dart';
import 'package:aportaya_movil/pantallas/pasanaku/vista_enlace_del_grupo.dart';
import 'package:aportaya_movil/pantallas/soporte/pantalla_centro_de_ayuda.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import 'cargar_fuentes_de_aplicacion.dart';

/// H7.S2.M4 · propuesta de capturas de tienda (`aso`): seis láminas de 1080 × 1920 con el
/// «después» —pantallas reales con datos sintéticos— y un titular que solo dice lo que la app
/// ya hace y ya dice en sus propios textos. PROPUESTA: no se publican ni se suben a ninguna
/// tienda; los titulares los aprueba Pablo. Línea base hecha en Linux.
const _cuenta = '11111111-1111-4111-8111-111111111111';
const _verde = Color(0xFF1B5E3B);

const _laminas = <(String, String, String)>[
  (
    'inicio',
    'Tu plata, separada del dinero de la empresa',
    'Disponible, retenido y cada movimiento, a la vista.',
  ),
  (
    'grupos',
    'Todos tus pasanakus en un solo lugar',
    'Tus grupos y lo que aportás en cada uno.',
  ),
  (
    'invitar',
    'Invitá con un QR o con un enlace',
    'Quien lo recibe sabe adónde va antes de tocarlo.',
  ),
  (
    'entrega',
    'Cada descuento de tu entrega, a la vista',
    'El pozo, lo que se descuenta y lo que recibís.',
  ),
  ('perfil', 'Tu cuenta y tu verificación, claras', 'Sabés en qué paso estás.'),
  (
    'ayuda',
    'Ayuda cuando la necesitás',
    'Tutoriales paso a paso sobre las pantallas de verdad.',
  ),
];

MiCobro _cobro() => const MiCobro(
  grupoId: 'c6900000-0000-4000-8000-0000000000f1',
  turnoId: 'c6900000-0000-4000-8000-0000000000a1',
  turnoNumero: 3,
  cuenta: CuentaDestino(
    cuentaId: 'c6900000-0000-4000-8000-0000000000c1',
    numeroEnmascarado: '••••1234',
    estado: EstadoDeCuenta.verificada,
    entidadFinanciera: 'Banco de prueba',
  ),
  entrega: MiEntrega(
    entregaId: 'c6900000-0000-4000-8000-0000000000b1',
    estado: 'ENTREGADA',
    moneda: 'BOB',
    bruto: Importe(monto: '2500.00', moneda: 'BOB'),
    deducciones: [
      LineaDeDeduccion(
        tipo: 'COSTO_DE_TRANSFERENCIA',
        descripcion: 'Costo de la transferencia a tu banco',
        monto: Importe(monto: '5.00', moneda: 'BOB'),
      ),
    ],
    totalDeducciones: Importe(monto: '5.00', moneda: 'BOB'),
    neto: Importe(monto: '2495.00', moneda: 'BOB'),
  ),
);

Widget _pantalla(String clave) => switch (clave) {
  'inicio' => const PantallaDeSaldo(cuentaId: _cuenta),
  'grupos' => const PantallaMisGrupos(),
  'invitar' => Scaffold(
    body: SafeArea(
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: SingleChildScrollView(
          child: VistaEnlaceDelGrupo(
            nombre: 'Pasanaku de prueba',
            enlace: 'https://app.aportaya.example/unirse/ABC123',
            expiraEn: null,
            trabajando: false,
            alCrear: () {},
            alCompartirQr: (_) {},
            alCompartirEnlace: (_) {},
            alCopiar: (_) {},
            alGenerarOtro: () {},
            alAnular: () {},
          ),
        ),
      ),
    ),
  ),
  'entrega' => Scaffold(
    body: SafeArea(
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: SingleChildScrollView(
          child: TarjetaDeEntrega(
            entrega: _cobro().entrega!,
            nombreDelGrupo: 'Pasanaku de prueba',
            turno: 3,
          ),
        ),
      ),
    ),
  ),
  'perfil' => const PantallaDePerfil(),
  _ => const PantallaCentroDeAyuda(),
};

/// La lámina: fondo de marca, titular arriba y la pantalla real dentro de un marco de teléfono.
Widget _lamina(String clave, String titular, String bajada) => Material(
  color: _verde,
  child: Padding(
    padding: const EdgeInsets.fromLTRB(32, 56, 32, 0),
    child: Column(
      children: [
        Text(
          titular,
          textAlign: TextAlign.center,
          style: Tipo.tituloPantalla.copyWith(
            color: Colors.white,
            fontSize: 30,
          ),
        ),
        const SizedBox(height: 10),
        Text(
          bajada,
          textAlign: TextAlign.center,
          style: Tipo.cuerpo.copyWith(color: const Color(0xCCFFFFFF)),
        ),
        const SizedBox(height: 28),
        Expanded(
          child: ClipRRect(
            borderRadius: const BorderRadius.vertical(top: Radius.circular(36)),
            child: Container(
              decoration: const BoxDecoration(
                border: Border.fromBorderSide(
                  BorderSide(color: Colors.black, width: 8),
                ),
                borderRadius: BorderRadius.vertical(top: Radius.circular(36)),
              ),
              child: FittedBox(
                fit: BoxFit.fitWidth,
                alignment: Alignment.topCenter,
                child: SizedBox(
                  width: 412,
                  height: 850,
                  child: MediaQuery(
                    data: const MediaQueryData(size: Size(412, 850)),
                    child: _pantalla(clave),
                  ),
                ),
              ),
            ),
          ),
        ),
      ],
    ),
  ),
);

void main() {
  setUpAll(cargarFuentesDeAplicacion);

  for (final (i, (clave, titular, bajada)) in _laminas.indexed) {
    testWidgets('lámina ${i + 1} · $clave', (t) async {
      t.view.physicalSize = const Size(1080, 1920);
      t.view.devicePixelRatio = 2;
      addTearDown(t.view.reset);
      final (:dio, :adaptador) = dioSimulado();
      adaptador
        // Sin repartos: la lámina muestra grupos en marcha.
        ..onGet(
          '/billetera/repartos',
          (s) => s.reply(200, {'items': <Object>[]}),
        )
        ..onGet(
          '/grupos/mis-retiros',
          (s) => s.reply(200, {'items': <Object>[]}),
        )
        ..onGet(
          '/billetera/$_cuenta/saldo',
          (s) => s.reply(200, {
            'cuentaId': _cuenta,
            'disponible': {'monto': '2450.75', 'moneda': 'BOB'},
            'retenido': {'monto': '0.00', 'moneda': 'BOB'},
            'alCorteDe': '2026-12-01T10:30:00Z',
          }),
        )
        ..onGet(
          '/billetera/$_cuenta/movimientos',
          (s) => s.reply(200, {
            'cuentaId': _cuenta,
            'movimientos': [
              for (var k = 0; k < 4; k++)
                {
                  'id':
                      '00000000-0000-4000-8000-${k.toString().padLeft(12, '0')}',
                  'sentido': k == 1 ? 'CREDITO' : 'DEBITO',
                  'monto': {'monto': '${(k + 1) * 125}.00', 'moneda': 'BOB'},
                  'saldoDisponiblePosterior': {
                    'monto': '2450.75',
                    'moneda': 'BOB',
                  },
                  'saldoRetenidoPosterior': {'monto': '0.00', 'moneda': 'BOB'},
                  'glosa': ['Aporte', 'Recarga', 'Aporte', 'Retiro'][k],
                  'registradoEn': '2026-12-01T10:0$k:00Z',
                },
            ],
          }),
        );
      await t.pumpWidget(
        conApp(
          _lamina(clave, titular, bajada),
          dio: dio,
          // Las láminas son para la tienda: nunca con controles de prueba.
          pagosDePrueba: false,
          movimientoReducido: true,
          extra: [
            correoDeLaCuentaProvider.overrideWith(
              (ref) async => 'persona@example.com',
            ),
            kycDeLaSesionProvider.overrideWith(
              (ref) async => EstadoDeVerificacion(
                verificacionId: '22222222-2222-4222-8222-222222222222',
                estado: EstadoDeVerificacionEstadoEnum.APROBADA,
                fotos: const [],
              ),
            ),
            proximaCuotaProvider.overrideWith(
              (ref) async => (await cuotasDeGolden(
                CuotasDeGolden.porVencer,
                pendiente: '250.00',
              )).first,
            ),
            // Sin esto «Tus grupos» mostraba «No pudimos leer tus aportes» en una lámina de
            // tienda (hallazgo de H8.S1.M4): el servidor simulado no responde ese pedido.
            misCuotasAbiertasProvider.overrideWith(
              (ref) =>
                  cuotasDeGolden(CuotasDeGolden.porVencer, pendiente: '250.00'),
            ),
            misGruposProvider.overrideWith(
              (ref) async => const [
                GrupoMio(
                  grupoId: 'c6900000-0000-4000-8000-000000000001',
                  participanteId: 'c6900000-0000-4000-8000-000000000101',
                  estado: 'ACTIVO',
                  nombre: 'Pasanaku de prueba',
                  montoAporte: '250.00',
                  moneda: 'BOB',
                  esOrganizador: true,
                ),
                GrupoMio(
                  grupoId: 'c6900000-0000-4000-8000-000000000002',
                  participanteId: 'c6900000-0000-4000-8000-000000000102',
                  estado: 'ACTIVO',
                  nombre: 'Ahorro de prueba',
                  montoAporte: '100.00',
                  moneda: 'BOB',
                ),
              ],
            ),
          ],
        ),
      );
      await asentar(t);
      expect(t.takeException(), isNull);
      await expectLater(
        find.byType(Container).first,
        matchesGoldenFile('imagenes/aso_${i + 1}_$clave.png'),
      );
    });
  }
}
