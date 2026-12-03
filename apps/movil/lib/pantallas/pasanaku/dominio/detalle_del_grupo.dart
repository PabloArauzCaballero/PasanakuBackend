import 'package:aportaya_cliente_grupos/aportaya_cliente_grupos.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../dominio/cliente.dart';
import '../../../proveedores/sesion.dart';

/// El grupo visto por dentro (2026-10-20): resumen, una fila por cupo con nombre,
/// estado y turno, y si me toca firmar. Lo decide el servidor; la app
/// solo pinta lo que viene.
final detalleDelGrupoProvider = FutureProvider.autoDispose
    .family<DetalleDelGrupo, String>((ref, grupoId) async {
      ref.watch(generacionDeSesionProvider);
      try {
        final r = await DefaultApi(
          ref.read(dioProvider),
        ).consultarDetalleDelGrupo(grupoId: grupoId);
        return r.data!;
      } catch (e) {
        throw errorDeDominio(e);
      }
    });

/// Firmar el reglamento: se manda el hash del texto que la persona leyó. La firma
/// no conforma el grupo: solo `/inicio` lo hace (P-17.3).
final firmarReglamentoProvider =
    Provider<Future<void> Function(String grupoId, String hash)>((ref) {
      return (grupoId, hash) async {
        try {
          await DefaultApi(ref.read(dioProvider)).firmarReglamentoDelGrupo(
            grupoId: grupoId,
            entradaFirmaDeReglamento: EntradaFirmaDeReglamento(
              hashReglamento: hash,
              aceptaReglamento: true,
            ),
          );
        } catch (e) {
          throw errorDeDominio(e);
        }
      };
    });
