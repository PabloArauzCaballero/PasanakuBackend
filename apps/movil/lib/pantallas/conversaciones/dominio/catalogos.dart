/// Los enumerados cerrados del contrato `conversaciones.yaml` 0.1.0, con su código
/// exacto. Un código que el contrato no tiene es un contrato roto: `desde` lanza
/// `FormatException` y la lectura de la página falla entera (no se pinta a medias).
library;

T _desde<T extends Enum>(
  List<T> valores,
  String Function(T) codigo,
  Object? v,
) {
  for (final x in valores) {
    if (codigo(x) == v) return x;
  }
  throw FormatException('Valor fuera del contrato: $v');
}

enum Lado {
  cliente('CLIENTE'),
  socio('SOCIO');

  const Lado(this.codigo);
  final String codigo;
  static Lado desde(Object? v) => _desde(values, (x) => x.codigo, v);
}

enum TipoMensaje {
  texto('TEXTO'),
  imagen('IMAGEN'),
  instantanea('INSTANTANEA'),
  audio('AUDIO'),
  ubicacion('UBICACION'),
  sistema('SISTEMA');

  const TipoMensaje(this.codigo);
  final String codigo;
  static TipoMensaje desde(Object? v) => _desde(values, (x) => x.codigo, v);

  bool get llevaAdjunto =>
      this == imagen || this == instantanea || this == audio;
}

enum EstadoMensaje {
  visible('VISIBLE'),
  enRevision('EN_REVISION'),
  borradoParaTodos('BORRADO_PARA_TODOS'),
  retirado('RETIRADO'),
  purgado('PURGADO');

  const EstadoMensaje(this.codigo);
  final String codigo;
  static EstadoMensaje desde(Object? v) => _desde(values, (x) => x.codigo, v);

  /// Fuera de VISIBLE y EN_REVISION el mensaje viaja sin contenido.
  bool get tieneContenido => this == visible || this == enRevision;
}

enum Reaccion {
  meGusta('ME_GUSTA'),
  meEncanta('ME_ENCANTA'),
  meDivierte('ME_DIVIERTE'),
  meSorprende('ME_SORPRENDE'),
  meEntristece('ME_ENTRISTECE'),
  gracias('GRACIAS');

  const Reaccion(this.codigo);
  final String codigo;
  static Reaccion desde(Object? v) => _desde(values, (x) => x.codigo, v);
}

enum Silencio {
  ninguno('NINGUNO'),
  ochoHoras('OCHO_HORAS'),
  unaSemana('UNA_SEMANA'),
  siempre('SIEMPRE');

  const Silencio(this.codigo);
  final String codigo;
  static Silencio desde(Object? v) => _desde(values, (x) => x.codigo, v);
}

enum MotivoDenuncia {
  acoso('ACOSO'),
  fraude('FRAUDE'),
  contenidoSexual('CONTENIDO_SEXUAL'),
  spam('SPAM'),
  datosPersonales('DATOS_PERSONALES'),
  otro('OTRO');

  const MotivoDenuncia(this.codigo);
  final String codigo;
}

enum TipoEvento {
  mensajeNuevo('MENSAJE_NUEVO'),
  mensajeBorrado('MENSAJE_BORRADO'),
  mensajeRetirado('MENSAJE_RETIRADO'),
  reaccion('REACCION'),
  entregado('ENTREGADO'),
  visto('VISTO'),
  conversacionActualizada('CONVERSACION_ACTUALIZADA');

  const TipoEvento(this.codigo);
  final String codigo;
  static TipoEvento desde(Object? v) => _desde(values, (x) => x.codigo, v);
}
