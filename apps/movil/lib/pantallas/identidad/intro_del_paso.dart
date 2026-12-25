import 'dominio/estado_alta.dart';
import 'textos.dart';
import 'textos_del_alta.dart';

/// La línea de contexto de cada paso, o `null` si el paso ya se explica solo: el primero
/// trae su advertencia (salvo al retomar), el del código dice adónde llegó, y el contrato
/// abre con «Último paso».
String? introDelPaso(PasoAlta paso, {bool retomando = false}) => switch (paso) {
  PasoAlta.cuenta => retomando ? null : TextosIdentidad.registroIntro,
  PasoAlta.correo => null,
  PasoAlta.documento => TextosDelAlta.introDocumento,
  PasoAlta.datos => TextosDelAlta.introDatos,
  PasoAlta.actividad => TextosDelAlta.introActividad,
  PasoAlta.contrato => null,
};
