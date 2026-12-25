import 'package:aportaya_movil/dominio/puertos/grabadora_de_audio.dart';

/// Doble declarado del puerto de grabación (regla 65): sin micrófono en Linux.
class GrabadoraFalsa implements GrabadoraDeAudio {
  PermisoDeMicrofono permiso = PermisoDeMicrofono.concedido;
  List<int>? bytes = [1, 2, 3];
  final llamadas = <String>[];

  @override
  Future<PermisoDeMicrofono> pedirPermiso() async {
    llamadas.add('permiso');
    return permiso;
  }

  @override
  Future<void> empezar() async => llamadas.add('empezar');

  @override
  Future<List<int>?> detener() async {
    llamadas.add('detener');
    return bytes;
  }

  @override
  Future<void> cancelar() async => llamadas.add('cancelar');
}
