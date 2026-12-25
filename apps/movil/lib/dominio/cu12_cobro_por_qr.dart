import 'package:aportaya_cliente_nucleofinanciero/aportaya_cliente_nucleofinanciero.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../proveedores/sesion.dart';
import 'cliente.dart';

/// Con qué empieza el texto de un QR de cobro de AportaYa (`ContenidoDeQr.java`:
/// `PSNK1.<id>.<firma>`). La app solo mira la forma para saber adónde ir; que sea válido, de
/// quién es y cuánto vale lo dice el servidor.
final RegExp _formaDelCobro = RegExp(
  r'^PSNK1\.[A-Za-z0-9_-]{22}\.[A-Za-z0-9_-]{22}$',
);

/// El texto del cobro listo para mandar, o `null` si no es un QR de cobro de AportaYa.
String? cobroDesdeQr(String? texto) {
  final limpio = texto?.trim();
  return limpio != null && _formaDelCobro.hasMatch(limpio) ? limpio : null;
}

/// El QR de un banco o de otra red (indicador de formato EMV, el mismo criterio que
/// `ClasificadorDeQr.java`). Sirve para decir «es de otra red» en vez de «no es válido».
bool esQrDeOtraRed(String? texto) =>
    texto?.trim().startsWith('000201') ?? false;

/// El cobro que se está por pagar. **Vive solo en memoria**: el contenido de un QR de cobro es
/// un dato de pago y no va en la URL (regla 90.2.2 y contrato de `leerQr`), ni en la historia
/// del navegador, ni en un log.
class QrPorPagar extends Notifier<String?> {
  @override
  String? build() {
    ref.watch(generacionDeSesionProvider);
    return null;
  }

  void tomar(String contenido) => state = contenido;
}

final qrPorPagarProvider = NotifierProvider<QrPorPagar, String?>(
  QrPorPagar.new,
);

/// A quién y cuánto se va a pagar, tal como lo dijo el servidor (CU-12, `leerQr`).
class CobroLeido {
  const CobroLeido({
    required this.qrId,
    required this.contenido,
    required this.cuentaEnmascarada,
    required this.destinoDeConfirmacion,
    this.nombreDelNegocio,
    this.concepto,
    this.monto,
    this.moneda = 'BOB',
    this.expiraEn,
  });

  /// `negocio` (nucleo-financiero 2.2.0) viene solo si el QR es de un negocio, con su razón
  /// social verificada. Sin él, la pantalla lo dice; nunca se inventa un nombre.
  factory CobroLeido.desdeJson(String contenido, Map<String, dynamic> json) {
    final q = SalidaQrLeido.fromJson(json);
    return CobroLeido(
      qrId: q.qrId,
      contenido: contenido,
      cuentaEnmascarada: q.destinatario,
      destinoDeConfirmacion: json['destinoDeConfirmacion'] as String,
      nombreDelNegocio: nombreDelNegocioDe(json),
      concepto: textoONada(q.concepto),
      monto: q.monto?.monto,
      moneda: q.monto?.moneda.value ?? 'BOB',
      expiraEn: q.expiraEn,
    );
  }

  final String qrId;
  final String contenido;
  final String cuentaEnmascarada;

  /// Este QR y quien cobra, para ligar el código a ESTE pago (nucleo-financiero 3.0.0).
  final String destinoDeConfirmacion;
  final String? nombreDelNegocio;
  final String? concepto;

  /// El importe que fija el QR (dinámico), o `null` si lo escribe quien paga (estático).
  final String? monto;
  final String moneda;
  final DateTime? expiraEn;
}

String? nombreDelNegocioDe(Map<String, dynamic> json) => switch (json) {
  {'negocio': {'nombre': final nombre}} => textoONada(nombre),
  _ => null,
};

/// Un texto con algo escrito, o `null`: un nombre en blanco es un nombre que falta.
String? textoONada(Object? valor) {
  final limpio = valor is String ? valor.trim() : '';
  return limpio.isEmpty ? null : limpio;
}

/// Lee el cobro del QR escaneado. **No paga nada.** `null` = no hay ningún QR tomado (se entró
/// a la pantalla sin escanear, o se recargó la página en la web).
final cobroLeidoProvider = FutureProvider.autoDispose<CobroLeido?>((ref) async {
  final contenido = ref.watch(qrPorPagarProvider);
  if (contenido == null) return null;
  try {
    final r = await ref
        .watch(dioProvider)
        .post<Map<String, dynamic>>(
          '/billetera/qr/lecturas',
          data: {'contenido': contenido},
        );
    return CobroLeido.desdeJson(contenido, r.data!);
  } catch (e) {
    throw errorDeDominio(e);
  }
});
