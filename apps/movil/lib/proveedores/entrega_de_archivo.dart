import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../dominio/puertos/entrega_de_archivo.dart';
import '../infraestructura/entrega_de_archivo_del_sistema.dart';

final entregaDeArchivoProvider = Provider<EntregaDeArchivo>(
  (_) => const EntregaDeArchivoDelSistema(),
);
