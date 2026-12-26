/// Validación **de ayuda**, no de garantía (invariante 7 — el servidor protege).
/// Cada función devuelve el texto de error en voz de marca o `null`. Ninguna regla
/// de negocio (listas restrictivas, duplicados, licencia) se decide acá: eso lo
/// resuelve `identidad.yaml` y su implementación en `servicios/identidad`.
library;

import 'dart:math';

String? errorNombre(String valor) {
  final v = valor.trim();
  if (v.length < 2) return 'Escribí al menos dos letras.';
  if (v.length > 60) return 'Es demasiado largo.';
  return null;
}

/// Un campo de nombre opcional: vacío es válido; su obligatoriedad se decide por
/// el rol del campo y la validación combinada del formulario.
String? errorCampoDeNombre(String valor) {
  final v = valor.trim().replaceAll(RegExp(r'\s+'), ' ');
  if (v.isEmpty) return null;
  if (v.length > 30) return 'No puede pasar de 30 letras.';
  if (!RegExp(r"^[\p{L}]+(?:[ '-][\p{L}]+)*$", unicode: true).hasMatch(v)) {
    return 'Usá solo letras, apóstrofo o guion.';
  }
  return null;
}

String? errorNombres(String primerNombre, String segundoNombre) {
  if (primerNombre.trim().isEmpty) return 'Escribí tu primer nombre.';
  final error = errorCampoDeNombre(primerNombre);
  if (error != null) return error;
  final total = [primerNombre, segundoNombre]
      .where((parte) => parte.trim().isNotEmpty)
      .map((parte) => parte.trim().replaceAll(RegExp(r'\s+'), ' '))
      .join(' ')
      .length;
  if (total < 2) return 'Escribí tu primer nombre.';
  if (total > 60) {
    return 'Entre los dos nombres no pueden pasar de 60 letras.';
  }
  return null;
}

String? errorApellidos(String paterno, String materno) {
  if (paterno.trim().isEmpty && materno.trim().isEmpty) {
    return 'Escribí al menos un apellido.';
  }
  for (final valor in [paterno, materno]) {
    final error = errorCampoDeNombre(valor);
    if (error != null) return error;
  }
  final total = [paterno, materno]
      .where((parte) => parte.trim().isNotEmpty)
      .map((parte) => parte.trim().replaceAll(RegExp(r'\s+'), ' '))
      .join(' ')
      .length;
  if (total < 2) return 'Escribí al menos un apellido.';
  if (total > 60) return 'Los apellidos juntos no pueden pasar de 60 letras.';
  return null;
}

String? errorTelefono(String valor) {
  final v = valor.trim();
  if (!RegExp(r'^\+591\d{8}$').hasMatch(v)) {
    return 'Un celular boliviano se escribe +591 y ocho dígitos.';
  }
  return null;
}

/// Es ayuda: la regla es del servidor (AP-CU01-17 y AP-CU01-18). Cumplir los 18 hoy alcanza.
String? errorFechaNacimiento(DateTime? fecha, {DateTime? hoy}) {
  if (fecha == null) return 'Elegí una fecha.';
  final h = hoy ?? DateTime.now();
  final faltaElDia =
      h.month < fecha.month || (h.month == fecha.month && h.day < fecha.day);
  final edad = h.year - fecha.year - (faltaElDia ? 1 : 0);
  if (edad < 18) return 'Hay que ser mayor de edad para abrir cuenta.';
  return null;
}

/// El vencimiento del carnet. Hoy todavia vale: el documento vence al terminar ese dia.
/// Es ayuda: el servidor lo vuelve a comprobar con su propio reloj (AP-CU01-07).
String? errorVencimientoDocumento(DateTime? fecha, {DateTime? hoy}) {
  if (fecha == null) return 'Elegí hasta cuándo vale tu carnet.';
  final h = hoy ?? DateTime.now();
  final dia = DateTime(h.year, h.month, h.day);
  if (DateTime(fecha.year, fecha.month, fecha.day).isBefore(dia)) {
    return 'Tu carnet está vencido. Para abrir la cuenta hace falta uno vigente.';
  }
  return null;
}

String? errorDocumento(String valor) {
  final numero = valor.trim();
  if (!RegExp(r'^\d{5,10}$').hasMatch(numero)) {
    return 'Escribí un número de CI de entre 5 y 10 dígitos.';
  }
  return null;
}

const errorSoloEspacios = 'La contraseña no puede ser solo espacios.';

String? errorContrasena(String valor) {
  // Ocho espacios cumplían «ocho caracteres» (2026-10-19).
  if (valor.isNotEmpty && valor.trim().isEmpty) return errorSoloEspacios;
  if (tieneEspacios(valor)) return 'La contraseña no puede llevar espacios.';
  if (valor.length < 8) return 'Ocho caracteres como mínimo.';
  if (!RegExp(r'[0-9]').hasMatch(valor)) return 'Sumale al menos un número.';
  return null;
}

/// Al ingresar solo se descarta lo que nunca puede ser una contraseña: vacía o de
/// puros espacios. Lo demás lo decide el servidor.
String? errorContrasenaDeIngreso(String valor) =>
    valor.isNotEmpty && valor.trim().isEmpty ? errorSoloEspacios : null;

bool contrasenaDeIngresoValida(String valor) =>
    valor.length >= 8 && errorContrasenaDeIngreso(valor) == null;

double fortalezaContrasena(String valor) {
  var puntos = 0;
  if (valor.length >= 8) puntos += 1;
  if (valor.length >= 12) puntos += 1;
  if (RegExp(r'[0-9]').hasMatch(valor)) puntos += 1;
  if (RegExp(r'[A-Z]').hasMatch(valor)) puntos += 1;
  if (RegExp(r'[^A-Za-z0-9]').hasMatch(valor)) puntos += 1;
  return puntos / 5;
}

/// El número de CI boliviano NO es único: se repite entre departamentos. Lo que lo
/// desambigua es la extensión, y sin ella el servidor no puede distinguir a dos
/// personas distintas con el mismo número.
String? errorLugarExpedicion(String? valor) {
  if (valor == null || valor.isEmpty) {
    return 'Elegí dónde te expidieron el carnet.';
  }
  return null;
}

/// Validación de ayuda, no de garantía: un correo solo se comprueba mandándole algo.
/// Acá se atajan los errores de tipeo, que son casi todos.
String? errorCorreo(String valor) {
  final v = valor.trim();
  if (v.isEmpty) return 'Escribí tu correo.';
  if (!RegExp(r'^[^@\s]+@[^@\s.]+\.[^@\s]+$').hasMatch(v)) {
    return 'Revisá el correo: le falta el arroba o el punto.';
  }
  return null;
}

/// Una contraseña nueva no lleva espacios en ningún lado (2026-10-19): el alta los
/// aceptaba y después se entraba con otra cosa sin darse cuenta.
bool tieneEspacios(String valor) => RegExp(r'\s').hasMatch(valor);

/// El aviso del alta cuando la contraseña lleva espacios, con una [sugerencia] que
/// cumple todas las reglas. `null` si no hay espacios.
String? errorEspaciosEnClave(String valor, {required String sugerencia}) =>
    tieneEspacios(valor)
    ? 'La contraseña no puede llevar espacios. Juntá las palabras, por '
          'ejemplo: $sugerencia'
    : null;

const _palabrasDeSugerencia = [
  'Ahorro',
  'Turno',
  'Cuota',
  'Grupo',
  'Meta',
  'Aporte',
  'Plan',
  'Futuro',
];

/// Una contraseña de ejemplo válida: dos palabras y cuatro cifras al azar, todo junto
/// para que no se parta en dos renglones (por ej. `Turno4821Meta`). Cuatro cifras nunca alcanzan para contener el celular ni el
/// carnet, así que siempre pasa las reglas del alta.
String sugerirContrasena([Random? azar]) {
  final r = azar ?? Random.secure();
  String palabra() =>
      _palabrasDeSugerencia[r.nextInt(_palabrasDeSugerencia.length)];
  final cifras = (1000 + r.nextInt(9000)).toString();
  return '${palabra()}$cifras${palabra()}';
}
