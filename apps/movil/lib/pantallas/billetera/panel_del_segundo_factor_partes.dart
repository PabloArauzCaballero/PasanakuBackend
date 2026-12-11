part of 'panel_del_segundo_factor.dart';

/// De dónde sale el código, según el factor que dijo el servidor.
String explicacionDelSegundoFactor(EstadoDelSegundoFactor e) {
  if (e.esTotp) return TextosSegundoFactorDeRetiro.explicacionCodigoApp;
  if (e.sePuedeReenviar) {
    return TextosSegundoFactorDeRetiro.explicacionCodigoMensaje;
  }
  return TextosSegundoFactorDeRetiro.explicacionCodigoGenerica;
}

/// El título y el detalle de cada rechazo: siempre con una salida.
({String titulo, String detalle}) avisoDelSegundoFactor(
  FallaDelSegundoFactor f,
) => switch (f) {
  FallaDelSegundoFactor.codigoIncorrecto => (
    titulo: TextosSegundoFactorDeRetiro.tituloCodigoIncorrecto,
    detalle: TextosSegundoFactorDeRetiro.detalleCodigoIncorrecto,
  ),
  FallaDelSegundoFactor.vencido => (
    titulo: TextosSegundoFactorDeRetiro.tituloCodigoAgotado,
    detalle: TextosSegundoFactorDeRetiro.codigoVencido,
  ),
  FallaDelSegundoFactor.agotado => (
    titulo: TextosSegundoFactorDeRetiro.tituloCodigoAgotado,
    detalle: TextosSegundoFactorDeRetiro.detalleCodigoAgotado,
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
    detalle: TextosSegundoFactorDeRetiro.detalleSinFactor,
  ),
  FallaDelSegundoFactor.enEnfriamiento => (
    titulo: TextosSegundoFactorDeRetiro.tituloFactorEnEspera,
    detalle: TextosSegundoFactorDeRetiro.detalleFactorEnEspera,
  ),
  FallaDelSegundoFactor.otra => (
    titulo: TextosSegundoFactorDeRetiro.tituloNoSePudoConfirmar,
    detalle: TextosSegundoFactorDeRetiro.detalleNoSePudoConfirmar,
  ),
};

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
  const _Vencimiento({required this.segundos});

  final int? segundos;

  @override
  Widget build(BuildContext context) => Semantics(
    container: true,
    child: Text(
      segundos == null
          ? TextosSegundoFactorDeRetiro.codigoVencido
          : TextosSegundoFactorDeRetiro.venceEn(segundos!),
      style: Tipo.cuerpoChico.copyWith(color: Tokens.of(context).text2),
    ),
  );
}
