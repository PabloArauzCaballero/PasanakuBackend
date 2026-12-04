/// Traducción de `AP-CU<NN>-<nn>` a lenguaje humano. La app no muestra el mensaje
/// del backend: el texto que lee una persona es decisión de producto.
library;

import 'package:aportaya_diseno/errores.dart';

import 'errores_catalogados.dart';
import 'contexto_de_error.dart';

export 'contexto_de_error.dart';

export 'errores_catalogados.dart' show campoDelDetalle;

const Map<String, String> _catalogo = {
  'AP-CU01-01':
      'Todavía no podemos abrir tu cuenta: falta verificar tus datos.',
  'AP-CU01-02':
      'No pudimos completar la verificación de identidad. Contactá a soporte para revisar tu caso.',
  // El backend usa el mismo código para celular y para documento ya registrados
  // (CU01RegistrarUsuario): el texto no puede elegir uno de los dos.
  'AP-CU01-03':
      'Ya hay una cuenta con ese celular o ese documento. Si es tuya, iniciá sesión.',
  'AP-CU01-04': 'Para continuar, aceptá los contratos vigentes.',
  'AP-CU01-05':
      'Todavía no podemos abrir cuentas en tu zona. Te avisamos apenas se pueda.',
  'AP-CU01-06':
      'Esa contraseña no sirve: es muy corta o usa tu celular o tu documento. Elegí otra.',
  // El servidor compara el vencimiento con su propio reloj (hora de Bolivia): el
  // aviso del paso 1 es ayuda, esto es la regla.
  'AP-CU01-07':
      'Tu carnet está vencido. Para abrir la cuenta hace falta uno vigente.',
  // Los AP-CU04-* siguen el contrato (identidad.yaml, POST /sesiones).
  'AP-CU04-01': 'El celular o la contraseña no coinciden.',
  'AP-CU04-04': 'Ese código no sirve: revisalo o pedí uno nuevo.',
  'AP-CU04-05':
      'Demasiados intentos. Esperá unos minutos antes de volver a probar.',
  'AP-CU01-08':
      'Este expediente ya se resolvió. Actualizá la bandeja antes de intentar otra vez.',
  'AP-CU01-09':
      'Faltan fotos del documento o de la prueba de vida. Completá la carga antes de aprobar.',
  'AP-CU01-10':
      'El documento no indica una fecha de vencimiento. Revisá la imagen y volvé a cargarla.',
  'AP-CU01-11': 'El documento venció y no se puede aprobar.',
  'AP-CU04-02':
      'Tu cuenta está bloqueada un rato por seguridad. Probá más tarde.',
  'AP-CU04-06': 'Tu segundo factor no está activado. Pedí ayuda a soporte.',
  'AP-CU04-07':
      'Ese tipo de segundo factor no sirve para tu cuenta. Pedí ayuda a soporte.',
  'AP-CU04-08': 'No pudimos mantener tu sesión. Volvé a entrar.',
  'AP-CU04-09':
      'No pudimos enviar el código al correo verificado. Esperá un minuto y volvé a pedirlo.',
  // CU-13 · el saldo. Con TEST real, la cuenta que la app consulta no existe (422) y se leía como falla del servidor.
  'AP-CU13-01': 'Tu billetera todavía no está activa.',
  // CU-139 · compra en la tienda de aliados (CORR-C H5): qué pasó y qué hacer, nunca el error crudo.
  'AP-CU139-01': 'El precio de esta oferta cambió. Revisalo antes de comprar.',
  'AP-CU139-02':
      'Esta oferta ya no está a la venta. Volvé a la tienda para ver las que siguen.',
  'AP-CU139-03': 'Se agotó esta oferta. Volvé a la tienda para ver otras.',
  'AP-CU139-04':
      'No te alcanza el saldo disponible. Recargá tu billetera y volvé a intentar.',
  'AP-CU139-05':
      'Esta oferta tarda más en entregarse de lo que tu saldo puede quedar apartado. Elegí otra.',
  'AP-CU139-06':
      'Esta compra ya se cerró. Revisá su estado en tus movimientos.',
  'AP-CU139-07':
      'La compra venció antes de confirmarse la entrega y el saldo ya volvió a la billetera.',
  'AP-CU139-08':
      'No pudimos repetir la compra. Cerrá la hoja y probá de nuevo.',
  'AP-CU139-09':
      'No pudimos hablar con tu billetera. Tocá «Comprar» de nuevo: no se te va a cobrar dos veces.',
  'AP-CU139-10':
      'Tu billetera no permitió esta compra. Si sigue pasando, escribinos desde Ayuda.',
  // CU-20 · crear grupo: rechazos de negocio explicables, no «algo salió mal» (carril H3, TEST real).
  'AP-CU20-01':
      'Todavía no hay una tarifa vigente para crear grupos. Probá más adelante.',
  'AP-CU20-02': 'Tu cuenta todavía no está habilitada para organizar grupos.',
  'AP-CU20-03':
      'El precio de este grupo ya estaba fijado. Revisá tus grupos antes de repetirlo.',
  'AP-CU20-04':
      'Organizar grupos todavía no está disponible en AportaYa. Probá más adelante.',
  'AP-CU20-05':
      'Necesitás subir tu nivel de verificación antes de organizar un grupo.',
  'AP-CU20-06': 'Ya organizás el máximo de grupos que permite tu cuenta.',
  // CU-69 · invitar y unirse por enlace: los códigos y su significado están en grupos.yaml.
  'AP-CU69-01': 'Ya no hay cupos libres en este grupo.',
  'AP-CU69-03': 'Esa persona ya forma parte del grupo.',
  'AP-CU69-04': 'Ya reenviaste esta invitación demasiadas veces.',
  'AP-CU69-05':
      'Esta invitación ya no es válida: pudo vencer, usarse o ser revocada por quien te invitó.',
  'AP-CU69-07':
      'No podés invitar a este grupo: solo quien lo organiza puede hacerlo.',
  'AP-CU69-08': 'Llegaste al límite de invitaciones de hoy. Probá mañana.',
  'AP-CU69-09':
      'Ya hay una invitación vigente para ese celular. Revocala antes de enviar otra.',
  'AP-CU69-10':
      'Este grupo revisa cada ingreso antes de aceptarlo y por enlace no se puede entrar todavía. Pedile ayuda a quien te invitó.',
  'AP-CU69-11': 'Este enlace del grupo ya no sirve. Pedile uno nuevo.',
  // CU-12 · QR interno. Cada rechazo del QR dice una cosa distinta; en particular el bancario/interoperable
  // NO se presenta como «QR inválido» ni como si pudiera pagarse acá: todavía no hay proveedor habilitado.
  'AP-CU12-07':
      'Ese QR no es válido. Pedí que te generen uno nuevo desde AportaYa.',
  'AP-CU12-08': 'Ese QR venció. Pedí que te generen uno nuevo.',
  'AP-CU12-09': 'Ese QR ya se usó. Cada QR se paga una sola vez.',
  'AP-CU12-10':
      'Este QR es de un banco o de otra red de pagos y todavía no aceptamos pagos con QR interoperable. '
      'Podés pagar con un QR de AportaYa o con una transferencia.',
  ...catalogadosPorCaso,
  'AP-VAL-03': 'Este vale ya se usó. Cada vale se canjea una sola vez.',
};

/// Campos que el contrato permite deducir sin interpretar el `detalle` opaco.
enum CampoDeErrorApi { contrasena, fechaExpiracion }

/// ¿La app tiene un texto propio para este código? Las pantallas lo usan para no tapar un rechazo
/// explicable con el genérico por estado.
bool tieneMensajePropio(String codigo) =>
    _catalogo.containsKey(codigo) || fallasDeLaBase.containsKey(codigo);

String mensajeDe(
  String codigo, {
  int? estado,
  ContextoErrorApi contexto = ContextoErrorApi.general,
  String? campoDelServidor,
}) {
  if (codigo == 'AP-CU01-03' && campoDelServidor != null) {
    final porCampo = cuentaYaExistePorCampo[campoDelServidor];
    if (porCampo != null) return porCampo;
  }
  if (contexto == ContextoErrorApi.verificacionCorreo) {
    final mensajeCorreo = switch (codigo) {
      'AP-CU01-07' =>
        'No pudimos enviar un código al correo. Verificá la dirección e intentá de nuevo.',
      'AP-CU01-08' =>
        'Pediste varios códigos. Esperá un momento y volvé a intentarlo.',
      'AP-CU01-09' =>
        'Ese código de correo no coincide o ya no está disponible. Revisalo o pedí otro.',
      'AP-CU01-10' => 'El código del correo venció. Pedí uno nuevo.',
      _ => null,
    };
    if (mensajeCorreo != null) return mensajeCorreo;
  }
  if (contexto == ContextoErrorApi.registro && codigo == 'AP-CU01-11') {
    return 'Confirmá el código de correo antes de crear la cuenta.';
  }
  final conocido = _catalogo[codigo] ?? fallasDeLaBase[codigo];
  if (conocido != null) return conocido;
  final porContexto = mensajePorContexto(estado, contexto);
  if (porContexto != null) return porContexto;
  return switch (estado) {
    401 => 'Tu sesión venció. Volvé a ingresar.',
    403 => 'Esta acción todavía no está disponible para tu cuenta.',
    404 => 'No encontramos lo que buscabas.',
    409 =>
      'Esta operación ya se hizo o cambió mientras tanto. Revisá el estado antes de repetirla.',
    // El gateway o el servicio no están (TEST respondió `503 no available server`
    // a todo el 2026-10-03): no es la conexión ni los datos de la persona, y decirlo
    // evita que corrija lo que estaba bien o desinstale la app.
    502 || 503 || 504 =>
      'El servicio no está disponible en este momento. No es tu conexión ni tus '
          'datos: probá de nuevo en unos minutos.',
    _ => 'Algo salió mal de nuestro lado. Probá de nuevo en un momento.',
  };
}

class ErrorDeApi implements Exception, ErrorPresentable {
  ErrorDeApi({
    required this.codigo,
    required this.trazaId,
    required this.estado,
    this.contexto = ContextoErrorApi.general,
    this.campoDelServidor,
  }) : mensaje = mensajeDe(
         codigo,
         estado: estado,
         contexto: contexto,
         campoDelServidor: campoDelServidor,
       );

  final String codigo;

  /// El dato que el backend señala en `detalle.campo` (`telefono`, `documento`,
  /// `correo`), si señala uno.
  final String? campoDelServidor;
  @override
  final String trazaId;
  final int estado;
  final ContextoErrorApi contexto;
  @override
  final String mensaje;

  CampoDeErrorApi? get campo => switch ((contexto, codigo)) {
    (_, 'AP-CU01-06') => CampoDeErrorApi.contrasena,
    (ContextoErrorApi.general, 'AP-CU01-07') => CampoDeErrorApi.fechaExpiracion,
    (ContextoErrorApi.registro, 'AP-CU01-07') =>
      CampoDeErrorApi.fechaExpiracion,
    _ => null,
  };

  @override
  bool get sinConexion => false;

  @override
  String toString() => 'ErrorDeApi($codigo, $estado, traza $trazaId)';
}

class ErrorDeRed implements Exception, ErrorPresentable {
  @override
  String get mensaje =>
      'No hay conexión. Te mostramos lo último que vimos; para operar hace falta señal.';

  @override
  String? get trazaId => null;

  @override
  bool get sinConexion => true;

  @override
  String toString() => 'ErrorDeRed';
}
