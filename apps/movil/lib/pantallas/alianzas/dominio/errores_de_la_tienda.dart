import 'package:aportaya_diseno/errores.dart';

import '../../../dominio/cliente.dart';
import '../../../dominio/errores.dart';

/// Los rechazos de la tienda nueva (publicidad 1.3.0: CU-140, CU-141, CU-142), en lenguaje
/// de persona. El catálogo global (`dominio/errores.dart`) no los tiene todavía y es de otro
/// lote: se traducen acá, encima de [errorDeDominio], y nunca se muestra el texto del backend.
const _mensajes = <String, String>{
  'AP-CU140-01': 'Ese orden no está disponible. Elegí otro en los filtros.',
  'AP-CU140-02':
      'Revisá el precio: el mínimo no puede ser mayor que el máximo.',
  'AP-CU140-03': 'Esa categoría ya no está en la tienda. Elegí otra.',
  'AP-CU140-04': 'Escribí entre 2 y 80 letras para buscar.',
  'AP-CU140-05':
      'La lista cambió mientras la mirabas. Deslizá hacia abajo para verla de nuevo.',
  'AP-CU140-06':
      'No pudimos usar esa ubicación. Elegila de nuevo en el filtro.',
  'AP-CU13-12':
      'Falta tu confirmación. No se apartó nada de tu saldo: tocá «Comprar» de nuevo.',
  'AP-CU13-13':
      'Tu confirmación venció o ya no vale para esta compra. No se apartó nada de tu saldo: '
      'tocá «Comprar» y confirmá de nuevo.',
  'AP-CU139-11': 'Esa sucursal ya no entrega. Cerrá y elegí otra para retirar.',
  'AP-CU167-01':
      'Esta compra ya no espera una entrega. Deslizá hacia abajo para ver cómo está.',
  'AP-CU167-05':
      'Ahora no podemos darte el código. Tu plata sigue apartada: probá de nuevo en un momento.',
  // Reclamo de entrega: números provisorios, hasta que se publique el contrato.
  'AP-CU176-03':
      'No se puede cancelar mientras soporte revisa el reclamo. Tu plata sigue apartada.',
  'AP-CU176-04': 'Ya nos contaste qué pasó. Soporte lo está revisando.',
  'AP-CU176-05':
      'El plazo para contarnos ya pasó. Soporte lo revisa igual: no perdés por eso.',
  'AP-CU176-06': 'Este reclamo ya se resolvió. Cerrá para ver cómo quedó.',
  'AP-CU169-01':
      'Llegaste al máximo de ofertas guardadas. Quitá alguna para guardar otra.',
  'AP-CU141-01':
      'Todavía no podés calificar esta compra: se califica cuando el comercio confirma la entrega.',
  'AP-CU141-02': 'Ya calificaste esta compra. Cada compra se califica una vez.',
  'AP-CU141-03':
      'Tu reseña tenía datos personales o palabras que no se publican, y no quedó texto. '
      'Escribila de nuevo sin teléfonos, correos ni documentos.',
  'AP-CU141-06':
      'Esta calificación ya se envió de otra forma. Cerrá y volvé a abrir.',
  'AP-CU142-01':
      'Podés sugerirle algo a un comercio después de que te entregue una compra.',
  'AP-CU142-02':
      'Esta sugerencia ya se envió de otra forma. Cerrá y volvé a abrir.',
  'AP-CU142-03':
      'Tu sugerencia tenía datos personales o palabras que no se publican, y no quedó texto. '
      'Escribila de nuevo sin teléfonos, correos ni documentos.',
};

/// Los códigos cuyo motivo es el TEXTO que escribió la persona: se muestran en el campo.
const codigosDelTexto = {'AP-CU141-03', 'AP-CU142-03'};

/// Un error de la tienda listo para pintar: mensaje propio, la traza para soporte y el
/// código del contrato (para que la pantalla decida dónde ponerlo).
class ErrorDeLaTienda implements Exception, ErrorPresentable {
  const ErrorDeLaTienda({
    required this.mensaje,
    this.codigo,
    this.estado,
    this.trazaId,
    this.sinConexion = false,
  });

  @override
  final String mensaje;
  final String? codigo;
  final int? estado;
  @override
  final String? trazaId;
  @override
  final bool sinConexion;

  /// El backend todavía no tiene la operación (L1/L2 sin desplegar: responde 501).
  bool get noDisponible => estado == 501;

  /// El rechazo es por el texto escrito: va asociado al campo de texto.
  bool get esDelTexto => codigosDelTexto.contains(codigo);

  @override
  String toString() => 'ErrorDeLaTienda($codigo, $estado)';
}

const mensajeNoDisponible =
    'Esto todavía no está disponible en la tienda. Ya estamos terminándolo: probá más adelante.';

/// Traduce cualquier fallo de una llamada de la tienda. Lo que no es de la tienda conserva el
/// mensaje del catálogo global (sesión vencida, servicio caído, sin conexión…).
ErrorPresentable errorDeLaTienda(Object e) {
  if (e is ErrorDeLaTienda) return e;
  final base = errorDeDominio(e);
  return switch (base) {
    ErrorDeApi(:final estado, :final trazaId) when estado == 501 =>
      ErrorDeLaTienda(
        mensaje: mensajeNoDisponible,
        estado: 501,
        trazaId: trazaId,
      ),
    ErrorDeApi(:final codigo, :final estado, :final trazaId)
        when _mensajes.containsKey(codigo) =>
      ErrorDeLaTienda(
        mensaje: _mensajes[codigo]!,
        codigo: codigo,
        estado: estado,
        trazaId: trazaId,
      ),
    ErrorDeApi(:final codigo, :final estado, :final trazaId, :final mensaje) =>
      ErrorDeLaTienda(
        mensaje: mensaje,
        codigo: codigo,
        estado: estado,
        trazaId: trazaId,
      ),
    ErrorPresentable() => base,
    _ => const ErrorDeLaTienda(
      mensaje: 'Algo salió mal de nuestro lado. Probá de nuevo en un momento.',
    ),
  };
}
