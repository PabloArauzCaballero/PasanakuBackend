import '../../../../dominio/errores.dart';
import '../../../../dominio/operacion_a_confirmar.dart';
import 'cobro_desde_contrato.dart';
import 'cobro_simulado_datos.dart';
import 'errores_del_cobro.dart';
import 'mi_cobro.dart';
import 'puerto_del_cobro.dart';

/// DOBLE DECLARADO de [PuertoDelCobro] (regla 65). NO es el servicio `entregas`: sirve para
/// la pantalla, las capturas y el guion E2E. Solo se enciende con
/// `--dart-define=COBRO_SIMULADO=<escenario>` o desde las pruebas. Responde con cuerpos de la
/// forma REAL de `GET /entregas/mi-cobro` 2.4.0 (`cobro_simulado_datos.dart`, SINTÉTICOS) y los
/// pasa por el MISMO mapeo que el adaptador real; las fallas, por la misma traducción.
///
/// Tres niveles del contrato:
/// - correcto: `correcto` (turno sin número, cuenta verificada, dos descuentos).
/// - límite: `limite` (sin cuenta, sin descuentos), `netoCero`, `sinTurno`, `cuentaPendiente`.
/// - inválido: `sinNeto`, `monedaMezclada` (200 fuera de contrato), `sinLectura` (404
///   AP-VAL-05), `noIntegrante` (403 AP-CU22-19), `pertenenciaNoConfirmada` (503 AP-CU22-18),
///   `invalido` (el servicio no responde).
enum EscenarioDelCobro {
  correcto,
  limite,
  netoCero,
  sinTurno,
  cuentaPendiente,
  sinNeto,
  monedaMezclada,
  sinLectura,
  noIntegrante,
  pertenenciaNoConfirmada,
  invalido,
}

EscenarioDelCobro? escenarioDesde(String crudo) =>
    EscenarioDelCobro.values.where((e) => e.name == crudo).firstOrNull;

class CobroSimulado implements PuertoDelCobro {
  CobroSimulado(this.escenario, {DateTime? ahora})
    : _ahora = ahora ?? DateTime.utc(2026, 12, 1, 15);
  final EscenarioDelCobro escenario;
  final DateTime _ahora;
  Map<String, Object?>? _registrada;
  CuentaDestino? _ultimaCuenta;

  Never _rechazo(String codigo, int estado) => throw errorDelCobro(
    ErrorDeApi(codigo: codigo, trazaId: 'doble-$codigo', estado: estado),
  );

  void _fallarSiInvalido() {
    if (escenario == EscenarioDelCobro.invalido) {
      throw StateError('doble: el servicio de entregas no respondió');
    }
  }

  @override
  Future<MiCobro> miCobro(String grupoId) async {
    _fallarSiInvalido();
    final cuerpo = switch (escenario) {
      EscenarioDelCobro.correcto => cobroCorrecto(_ahora),
      EscenarioDelCobro.limite => cobroLimite(_registrada),
      EscenarioDelCobro.netoCero => cobroNetoCero(_ahora),
      EscenarioDelCobro.sinTurno => cobroSinTurno(_registrada),
      EscenarioDelCobro.cuentaPendiente => cobroCuentaPendiente(),
      EscenarioDelCobro.sinNeto => cobroSinNeto(_ahora),
      EscenarioDelCobro.monedaMezclada => cobroMonedaMezclada(_ahora),
      EscenarioDelCobro.sinLectura => _rechazo('AP-VAL-05', 404),
      EscenarioDelCobro.noIntegrante => _rechazo('AP-CU22-19', 403),
      EscenarioDelCobro.pertenenciaNoConfirmada => _rechazo('AP-CU22-18', 503),
      EscenarioDelCobro.invalido => throw StateError('inalcanzable'),
    };
    final cobro = miCobroDesdeJson(cuerpo, trazaId: 'doble');
    // La disponibilidad del doble responde por la cuenta del escenario, como el servidor.
    _ultimaCuenta = cobro.cuenta;
    return cobro;
  }

  @override
  Future<CuentaPorConfirmar> prepararCuenta(DatosDeCuenta datos) async =>
      _sinCodigo(datos.numeroCuenta);

  @override
  Future<CuentaPorConfirmar> prepararPrincipal(String cuentaId) async =>
      _sinCodigo(cuentaId);

  @override
  Future<void> designarPrincipal(
    String cuentaId, {
    String? evidenciaMfa,
  }) async {}

  /// El doble no pide código (no hay `identidad` detrás): eso se prueba contra el adaptador real.
  CuentaPorConfirmar _sinCodigo(String cuenta) {
    _fallarSiInvalido();
    return CuentaPorConfirmar(
      numeroEnmascarado: '****',
      hayQueConfirmar: false,
      operacion: OperacionAConfirmar(
        proposito: PropositoDeConfirmacion.cuentaDestino,
        cuentaBilleteraId: 'doble',
        instrumentoDestinoId: cuenta,
        monto: '0.00',
        moneda: 'BOB',
        claveIdempotencia: 'doble',
      ),
    );
  }

  @override
  Future<CuentaDestino> registrarCuenta(
    DatosDeCuenta datos, {
    String? evidenciaMfa,
  }) async {
    _fallarSiInvalido();
    final digitos = datos.numeroCuenta.replaceAll(RegExp(r'\D'), '');
    final ultimos = digitos.length >= 4
        ? digitos.substring(digitos.length - 4)
        : digitos;
    _registrada = cuentaSintetica(
      id: '00000000-0000-4000-8000-0000000000c9',
      ultimos: ultimos,
      estado: 'PENDIENTE',
      banco: datos.entidadFinanciera,
    );
    return _ultimaCuenta = CuentaDestino(
      cuentaId: '00000000-0000-4000-8000-0000000000c9',
      numeroEnmascarado: '****$ultimos',
      estado: EstadoDeCuenta.pendiente,
      entidadFinanciera: datos.entidadFinanciera,
    );
  }

  @override
  Future<CuentaDestino?> miCuenta() async {
    _fallarSiInvalido();
    if (_ultimaCuenta != null) return _ultimaCuenta;
    // Sin una cuenta registrada en esta sesión del doble, la del escenario (la misma que
    // devuelve la lectura del cobro). Los escenarios que fallan la lectura fallan acá igual.
    return (await miCobro('doble')).cuenta;
  }

  /// La validación simulada del doble, con la misma regla que el doble del servidor
  /// (`VerificadorDeCuentaLocal`): termina en 0000 → RECHAZADA; si no, VERIFICADA con la
  /// espera de seguridad de 24 h (`aportaya.cuentas.enfriamiento`).
  @override
  Future<CuentaDestino?> validarDePrueba(String cuentaId) async {
    _fallarSiInvalido();
    final previa = _ultimaCuenta;
    if (previa == null || previa.cuentaId != cuentaId) {
      _rechazo('AP-CU18-04', 422);
    }
    if (previa.estado != EstadoDeCuenta.pendiente) return previa;
    final rechazada = previa.numeroEnmascarado.endsWith('0000');
    return _ultimaCuenta = CuentaDestino(
      cuentaId: previa.cuentaId,
      numeroEnmascarado: previa.numeroEnmascarado,
      estado: rechazada ? EstadoDeCuenta.rechazada : EstadoDeCuenta.verificada,
      entidadFinanciera: previa.entidadFinanciera,
      disponibleDesde: rechazada ? null : _ahora.add(const Duration(hours: 24)),
    );
  }

  @override
  Future<DisponibilidadDeCuenta> disponibilidad(String cuentaId) async {
    _fallarSiInvalido();
    final hasta = _ultimaCuenta?.disponibleDesde;
    final resta = hasta == null ? 0 : hasta.difference(_ahora).inSeconds;
    return DisponibilidadDeCuenta(
      disponible: hasta != null && resta <= 0,
      restanteSegundos: resta < 0 ? 0 : resta,
      motivo: hasta != null && resta <= 0
          ? 'Disponible'
          : 'Ventana de enfriamiento',
    );
  }
}
