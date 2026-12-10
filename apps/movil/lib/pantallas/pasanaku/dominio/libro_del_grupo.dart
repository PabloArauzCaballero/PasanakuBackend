import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../proveedores/sesion.dart';

/// Una línea del libro de un grupo, tal como la lee el mayor. El importe es una CADENA decimal
/// con signo (`-250.00` sale del pozo); nunca `double` (regla 91.1.1) y siempre con su moneda.
class LineaDelLibro {
  const LineaDelLibro({
    required this.id,
    required this.concepto,
    required this.monto,
    required this.moneda,
    required this.fecha,
  });
  final String id;
  final String concepto;
  final String monto;
  final String moneda;
  final DateTime fecha;
}

/// H6.S2.M6 · el pozo y los movimientos del grupo. **Se leen del mayor, no se calculan**
/// (regla 91.1.5): el pozo llega ya resuelto por el dueño del mayor.
class LibroDelGrupo {
  const LibroDelGrupo({
    required this.pozo,
    required this.moneda,
    required this.lineas,
  });
  final String pozo;
  final String moneda;
  final List<LineaDelLibro> lineas;
}

/// El contrato que la pantalla consume: «dame el libro de este grupo». **Hueco declarado
/// (regla 65):** ningún servicio publica la lectura del mayor por grupo (CU-73 solo trae
/// integridad y conteo); dueño: `contabilidad`/`transparencia`. `null` = no hay contrato todavía:
/// la pantalla no dibuja ni pozo ni libro, no los inventa. Un fallo se propaga como excepción.
abstract interface class PuertoLibroDelGrupo {
  Future<LibroDelGrupo?> leer(String grupoId);
}

class PuertoLibroDelGrupoSinContrato implements PuertoLibroDelGrupo {
  const PuertoLibroDelGrupoSinContrato();
  @override
  Future<LibroDelGrupo?> leer(String grupoId) async => null;
}

final puertoLibroDelGrupoProvider = Provider<PuertoLibroDelGrupo>(
  (ref) => const PuertoLibroDelGrupoSinContrato(),
);

final libroDelGrupoProvider = FutureProvider.autoDispose
    .family<LibroDelGrupo?, String>((ref, grupoId) {
      ref.watch(generacionDeSesionProvider);
      return ref.watch(puertoLibroDelGrupoProvider).leer(grupoId);
    });
