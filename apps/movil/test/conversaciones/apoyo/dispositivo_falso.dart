import 'package:aportaya_movil/dominio/puertos/ajustes_del_sistema.dart';
import 'package:aportaya_movil/dominio/puertos/camara.dart';

/// Dobles de hardware (regla 65): Linux no tiene cámara ni Ajustes del teléfono.
class CamaraFalsa implements Camara {
  String? ruta = '/tmp/sintetica/foto.JPG';
  final llamadas = <String>[];

  @override
  Future<String?> capturar({required bool esDocumento}) async {
    llamadas.add('capturar');
    return ruta;
  }

  @override
  Future<String?> elegirDeLasFotos() async {
    llamadas.add('galeria');
    return ruta;
  }
}

class AjustesFalsos implements AjustesDelSistema {
  int abiertos = 0;
  @override
  Future<bool> abrir() async {
    abiertos++;
    return true;
  }
}
