import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/errores.dart';
import 'package:aportaya_diseno/organismos/estado_vacio.dart';
import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../../dominio/errores.dart';
import 'dominio/enlace_del_grupo.dart';
import 'textos_enlace_del_grupo.dart';

/// ¿El servidor dice que el enlace venció o lo anularon (`AP-CU69-11`, grupos.yaml en
/// `consultar` y `solicitudes`)? Es una regla del enlace, no una falla: reintentar con el
/// mismo código da lo mismo, así que no se ofrece (UX-M-05).
bool esEnlaceQueYaNoSirve(Object? error) =>
    error is ErrorDeApi && error.codigo == codigoEnlaceInvalido;

/// Un rechazo del pedido que la app no sabe explicar todavía (regla del grupo sin texto
/// propio): se dice que es una regla del grupo, no «algo salió mal de nuestro lado».
String textoDelPedidoRechazado(Object error) {
  if (error is ErrorDeApi &&
      error.estado == 422 &&
      !tieneMensajePropio(error.codigo)) {
    return TextosEnlaceDelGrupo.pedidoNoAceptado;
  }
  return error is ErrorPresentable
      ? error.mensaje
      : TextosEnlaceDelGrupo.pedidoNoEnviado;
}

/// El enlace ya no sirve: se dice por qué y la salida es escanear otro QR, sin reintento.
class EnlaceQueYaNoSirve extends StatelessWidget {
  const EnlaceQueYaNoSirve({super.key});

  @override
  Widget build(BuildContext context) => EstadoVacio(
    titulo: TextosEnlaceDelGrupo.enlaceYaNoSirveTitulo,
    mensaje: TextosEnlaceDelGrupo.enlaceYaNoSirveDetalle,
    icono: IconosDeMarca.escanear,
    accion: Boton(
      key: const ValueKey('escanear-otro-qr'),
      texto: TextosEnlaceDelGrupo.escanearOtroQr,
      variante: BotonVariante.primario,
      onPressed: () => context.push('/pasanaku/escanear'),
    ),
  );
}
