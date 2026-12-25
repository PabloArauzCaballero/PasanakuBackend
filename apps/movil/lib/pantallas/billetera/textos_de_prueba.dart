/// Textos de lo que se simula en un ambiente de prueba. Todos dicen que es una prueba: nadie
/// tiene que creer que movió plata de verdad.
abstract final class TextosDePrueba {
  static const entorno = 'Entorno de prueba';
  static const sinDinero = 'No se mueve dinero real.';

  static const simularCarga = 'Simular carga';
  static const simularCargaInicio =
      'Cargá saldo de prueba sin pagar ningún QR.';
  static const simularCargaDetalle =
      'Escribí un monto y acreditalo como si el banco ya hubiera confirmado el pago.';
  static const confirmarSimulacion = 'Confirmar y simular';
  static const sinSimulador = 'Este servidor no simula pagos. Seguí con el QR.';

  static const qrDeNegocio = 'Usar un QR de prueba';
  static const qrDeNegocioDetalle =
      'Generá el cobro de un negocio de prueba por Bs 10,00 y pagalo con tu saldo de prueba.';
  static const sinNegocio = 'Este servidor no tiene un negocio de prueba.';

  static const desembolso = 'Hacé de banco y resolvé este retiro.';
  static const simularAcreditacion = 'Simular acreditación';
  static const simularRechazo = 'Simular rechazo';
  static const sinDesembolso = 'Este servidor no simula retiros.';
  static const noSePudo = 'No pudimos simularlo. Probá de nuevo.';
}
