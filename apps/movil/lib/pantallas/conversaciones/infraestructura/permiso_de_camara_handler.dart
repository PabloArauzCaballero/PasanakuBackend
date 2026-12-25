import 'package:flutter/foundation.dart';
import 'package:permission_handler/permission_handler.dart';

import '../dominio/permiso_de_camara.dart';

/// El adaptador real sobre `permission_handler`. En web el navegador pregunta al
/// abrir la cámara, y cualquier falla del canal nativo cuenta como «no».
class PermisoDeCamaraHandler implements PermisoDeCamara {
  const PermisoDeCamaraHandler();

  @override
  Future<bool> concedido() async {
    if (kIsWeb) return true;
    try {
      final estado = await Permission.camera.request();
      return estado.isGranted || estado.isLimited;
    } on Object {
      return false;
    }
  }
}
