import 'package:aportaya_diseno/errores.dart';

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

/// El método con que la persona confirma la titularidad. `verificarCuentaDestino` recibe
/// `metodo` libre (maxLength 20) y el contrato no tiene catálogo: este valor es un SUPUESTO
/// registrado como ambigüedad en el PLAN de EJEC-3 (confirmar con Pablo y con EJEC-1/2).
/// Es lo que de verdad pasa en la app: la persona declara que la cuenta es suya.
const metodoDeVerificacion = 'DECLARACION_TITULAR';

/// El puerto de «Cobrar mi turno». Las tres escrituras y la disponibilidad existen en
/// `entregas.yaml`; `miCobro` es la lectura PROPUESTA (no existe todavía en el backend).
abstract interface class PuertoDelCobro {
  Future<MiCobro> miCobro(String grupoId);
  Future<CuentaDestino> registrarCuenta(DatosDeCuenta datos);
  Future<CuentaDestino> verificarCuenta(CuentaDestino cuenta);
  Future<DisponibilidadDeCuenta> disponibilidad(String cuentaId);
}

/// La lectura del cobro todavía no existe en el servidor (404/405 a la ruta propuesta).
/// Se le dice a la persona sin culparla y sin inventar un dato.
class LecturaDelCobroNoDisponible implements Exception, ErrorPresentable {
  const LecturaDelCobroNoDisponible();

  @override
  String get mensaje =>
      'Todavía no podemos mostrarte el detalle de tu cobro en la app. '
      'Tu turno y tu entrega siguen su curso: te avisamos cuando cambie algo.';

  @override
  String? get trazaId => null;

  @override
  bool get sinConexion => false;
}
