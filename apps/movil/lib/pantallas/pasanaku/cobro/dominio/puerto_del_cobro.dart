import '../../../../dominio/operacion_a_confirmar.dart';
import 'mi_cobro.dart';

/// Tipos de cuenta que acepta `EntradaRegistroCuenta.tipoCuenta` (entregas.yaml).
enum TipoDeCuenta { ahorro, corriente, billetera }

/// Lo que la persona escribe para registrar su cuenta destino (CU-18). El número entra en
/// claro SOLO para viajar al servidor, que lo cifra, lo enmascara y lo hashea (SEG-007);
/// la app no lo guarda ni lo loguea.
class DatosDeCuenta {
  const DatosDeCuenta({
    required this.tipo,
    required this.entidadFinanciera,
    required this.numeroCuenta,
    required this.titularNombre,
    required this.titularDocumento,
    required this.moneda,
  });
  final TipoDeCuenta tipo;
  final String entidadFinanciera;
  final String numeroCuenta;
  final String titularNombre;
  final String titularDocumento;

  /// `BOB` o `USD`, las dos del contrato.
  final String moneda;
}

/// Cuánto le falta a la cuenta para poder recibir (`consultarDisponibilidad`).
class DisponibilidadDeCuenta {
  const DisponibilidadDeCuenta({
    required this.disponible,
    required this.restanteSegundos,
    required this.motivo,
  });
  final bool disponible;
  final int restanteSegundos;
  final String motivo;
}

/// Lo que hay que confirmar con el código antes de tocar la cuenta donde se cobra. La
/// [operacion] la arma el servidor y se copia sin interpretarla (entregas 6.0.0).
class CuentaPorConfirmar {
  const CuentaPorConfirmar({
    required this.numeroEnmascarado,
    required this.hayQueConfirmar,
    required this.operacion,
    this.entidadFinanciera,
  });
  final String numeroEnmascarado;

  /// El banco según el servidor: el de la cuenta que ya estaba, no el que se acaba de escribir.
  final String? entidadFinanciera;

  /// `false`: ya está hecho (por ejemplo, se perdió la respuesta); no se pide código.
  final bool hayQueConfirmar;
  final OperacionAConfirmar operacion;
}

/// El puerto de «Cobrar mi turno», todo sobre `entregas.yaml` 2.4.0: la lectura
/// `consultarMiCobro`, el alta de la cuenta y su disponibilidad. La verificación de la cuenta
/// NO está acá: la hace AportaYa con el banco, nunca la persona desde la app (R3-04).
abstract interface class PuertoDelCobro {
  Future<MiCobro> miCobro(String grupoId);

  /// No guarda nada: dice qué cuenta es y qué hay que confirmar.
  Future<CuentaPorConfirmar> prepararCuenta(DatosDeCuenta datos);

  /// La misma cuenta dos veces es una sola: el servidor devuelve la que ya tiene.
  Future<CuentaDestino> registrarCuenta(
    DatosDeCuenta datos, {
    String? evidenciaMfa,
  });

  /// Lo mismo para cobrar en una cuenta que ya estaba registrada.
  Future<CuentaPorConfirmar> prepararPrincipal(String cuentaId);
  Future<void> designarPrincipal(String cuentaId, {String? evidenciaMfa});
  Future<DisponibilidadDeCuenta> disponibilidad(String cuentaId);

  /// CORR-A H2 · la cuenta de cobro de la persona, sin pasar por un grupo
  /// (`consultarMiCuentaDeCobro`, entregas 2.13.0): la del perfil. Nula si no registró ninguna.
  Future<CuentaDestino?> miCuenta();

  /// CORR-A H2 · la validación SIMULADA de una cuenta propia pendiente
  /// (`verificarCuentaDePrueba`). Solo existe en TEST: donde el servidor no tiene el doble
  /// responde 404 y acá eso es `null` (la cuenta sigue pendiente; la verifica AportaYa).
  Future<CuentaDestino?> validarDePrueba(String cuentaId);
}
