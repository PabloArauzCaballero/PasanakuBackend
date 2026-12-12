import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../dominio/puertos/almacen_seguro.dart';
import '../proveedores/sesion.dart';

/// SEG-005 (F1.L3.M09): el código de invitación es una credencial. Mientras la persona
/// ingresa o crea su cuenta se guarda en el almacén seguro del dispositivo y la URL de
/// ingreso lleva solo este marcador: ni el path ni la query de `/ingreso` o `/registro`
/// contienen el secreto.
const rutaDeInvitacionPendiente = '/pasanaku/unirse/pendiente';

const _clave = 'invitacion-pendiente';

class InvitacionPendiente {
  InvitacionPendiente(this._almacen);
  final AlmacenSeguro _almacen;

  Future<void> guardar(String codigo) => _almacen.guardar(_clave, codigo);

  Future<String?> leer() => _almacen.leer(_clave);

  Future<void> olvidar() => _almacen.borrar(_clave);
}

final invitacionPendienteProvider = Provider<InvitacionPendiente>(
  (ref) => InvitacionPendiente(ref.watch(almacenSeguroProvider)),
);
