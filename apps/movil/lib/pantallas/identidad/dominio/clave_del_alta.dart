import '../textos_del_alta.dart';
import 'datos_del_alta.dart';
import 'validaciones.dart';

/// El mínimo del servidor (`PoliticaDeClave`). Vive acá como constante y no como
/// número suelto en el texto: el mensaje de ayuda lo lee de este valor.
const largoMinimoDeClave = 8;

/// Las reglas de la clave que se pueden decir antes de ir al servidor: espacios,
/// largo, y las dos comprobaciones que hace `PoliticaDeClave` contra el celular y el
/// documento, para no gastar un viaje ni dejar a alguien mirando un error genérico al
/// final del alta. El paso 1 y la clave al final del «continuar» usan esta misma.
String? errorDeClaveDelAlta(
  String clave,
  DatosPersonales datos, {
  required String sugerencia,
}) {
  final espacios = errorEspaciosEnClave(clave, sugerencia: sugerencia);
  if (espacios != null) return espacios;
  if (clave.length < largoMinimoDeClave) return TextosDelAlta.claveCorta;
  final celular = datos.telefono.replaceAll(RegExp(r'\D'), '');
  final documento = datos.numeroDocumento.replaceAll(RegExp(r'\D'), '');
  final sinEspacios = clave.replaceAll(RegExp(r'\s'), '');
  if (celular.length >= 4 && sinEspacios.contains(celular.substring(3))) {
    return TextosDelAlta.claveConTelefono;
  }
  if (documento.length >= 4 && sinEspacios.contains(documento)) {
    return TextosDelAlta.claveConDocumento;
  }
  return null;
}

/// La repetición de la clave (H6, 2026-12-04): vacía o distinta de [clave] no deja
/// avanzar. El error va en el campo «Repetí la contraseña», no en el de arriba.
String? errorDeClaveRepetida(String clave, String repetida) {
  if (repetida.isEmpty) return TextosDelAlta.claveRepetidaFalta;
  if (repetida != clave) return TextosDelAlta.claveNoCoincide;
  return null;
}
