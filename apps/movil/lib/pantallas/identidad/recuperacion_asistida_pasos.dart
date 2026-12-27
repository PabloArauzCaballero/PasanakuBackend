import 'package:aportaya_diseno/atomos/campo.dart';
import 'package:aportaya_diseno/atomos/casilla.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/moleculas/intro_de_pantalla.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import 'aviso_de_fallo.dart';
import 'campos_de_sesion.dart';
import 'dominio/estado_recuperacion_asistida.dart';
import 'dominio/validaciones.dart' show errorCorreo;
import 'textos_de_clave_olvidada.dart';
import 'textos_de_recuperacion_asistida.dart';

/// Paso 1: de quién es la cuenta y a qué correo se le puede escribir ahora.
class PasoDatosDeAsistida extends StatelessWidget {
  const PasoDatosDeAsistida({
    super.key,
    required this.identificador,
    required this.correoNuevo,
    required this.estado,
    required this.onChanged,
    required this.perdioAutenticador,
    required this.onPerdioAutenticador,
  });

  final bool perdioAutenticador;
  final ValueChanged<bool> onPerdioAutenticador;
  final IdentificadorDeIngreso identificador;
  final TextEditingController correoNuevo;
  final EstadoAsistida estado;
  final VoidCallback onChanged;

  @override
  Widget build(BuildContext context) => Column(
    crossAxisAlignment: CrossAxisAlignment.stretch,
    children: [
      const IntroDePantalla(
        icono: IconosDeMarca.rostro,
        titulo: TextosDeAsistida.datosTitulo,
        explicacion: TextosDeAsistida.datosExplicacion,
      ),
      AvisoDeFallo(error: estado.error, trazaId: estado.trazaId),
      Tarjeta(
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            CampoDelIdentificador(
              identificador: identificador,
              habilitado: !estado.enviando,
              textoUsarCelular: TextosDeClaveOlvidada.usarCelular,
              textoUsarCorreo: TextosDeClaveOlvidada.usarCorreo,
              onChanged: onChanged,
            ),
            const SizedBox(height: Espacio.s3),
            Campo(
              key: const Key('campo-correo-nuevo'),
              etiqueta: TextosDeAsistida.correoNuevo,
              ayuda: TextosDeAsistida.correoNuevoAyuda,
              ejemplo: 'nombre@correo.com',
              icono: IconosDeMarca.correo,
              controlador: correoNuevo,
              habilitado: !estado.enviando,
              tipoDeTeclado: TextInputType.emailAddress,
              autocorreccion: false,
              sugerenciasDeAutocompletado: const [AutofillHints.email],
              error: correoNuevo.text.isEmpty
                  ? null
                  : errorCorreo(correoNuevo.text.trim()),
              onChanged: (_) => onChanged(),
            ),
            const SizedBox(height: Espacio.s2),
            Casilla(
              etiqueta: TextosDeAsistida.sinAutenticador,
              valor: perdioAutenticador,
              onChanged: estado.enviando ? null : onPerdioAutenticador,
            ),
          ],
        ),
      ),
    ],
  );
}

/// Paso 2: el código que prueba que ese correo es de quien pide.
class PasoCodigoDeAsistida extends StatelessWidget {
  const PasoCodigoDeAsistida({
    super.key,
    required this.codigo,
    required this.estado,
    required this.onChanged,
    required this.onOtroCorreo,
  });

  final TextEditingController codigo;
  final EstadoAsistida estado;
  final VoidCallback onChanged;
  final VoidCallback onOtroCorreo;

  @override
  Widget build(BuildContext context) => Column(
    crossAxisAlignment: CrossAxisAlignment.stretch,
    children: [
      IntroDePantalla(
        icono: IconosDeMarca.correo,
        titulo: TextosDeAsistida.codigoTitulo,
        explicacion: TextosDeAsistida.codigoExplicacion(estado.correoNuevo),
      ),
      AvisoDeFallo(error: estado.error, trazaId: estado.trazaId),
      Tarjeta(
        child: Campo(
          key: const Key('campo-codigo-de-correo'),
          etiqueta: TextosDeAsistida.codigo,
          ayuda: TextosDeClaveOlvidada.codigoAyuda,
          ejemplo: TextosDeClaveOlvidada.codigoEjemplo,
          icono: IconosDeMarca.correo,
          controlador: codigo,
          habilitado: !estado.enviando,
          tipoDeTeclado: TextInputType.number,
          autocorreccion: false,
          sugerenciasDeAutocompletado: const [AutofillHints.oneTimeCode],
          formateadores: [
            FilteringTextInputFormatter.digitsOnly,
            LengthLimitingTextInputFormatter(8),
          ],
          onChanged: (_) => onChanged(),
        ),
      ),
      const SizedBox(height: Espacio.s2),
      Align(
        alignment: Alignment.centerLeft,
        child: TextButton(
          onPressed: estado.enviando ? null : onOtroCorreo,
          child: const Text(TextosDeAsistida.otroCorreo),
        ),
      ),
    ],
  );
}
