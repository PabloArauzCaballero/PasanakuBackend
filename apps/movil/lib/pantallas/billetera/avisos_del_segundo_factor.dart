import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import '../../dominio/cu11_segundo_factor_de_retiro.dart';
import 'textos_del_retiro.dart';

/// El título y el detalle accionables de cada rechazo del segundo factor del retiro.
({String titulo, String detalle}) avisoDeLaFalla(FallaDelSegundoFactor f) =>
    switch (f) {
      FallaDelSegundoFactor.codigoIncorrecto => (
        titulo: TextosRetiro.tituloCodigoIncorrecto,
        detalle: TextosRetiro.detalleCodigoIncorrecto,
      ),
      FallaDelSegundoFactor.vencido => (
        titulo: TextosRetiro.tituloCodigoAgotado,
        detalle: TextosRetiro.codigoVencido,
      ),
      FallaDelSegundoFactor.agotado => (
        titulo: TextosRetiro.tituloCodigoAgotado,
        detalle: TextosRetiro.detalleCodigoAgotado,
      ),
      FallaDelSegundoFactor.demasiadosIntentos => (
        titulo: TextosRetiro.tituloDemasiadosIntentos,
        detalle: TextosRetiro.detalleDemasiadosIntentos,
      ),
      FallaDelSegundoFactor.sinConexion => (
        titulo: TextosRetiro.tituloSinConexionCodigo,
        detalle: TextosRetiro.detalleSinConexionCodigo,
      ),
      FallaDelSegundoFactor.sinFactorInscripto => (
        titulo: TextosRetiro.tituloSinFactor,
        detalle: TextosRetiro.detalleSinFactor,
      ),
      FallaDelSegundoFactor.enEnfriamiento => (
        titulo: TextosRetiro.tituloFactorEnEspera,
        detalle: TextosRetiro.detalleFactorEnEspera,
      ),
      FallaDelSegundoFactor.otra => (
        titulo: TextosRetiro.tituloNoSePudoConfirmar,
        detalle: TextosRetiro.detalleNoSePudoConfirmar,
      ),
    };

/// De dónde sale el código: la app de autenticación, un mensaje, o genérico si el desafío no lo dijo.
String explicacionDelCodigo(EstadoDelSegundoFactor e) {
  if (e.esTotp) return TextosRetiro.explicacionCodigoApp;
  if (e.sePuedeReenviar) return TextosRetiro.explicacionCodigoMensaje;
  return TextosRetiro.explicacionCodigoGenerica;
}

/// Mientras se abre el desafío: se dice qué está pasando.
class FilaPreparandoElCodigo extends StatelessWidget {
  const FilaPreparandoElCodigo({super.key});

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    return Row(
      children: [
        const SizedBox(
          width: 20,
          height: 20,
          child: CircularProgressIndicator(strokeWidth: 2),
        ),
        const SizedBox(width: Espacio.s3),
        Expanded(
          child: Text(
            TextosRetiro.abriendoSegundoFactor,
            style: Tipo.cuerpo.copyWith(color: t.text2),
          ),
        ),
      ],
    );
  }
}
