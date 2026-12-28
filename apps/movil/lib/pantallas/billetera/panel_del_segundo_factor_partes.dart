part of 'panel_del_segundo_factor.dart';

/// De dónde sale el código, según el factor que dijo el servidor.
String explicacionDelSegundoFactor(
  EstadoDelSegundoFactor e,
  TextosDeLoQueSeConfirma textos,
) {
  if (e.esTotp) return TextosSegundoFactorDeRetiro.explicacionCodigoApp;
  if (e.sePuedeReenviar) {
    return textos.explicacionMensaje;
  }
  return textos.explicacionGenerica;
}

/// El título y el detalle de cada rechazo: siempre con una salida.
({String titulo, String detalle}) avisoDelSegundoFactor(
  FallaDelSegundoFactor f,
  TextosDeLoQueSeConfirma textos,
  DateTime? habilitadoDesde,
) => switch (f) {
  FallaDelSegundoFactor.codigoIncorrecto => (
    titulo: TextosSegundoFactorDeRetiro.tituloCodigoIncorrecto,
    detalle: TextosSegundoFactorDeRetiro.detalleCodigoIncorrecto,
  ),
  FallaDelSegundoFactor.vencido => (
    titulo: TextosSegundoFactorDeRetiro.tituloCodigoAgotado,
    detalle: textos.codigoVencido,
  ),
  FallaDelSegundoFactor.agotado => (
    titulo: TextosSegundoFactorDeRetiro.tituloCodigoAgotado,
    detalle: textos.codigoAgotado,
  ),
  FallaDelSegundoFactor.demasiadosIntentos => (
    titulo: TextosSegundoFactorDeRetiro.tituloDemasiadosIntentos,
    detalle: TextosSegundoFactorDeRetiro.detalleDemasiadosIntentos,
  ),
  FallaDelSegundoFactor.sinConexion => (
    titulo: TextosSegundoFactorDeRetiro.tituloSinConexionCodigo,
    detalle: TextosSegundoFactorDeRetiro.detalleSinConexionCodigo,
  ),
  FallaDelSegundoFactor.sinFactorInscripto => (
    titulo: TextosSegundoFactorDeRetiro.tituloSinFactor,
    detalle: textos.sinFactor,
  ),
  FallaDelSegundoFactor.enEnfriamiento => (
    titulo: TextosSegundoFactorDeRetiro.tituloFactorEnEspera,
    detalle: habilitadoDesde == null
        ? textos.factorEnEspera
        : TextosSegundoFactorDeRetiro.habilitadoDesde(habilitadoDesde),
  ),
  FallaDelSegundoFactor.cuentaEnEspera => (
    titulo: TextosSegundoFactorDeRetiro.tituloCuentaEnEspera,
    detalle: TextosSegundoFactorDeRetiro.cuentaEnEspera(habilitadoDesde),
  ),
  FallaDelSegundoFactor.sinCodigoPorAhora => (
    titulo: TextosSegundoFactorDeRetiro.tituloSinCodigo,
    detalle: TextosSegundoFactorDeRetiro.detalleSinCodigo(habilitadoDesde),
  ),
  FallaDelSegundoFactor.otra => (
    titulo: TextosSegundoFactorDeRetiro.tituloNoSePudoConfirmar,
    detalle: TextosSegundoFactorDeRetiro.detalleNoSePudoConfirmar,
  ),
};

/// El rechazo, con el botón para activar el autenticador cuando esa es una salida.
class _Aviso extends StatelessWidget {
  const _Aviso({
    required this.falla,
    required this.aviso,
    required this.alActivarElFactor,
  });

  final FallaDelSegundoFactor falla;
  final ({String titulo, String detalle}) aviso;
  final VoidCallback? alActivarElFactor;

  @override
  Widget build(BuildContext context) {
    final salida = switch (falla) {
      FallaDelSegundoFactor.sinFactorInscripto =>
        TextosSegundoFactorDeRetiro.activarSegundoFactor,
      FallaDelSegundoFactor.sinCodigoPorAhora =>
        TextosSegundoFactorDeRetiro.activarAutenticador,
      _ => null,
    };
    return Alerta(
      titulo: aviso.titulo,
      detalle: aviso.detalle,
      tono: Tono.error,
      accion: salida == null
          ? null
          : TextButton(onPressed: alActivarElFactor, child: Text(salida)),
    );
  }
}

class _Preparando extends StatelessWidget {
  const _Preparando();

  @override
  Widget build(BuildContext context) => Row(
    children: [
      const SizedBox(
        width: 20,
        height: 20,
        child: CircularProgressIndicator(strokeWidth: 2),
      ),
      const SizedBox(width: Espacio.s3),
      Expanded(
        child: Text(
          TextosSegundoFactorDeRetiro.abriendoSegundoFactor,
          style: Tipo.cuerpo.copyWith(color: Tokens.of(context).text2),
        ),
      ),
    ],
  );
}

class _Reenviar extends StatelessWidget {
  const _Reenviar({required this.espera, required this.alReenviar});

  final int espera;
  final VoidCallback? alReenviar;

  @override
  Widget build(BuildContext context) => Center(
    child: TextButton(
      onPressed: espera > 0 ? null : alReenviar,
      child: Text(
        espera > 0
            ? TextosSegundoFactorDeRetiro.reenviarEn(espera)
            : TextosSegundoFactorDeRetiro.reenviarCodigo,
      ),
    ),
  );
}

/// Cuánto falta para que venza, también para lectores de pantalla; `null` si ya venció.
class _Vencimiento extends StatelessWidget {
  const _Vencimiento({required this.segundos, required this.vencido});

  final int? segundos;
  final String vencido;

  @override
  Widget build(BuildContext context) => Semantics(
    container: true,
    child: Text(
      segundos == null
          ? vencido
          : TextosSegundoFactorDeRetiro.venceEn(segundos!),
      style: Tipo.cuerpoChico.copyWith(color: Tokens.of(context).text2),
    ),
  );
}
