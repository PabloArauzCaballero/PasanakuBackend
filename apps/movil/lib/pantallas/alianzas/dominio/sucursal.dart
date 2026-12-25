import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../dominio/cliente.dart';
import '../../../dominio/errores.dart';
import '../../../proveedores/sesion.dart';
import '../../conversaciones/dominio/coordenada.dart';
import 'errores_de_la_tienda.dart';
import 'lectura_de_la_tienda.dart';

/// Un tramo de atención (`TramoHorario`): día ISO (1 = lunes … 7 = domingo) y horas «HH:MM» de
/// Bolivia; `cierra` puede ser «24:00», el fin del día.
typedef TramoDeHorario = ({int dia, String abre, String cierra});

/// Una sucursal ACTIVA del comercio, donde se retira. Si el punto no es una coordenada válida
/// queda sin mapa: no se dibuja un lugar inventado.
class SucursalDeRetiro {
  const SucursalDeRetiro({
    required this.id,
    required this.nombre,
    required this.direccion,
    required this.ciudad,
    this.referencia,
    this.punto,
    this.horario = const [],
  });

  final String id;
  final String nombre;
  final String direccion;
  final String ciudad;
  final String? referencia;
  final Coordenada? punto;

  /// Un día sin tramo está cerrado; **vacío** = horario a consultar.
  final List<TramoDeHorario> horario;
}

/// Bolivia no tiene horario de verano: siempre UTC−4.
const _bolivia = Duration(hours: 4);

/// Si atiende en este momento y hasta cuándo. `null` si el horario es a consultar: no se afirma
/// «cerrado» sin saberlo.
({bool abierta, String? hasta})? atiendeAhora(
  SucursalDeRetiro s,
  DateTime ahora,
) {
  if (s.horario.isEmpty) return null;
  final local = ahora.toUtc().subtract(_bolivia);
  final hora =
      '${'${local.hour}'.padLeft(2, '0')}:${'${local.minute}'.padLeft(2, '0')}';
  for (final h in s.horario) {
    if (h.dia == local.weekday &&
        hora.compareTo(h.abre) >= 0 &&
        hora.compareTo(h.cierra) < 0) {
      return (abierta: true, hasta: h.cierra);
    }
  }
  return (abierta: false, hasta: null);
}

/// Las sucursales de un comercio (CU-168, `GET /publicidad/socios/{id}/sucursales`), por nombre.
/// Vacía = no cargó ninguna; también si el servidor todavía no tiene la operación (404/501): en
/// los dos casos la entrega se acuerda por mensaje.
final sucursalesDelSocioProvider = FutureProvider.autoDispose
    .family<List<SucursalDeRetiro>, String>((ref, socioId) async {
      ref.watch(generacionDeSesionProvider);
      try {
        final r = await ref
            .read(dioProvider)
            .get<Json>(
              '/publicidad/socios/${Uri.encodeComponent(socioId)}/sucursales',
            );
        return sucursalesDesde(r.data!['items']);
      } catch (e) {
        final error = errorDeDominio(e);
        if (error is ErrorDeApi &&
            (error.estado == 404 || error.estado == 501)) {
          return const [];
        }
        throw errorDeLaTienda(e);
      }
    });

/// La sucursal que la persona tocó para una oferta: la de la ficha es la misma de la hoja de
/// compra.
class SucursalElegida extends Notifier<String?> {
  SucursalElegida(this.publicacionId);
  final String publicacionId;

  @override
  String? build() {
    ref.watch(generacionDeSesionProvider);
    return null;
  }

  void elegir(String sucursalId) => state = sucursalId;
}

final sucursalElegidaProvider = NotifierProvider.autoDispose
    .family<SucursalElegida, String?, String>(SucursalElegida.new);
