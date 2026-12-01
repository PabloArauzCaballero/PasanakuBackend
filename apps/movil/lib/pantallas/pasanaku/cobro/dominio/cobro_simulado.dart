import 'mi_cobro.dart';
import 'puerto_del_cobro.dart';

/// DOBLE DECLARADO de [PuertoDelCobro] (regla 65). NO es el servicio `entregas`: existe
/// porque la lectura `GET /entregas/mi-cobro` todavía no está en el backend. Solo se
/// enciende con `--dart-define=COBRO_SIMULADO=<escenario>` o desde las pruebas, y sus datos
/// son SINTÉTICOS (ningún importe ni cuenta es de una persona).
///
/// Tres niveles del contrato:
/// - `correcto`: cuenta verificada y disponible; entrega autorizada con dos deducciones.
/// - `limite`: sin cuenta todavía y entrega sin deducciones; o neto cero (`netoCero`).
/// - `invalido`: el servidor falla (la lectura y las escrituras lanzan).
enum EscenarioDelCobro { correcto, limite, netoCero, sinTurno, invalido }

EscenarioDelCobro? escenarioDesde(String crudo) =>
    EscenarioDelCobro.values.where((e) => e.name == crudo).firstOrNull;

class CobroSimulado implements PuertoDelCobro {
  CobroSimulado(this.escenario, {DateTime? ahora})
    : _ahora = ahora ?? DateTime.utc(2026, 12, 1, 15);
  final EscenarioDelCobro escenario;
  final DateTime _ahora;
  CuentaDestino? _registrada;

  static const _bob = 'BOB';
  static Importe _bs(String m) => Importe(monto: m, moneda: _bob);

  void _fallarSiInvalido() {
    if (escenario == EscenarioDelCobro.invalido) {
      throw StateError('doble: el servicio de entregas no respondió');
    }
  }

  @override
  Future<MiCobro> miCobro(String grupoId) async {
    _fallarSiInvalido();
    final cobro = _cobro(grupoId);
    // La disponibilidad del doble responde por la cuenta del escenario, como el servidor.
    _registrada ??= cobro.cuenta;
    return cobro;
  }

  MiCobro _cobro(String grupoId) {
    return switch (escenario) {
      EscenarioDelCobro.sinTurno => MiCobro(grupoId: grupoId),
      EscenarioDelCobro.correcto => MiCobro(
        grupoId: grupoId,
        turnoNumero: 3,
        cuenta: CuentaDestino(
          cuentaId: '00000000-0000-4000-8000-0000000000c1',
          numeroEnmascarado: '****4821',
          estado: EstadoDeCuenta.verificada,
          entidadFinanciera: 'Banco de prueba',
          disponibleDesde: _ahora.subtract(const Duration(days: 2)),
        ),
        entrega: MiEntrega(
          entregaId: '00000000-0000-4000-8000-0000000000e1',
          estado: 'AUTORIZADA',
          fechaProgramada: '2026-12-05',
          bruto: _bs('6000.00'),
          deducciones: [
            LineaDeDeduccion(
              tipo: 'APORTE_PROPIO_DEL_PERIODO',
              descripcion: 'Tu aporte de este periodo',
              monto: _bs('500.00'),
            ),
            LineaDeDeduccion(
              tipo: 'COSTO_TRANSFERENCIA',
              descripcion: 'Costo de la transferencia a tu banco',
              monto: _bs('5.00'),
            ),
          ],
          totalDeducciones: _bs('505.00'),
          neto: _bs('5495.00'),
        ),
      ),
      EscenarioDelCobro.limite => MiCobro(
        grupoId: grupoId,
        turnoNumero: 1,
        cuenta: _registrada,
        entrega: MiEntrega(
          entregaId: '00000000-0000-4000-8000-0000000000e2',
          estado: 'PROGRAMADA',
          fechaProgramada: '2026-12-05',
          bruto: _bs('0.10'),
          deducciones: const [],
          totalDeducciones: _bs('0.00'),
          neto: _bs('0.10'),
        ),
      ),
      EscenarioDelCobro.netoCero => MiCobro(
        grupoId: grupoId,
        turnoNumero: 8,
        cuenta: CuentaDestino(
          cuentaId: '00000000-0000-4000-8000-0000000000c2',
          numeroEnmascarado: '****0007',
          estado: EstadoDeCuenta.verificada,
          disponibleDesde: _ahora.add(const Duration(hours: 20)),
        ),
        entrega: MiEntrega(
          entregaId: '00000000-0000-4000-8000-0000000000e3',
          estado: 'BLOQUEADA_POR_FONDO_INCOMPLETO',
          bruto: _bs('1200.00'),
          deducciones: [
            LineaDeDeduccion(
              tipo: 'DEUDA_VENCIDA_PROPIA',
              descripcion: 'Cuotas tuyas que quedaron sin pagar',
              monto: _bs('1200.00'),
            ),
          ],
          totalDeducciones: _bs('1200.00'),
          neto: _bs('0.00'),
        ),
      ),
      EscenarioDelCobro.invalido => throw StateError('inalcanzable'),
    };
  }

  @override
  Future<CuentaDestino> registrarCuenta(DatosDeCuenta datos) async {
    _fallarSiInvalido();
    final digitos = datos.numeroCuenta.replaceAll(RegExp(r'\D'), '');
    final ultimos = digitos.length >= 4
        ? digitos.substring(digitos.length - 4)
        : digitos;
    return _registrada = CuentaDestino(
      cuentaId: '00000000-0000-4000-8000-0000000000c9',
      numeroEnmascarado: '****$ultimos',
      estado: EstadoDeCuenta.pendiente,
      entidadFinanciera: datos.entidadFinanciera,
    );
  }

  @override
  Future<CuentaDestino> verificarCuenta(CuentaDestino cuenta) async {
    _fallarSiInvalido();
    return _registrada = cuenta.copiarCon(
      estado: EstadoDeCuenta.verificada,
      disponibleDesde: _ahora.add(const Duration(hours: 24)),
    );
  }

  @override
  Future<DisponibilidadDeCuenta> disponibilidad(String cuentaId) async {
    _fallarSiInvalido();
    final hasta = _registrada?.disponibleDesde;
    final resta = hasta == null ? 0 : hasta.difference(_ahora).inSeconds;
    return DisponibilidadDeCuenta(
      disponible: resta <= 0,
      restanteSegundos: resta < 0 ? 0 : resta,
      motivo: resta <= 0 ? 'Disponible' : 'Ventana de enfriamiento',
    );
  }
}
