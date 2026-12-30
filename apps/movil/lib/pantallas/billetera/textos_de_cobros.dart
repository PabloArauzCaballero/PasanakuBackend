import '../../dominio/cu245_cobros_por_reclamar.dart';

/// Textos de «Cobros por revisar» (CU-245).
abstract final class TextosDeCobros {
  static const titulo = 'Cobros por revisar';
  static const vacioTitulo = 'No tenés cobros pendientes';
  static const vacio =
      'Si se anula un pago cuya plata ya usaste, acá vas a ver el monto y hasta cuándo reclamar.';
  static const intro =
      'Se anuló un pago y esa plata ya se había usado. Antes de la fecha no cobramos nada.';
  static const porCobrar = 'Por cobrar';
  static const porCobrarAlNegocio = 'Por cobrar al negocio';
  static const delNegocio =
      'Este cobro es del negocio que representás, no tuyo.';
  static const motivo = 'Contanos por qué no corresponde';
  static const ayuda =
      'Al menos $largoMinimoDelMotivo letras. Lo revisa Contabilidad.';
  static const corto = 'Escribí un poco más: faltan detalles para revisarlo.';
  static const reclamar = 'Presentar reclamo';
  static const noSeEnvio = 'No se envió tu reclamo';

  static String estado(EstadoDelCobro e, String fecha) => switch (e) {
    EstadoDelCobro.porReclamar => 'Podés reclamar hasta el $fecha.',
    EstadoDelCobro.plazoVencido => 'El plazo para reclamar venció el $fecha.',
    EstadoDelCobro.enRevision =>
      'Recibimos tu reclamo. Mientras se revisa no cobramos.',
    EstadoDelCobro.reclamoAceptado =>
      'Aceptamos tu reclamo: este cobro no se hace.',
    EstadoDelCobro.reclamoRechazado =>
      'Revisamos tu reclamo y el cobro se mantiene.',
  };
}
