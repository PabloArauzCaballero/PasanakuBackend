/// CU-21 · pagar la cuota con saldo (F1.L1.M11). El monto y el canal los fija el
/// servidor: ninguno de estos textos le pide a la persona que los corrija.
const Map<String, String> pagoDeCuotaConSaldo = {
  'AP-CU21-01':
      'Esta cuota ya no se puede pagar: puede que ya esté pagada. Revisá tu estado.',
  'AP-CU21-02':
      'El monto de la cuota cambió. Volvé a abrir la cuota para ver lo que queda pendiente.',
  'AP-CU21-03':
      'No te alcanza el saldo para esta cuota. Recargá tu billetera e intentá de nuevo.',
  'AP-CU21-04':
      'El período de esta cuota ya cerró y no admite pagos. En el estado del grupo ves qué cuotas te quedan abiertas.',
  'AP-CU21-06': 'Esta cuota no es tuya.',
  'AP-CU21-07':
      'No pudimos confirmar la cuota con el grupo. Esperá un momento y probá de nuevo.',
  'AP-CU21-13': 'Falta confirmar este pago con tu código. No te cobramos nada.',
  'AP-CU21-14':
      'El código no vale para este pago: venció o cambió lo que debés. No te cobramos nada. Revisá el importe y confirmá de nuevo.',
  'AP-CU21-15':
      'No pudimos comprobar tu saldo. No te cobramos nada: probá de nuevo en un momento.',
  'AP-CU21-17':
      'Cambiaste tu contraseña hace poco y entraste a este grupo después. Vas a poder pagar esta cuota cuando pasen 24 horas. No te cobramos nada.',
  'AP-CU21-18':
      'Esta cuota ya tiene un pago en proceso. Esperá a que se confirme: no la pagues de nuevo.',
  'AP-CU21-19':
      'Tenés otro pago en proceso y tu saldo no alcanza para los dos. No te cobramos esta cuota.',
};
