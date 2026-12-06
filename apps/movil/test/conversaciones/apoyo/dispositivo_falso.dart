import 'package:aportaya_movil/dominio/puertos/ajustes_del_sistema.dart';
import 'package:aportaya_movil/dominio/puertos/camara.dart';
import 'package:aportaya_movil/dominio/puertos/ubicacion_del_dispositivo.dart';
import 'package:aportaya_movil/pantallas/conversaciones/dominio/mapas.dart';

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

/// GPS falso (regla 65).
class UbicacionFalsa implements UbicacionDelDispositivo {
  LecturaDeUbicacion lectura = const LecturaDeUbicacion.punto(
    -1649554,
    -6813362,
  );
  int lecturas = 0;

  @override
  Future<LecturaDeUbicacion> leer() async {
    lecturas++;
    return lectura;
  }
}

/// Registra qué URL de mapas se habría abierto.
class AbridorFalso implements AbridorDeMapas {
  final abiertas = <Uri>[];
  @override
  Future<bool> abrir(Uri url) async {
    abiertas.add(url);
    return true;
  }
}
