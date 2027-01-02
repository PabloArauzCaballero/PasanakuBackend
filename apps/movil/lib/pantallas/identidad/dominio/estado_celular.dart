/// Lo que la app sabe del código del celular mientras dura el alta.
class EstadoCelular {
  const EstadoCelular({
    this.telefono = '',
    this.id,
    this.destino,
    this.venceEn,
    this.espera = 0,
    this.envios = 0,
    this.enviando = false,
    this.verificando = false,
    this.error,
  });

  final String telefono;

  /// La verificación que se manda con el alta.
  final String? id;
  final String? destino;

  /// Hasta cuándo vale lo pedido, incluida su confirmación.
  final DateTime? venceEn;

  /// Segundos antes de poder pedir otro; [envios] cuenta cuántos salieron.
  final int espera;
  final int envios;
  final bool enviando;
  final bool verificando;
  final String? error;

  /// Los avisos de «en curso» y el error no se arrastran de un estado al siguiente.
  EstadoCelular copiarCon({
    String? telefono,
    bool enviando = false,
    bool verificando = false,
    String? error,
  }) => EstadoCelular(
    telefono: telefono ?? this.telefono,
    id: id,
    destino: destino,
    venceEn: venceEn,
    espera: espera,
    envios: envios,
    enviando: enviando,
    verificando: verificando,
    error: error,
  );
}
