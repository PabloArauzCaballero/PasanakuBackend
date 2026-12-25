import 'package:aportaya_cliente_nucleofinanciero/aportaya_cliente_nucleofinanciero.dart'
    show Dinero, SalidaRetiro;
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../proveedores/sesion.dart';
import 'cliente.dart';

/// En qué está un retiro, como lo entiende la persona. Los nombres del servidor se traducen acá
/// y en ningún otro lado (`MiRetiro.estado`, nucleo-financiero 2.2.0).
enum EtapaDeRetiro {
  /// Saldo retenido, por salir hacia el banco.
  solicitado,

  /// El banco lo tiene; todavía no se sabe el final.
  enProceso,

  /// El proveedor confirmó el pago. **Lo único que se muestra como acreditado** (regla 91.3).
  acreditado,

  /// No salió; el saldo volvió al disponible.
  rechazado,

  /// Se había pagado y se devolvió.
  devuelto,

  /// Un estado que esta versión de la app no conoce: se dice, no se adivina.
  desconocido;

  static EtapaDeRetiro desde(String? codigo) => switch (codigo) {
    'PENDIENTE' || 'AUTORIZADA' => solicitado,
    'EN_PROCESO' => enProceso,
    'PAGADA' => acreditado,
    'RECHAZADA' => rechazado,
    'REVERSADA' => devuelto,
    _ => desconocido,
  };

  bool get esFinal =>
      this == acreditado || this == rechazado || this == devuelto;
}

/// Un retiro propio (`MiRetiro`). La forma se lee a mano porque el cliente generado de esta rama
/// todavía no lo trae; los importes son las cadenas del servidor.
class RetiroPropio {
  const RetiroPropio({
    required this.ordenId,
    required this.etapa,
    required this.neto,
    required this.costo,
    required this.moneda,
    this.monto,
    this.solicitadoEn,
    this.resueltoEn,
    this.entidadFinanciera,
    this.enmascarado,
  });

  factory RetiroPropio.desdeJson(Map<String, dynamic> j) {
    Dinero dinero(String campo) =>
        Dinero.fromJson(j[campo] as Map<String, dynamic>);
    final destino = j['destino'] as Map<String, dynamic>?;
    final neto = dinero('montoNeto');
    return RetiroPropio(
      ordenId: j['ordenRetiroId'] as String,
      etapa: EtapaDeRetiro.desde(j['estado'] as String?),
      monto: dinero('monto').monto,
      costo: dinero('costoRetiro').monto,
      neto: neto.monto,
      moneda: neto.moneda.value,
      solicitadoEn: DateTime.parse(j['solicitadoEn'] as String),
      resueltoEn: DateTime.tryParse('${j['resueltoEn']}'),
      entidadFinanciera: destino?['entidadFinanciera'] as String?,
      enmascarado: destino?['enmascarado'] as String?,
    );
  }

  /// Lo que se sabe apenas se pide, antes de la primera consulta del estado.
  factory RetiroPropio.recienPedido(SalidaRetiro s) => RetiroPropio(
    ordenId: s.ordenRetiroId,
    etapa: EtapaDeRetiro.desde(s.estado.value),
    neto: s.montoNeto.monto,
    costo: s.costoRetiro.monto,
    moneda: s.montoNeto.moneda.value,
  );

  final String ordenId;
  final EtapaDeRetiro etapa;
  final String? monto;
  final String costo;
  final String neto;
  final String moneda;
  final DateTime? solicitadoEn;
  final DateTime? resueltoEn;
  final String? entidadFinanciera;
  final String? enmascarado;

  /// La cifra que importa según cómo terminó: lo que llega a la cuenta; o, si no llegó, el monto
  /// entero, que es lo que se había separado del saldo. Las dos vienen del servidor.
  String get cifraPrincipal =>
      etapa == EtapaDeRetiro.rechazado || etapa == EtapaDeRetiro.devuelto
      ? monto ?? neto
      : neto;
}

/// Cuántos retiros se muestran en «Retirar»: los que pueden seguir en camino.
const retirosAMostrar = 5;

/// Los últimos retiros de la billetera, del más nuevo al más viejo (`listarMisRetiros`).
final misRetirosProvider = FutureProvider.autoDispose
    .family<List<RetiroPropio>, String>((ref, cuentaId) async {
      ref.watch(generacionDeSesionProvider);
      try {
        final r = await ref
            .watch(dioProvider)
            .get<Map<String, dynamic>>(
              '/billetera/$cuentaId/retiros',
              queryParameters: const {'limite': retirosAMostrar},
            );
        return [
          for (final j in r.data!['items'] as List<dynamic>)
            RetiroPropio.desdeJson(j as Map<String, dynamic>),
        ];
      } catch (e) {
        throw errorDeDominio(e);
      }
    });
