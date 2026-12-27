/// Los rechazos de pagar con QR (CU-12) y de retirar (CU-11), con lo que puede hacer la persona.
/// Los códigos y su significado están en `nucleo-financiero.yaml` 2.2.0. Ninguno repite el texto
/// crudo del servidor.
library;

const Map<String, String> pagoPorQr = {
  'AP-CU12-01':
      'No te alcanza el saldo para este pago. Cargá saldo y volvé a intentar.',
  'AP-CU12-02': 'No podés pagarte a vos. Escaneá el QR de quien te cobra.',
  'AP-CU12-03': 'La cuenta de quien cobra no puede recibir pagos ahora.',
  'AP-CU12-06':
      'El pago cambió mientras lo confirmabas. Volvé a escanear el QR.',
  'AP-CU12-11': 'El importe cambió. Volvé a escanear el QR y revisalo.',
  'AP-CU12-12':
      'No pudimos confirmar que el negocio esté activo, así que no pagamos. Probá de nuevo en un momento.',
  'AP-CU12-13':
      'Este negocio no está habilitado para cobrar por AportaYa. No se pagó nada.',
  'AP-CU12-14':
      'No pudimos calcular el pago al negocio, así que no se pagó nada. Probá de nuevo en un momento.',
};

/// Pagar una cuota con saldo (CU-21). Ninguno registró un pago nuevo.
const Map<String, String> pagoDeCuota = {
  'AP-CU21-15':
      'No pudimos comprobar tu saldo. No se pagó nada: probá de nuevo en un momento.',
  'AP-CU21-18':
      'Esta cuota ya tiene un pago en proceso. No la pagues otra vez.',
  'AP-CU21-19':
      'Tu saldo no alcanza para esta cuota y para otra que está en proceso. No se pagó nada.',
};

const Map<String, String> retiroDeSaldo = {
  'AP-CU12-15': 'Falta confirmar el pago con tu segundo factor.',
  'AP-CU12-16':
      'El código ya no vale para este pago. No se pagó nada: pedí uno nuevo.',
  'AP-CU11-01':
      'No te alcanza el saldo disponible para este retiro. Probá con un monto menor.',
  'AP-CU11-02': 'Falta confirmar el retiro con tu segundo factor.',
  'AP-CU11-03':
      'Tu cuenta es nueva o cambió hace poco. Por seguridad todavía no le enviamos plata.',
  'AP-CU11-04':
      'Solo podés retirar a tu cuenta de cobro verificada. Revisala y probá de nuevo.',
  'AP-CU11-05':
      'Tu saldo tiene un bloqueo de una autoridad. Escribinos desde Ayuda.',
  'AP-CU11-06':
      'Los retiros están en pausa por un control interno. Tu saldo sigue en tu billetera.',
  'AP-CU11-07':
      'No pudimos validar tu segundo factor. Pedí otro código y probá de nuevo.',
  'AP-CU11-10': 'Falta ver cuánto te llega. Tocá «Ver cuánto recibís».',
  'AP-CU11-11': 'El costo que viste venció. Volvé a ver cuánto recibís.',
  'AP-CU11-12': 'El costo que viste es de otro retiro. Volvé a verlo.',
  'AP-CU11-13': 'El retiro cambió mientras lo confirmabas. Empezá de nuevo.',
  'AP-CU11-15':
      'Todavía no podemos enviar plata a bancos. No te descontamos nada.',
  'AP-CU11-16': 'No encontramos ese retiro en tu billetera.',
  'AP-CU11-18':
      'No pudimos confirmar tu cuenta de destino. No te descontamos nada: probá de nuevo en un momento.',
  'AP-CU11-19': 'Este retiro de prueba ya terminó de otra manera.',
  // Hay uno igual en camino, o pedido hace menos de 10 minutos: el servidor no pidió otro.
  'AP-CU12-25':
      'Ya mandaste lo mismo a esa persona hace unos minutos. No se movió nada.',
  'AP-CU11-25':
      'Ya pediste un retiro igual. Esperá a que termine y a que pasen 10 minutos desde que lo pediste, o cambiá el importe.',
  'AP-CU24-02': 'Todavía no podemos hacer retiros en esta moneda.',
};
