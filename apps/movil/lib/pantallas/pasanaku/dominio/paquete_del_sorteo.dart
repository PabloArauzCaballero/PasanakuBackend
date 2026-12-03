import 'package:aportaya_cliente_grupos/aportaya_cliente_grupos.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../dominio/cliente.dart';
import '../../../proveedores/sesion.dart';

/// CU-61 · el paquete publicado del sorteo de desempate (P-19), para que cualquiera
/// lo reproduzca. El orden de cobro sale de la calificación al iniciar el grupo
/// (ADR-059); el sorteo solo desempata a quienes no tienen historial.
final paqueteDelSorteoProvider = FutureProvider.autoDispose
    .family<PaqueteDelSorteo, String>((ref, sorteoId) async {
      ref.watch(generacionDeSesionProvider);
      final dio = ref.watch(dioProvider);
      try {
        final r = await DefaultApi(
          dio,
        ).consultarPaqueteDelSorteo(sorteoId: sorteoId);
        return r.data!;
      } catch (e) {
        throw errorDeDominio(e);
      }
    });
