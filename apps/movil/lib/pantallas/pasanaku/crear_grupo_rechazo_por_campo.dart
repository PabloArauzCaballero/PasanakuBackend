import 'package:aportaya_diseno/dinero/formatear.dart';

import '../../dominio/errores.dart';
import 'crear_grupo_textos.dart';
import 'dominio/cu20_crear_grupo.dart';
import 'tope_del_recargo.dart';

/// El mensaje que va en cada campo del formulario, o `null` si ese campo está bien.
typedef ErroresDeCampo = ({
  String? nombre,
  String? monto,
  String? cupos,
  String? tope,
});

const ErroresDeCampo sinErroresDeCampo = (
  nombre: null,
  monto: null,
  cupos: null,
  tope: null,
);

/// Si el rechazo señala un dato del formulario (regla 95.3.2): AP-CU20-07, AP-CU20-11 o un
/// `detalle.campo` que nombre uno de los campos. El resto se dice arriba del botón.
bool senalaUnCampo(Object? error) =>
    error is ErrorDeApi &&
    (error.codigo == 'AP-CU20-07' ||
        error.codigo == 'AP-CU20-11' ||
        _campos.contains(error.campoDelServidor));

/// AP-CU20-07: lo marcado se pasa de lo que permite la etapa.
bool esDeEtapa(Object? error) =>
    error is ErrorDeApi && error.codigo == 'AP-CU20-07';

const _campos = {'nombre', 'montoAporte', 'cupos'};

/// Reparte el rechazo en los campos, comparando los topes del servidor con lo que está
/// elegido **ahora**: cuando la persona corrige, el mensaje de ese campo se va solo.
ErroresDeCampo erroresDeCampo(
  Object? error, {
  required String? monto,
  required int cupos,
  String? tope,
}) {
  if (!senalaUnCampo(error)) return sinErroresDeCampo;
  final api = error! as ErrorDeApi;
  if (api.codigo == 'AP-CU20-11') {
    return (
      nombre: null,
      monto: null,
      cupos: null,
      tope: _topeRechazado(api, tope),
    );
  }
  if (api.codigo != 'AP-CU20-07') {
    return (
      nombre: api.campoDelServidor == 'nombre' ? api.mensaje : null,
      monto: api.campoDelServidor == 'montoAporte' ? api.mensaje : null,
      cupos: api.campoDelServidor == 'cupos' ? api.mensaje : null,
      tope: null,
    );
  }
  if (api is! ExcesoDeEtapa) {
    return (
      nombre: null,
      monto: TextosCrearGrupo.etapaSinTopes,
      cupos: TextosCrearGrupo.etapaSinTopes,
      tope: null,
    );
  }
  final maxCupos = api.cuposMax;
  return (
    nombre: null,
    monto: _montoExcedido(monto, api.aporteMax),
    cupos: maxCupos != null && cupos > maxCupos
        ? TextosCrearGrupo.cuposExcedidos(maxCupos)
        : null,
    tope: null,
  );
}

/// Con el máximo que mandó el servidor. Si lo escrito no lo pasa, o no vino un máximo, vale el mensaje general mientras el
/// monto sea el que se rechazó: se va al cambiarlo o al dejar el campo vacío.
String? _topeRechazado(ErrorDeApi api, String? tope) {
  if (tope == null) return null;
  if (api is! TopeRechazado) return api.mensaje;
  final maximo = api.maximo;
  if (maximo != null && superaElTope(tope, maximo)) return topeExcedido(maximo);
  return tope == api.enviado ? api.mensaje : null;
}

String? _montoExcedido(String? monto, String? maximo) {
  if (monto == null || maximo == null) return null;
  try {
    if (centavosDe(monto) <= centavosDe(maximo)) return null;
    return TextosCrearGrupo.montoExcedido(
      formatearMonto(monto: maximo, moneda: 'BOB'),
    );
  } on FormatException {
    return null;
  }
}
