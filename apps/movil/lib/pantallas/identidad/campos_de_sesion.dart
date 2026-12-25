import 'package:aportaya_diseno/atomos/campo.dart';
import 'package:aportaya_diseno/atomos/campo_contrasena.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:flutter/material.dart';

import 'dominio/validaciones.dart';
import 'textos.dart';
import 'textos_del_alta.dart';

/// Con qué dice la persona quién es al entrar: su celular —por omisión, con el teclado
/// numérico y el `+591` ya puesto— o su correo, si toca «Entrar con mi correo».
/// El contrato acepta uno de los dos (`telefonoE164` o `correo`).
class IdentificadorDeIngreso {
  final telefono = TextEditingController();
  final correo = TextEditingController();
  bool porCorreo = false;

  /// Lo que va al servidor: `+591` y los ocho dígitos, o el correo sin espacios.
  String get valor {
    if (porCorreo) return correo.text.trim();
    final digitos = telefono.text.trim();
    return digitos.isEmpty ? '' : '+591$digitos';
  }

  bool get valido =>
      porCorreo ? errorCorreo(valor) == null : errorTelefono(valor) == null;

  void dispose() {
    telefono.dispose();
    correo.dispose();
  }
}

/// Campos del paso de credenciales del ingreso.
class CamposDeSesion extends StatelessWidget {
  const CamposDeSesion({
    super.key,
    required this.identificador,
    required this.contrasena,
    required this.onChanged,
  });

  final IdentificadorDeIngreso identificador;
  final TextEditingController contrasena;
  final VoidCallback onChanged;

  @override
  Widget build(BuildContext context) => Column(
    crossAxisAlignment: CrossAxisAlignment.stretch,
    children: [
      CampoDelIdentificador(identificador: identificador, onChanged: onChanged),
      const SizedBox(height: Espacio.s2),
      CampoContrasena(
        etiqueta: TextosIdentidad.contrasena,
        ejemplo: TextosDelAlta.ejemploContrasena,
        controlador: contrasena,
        error: errorContrasenaDeIngreso(contrasena.text),
        onChanged: (_) => onChanged(),
      ),
    ],
  );
}

/// El celular o el correo con que la persona dice quién es, con el cambio de uno a otro. Lo usan
/// el ingreso y la recuperación de la clave.
class CampoDelIdentificador extends StatelessWidget {
  const CampoDelIdentificador({
    super.key,
    required this.identificador,
    required this.onChanged,
    this.habilitado = true,
    this.textoUsarCelular = TextosIdentidad.sesionUsarCelular,
    this.textoUsarCorreo = TextosIdentidad.sesionUsarCorreo,
  });

  final IdentificadorDeIngreso identificador;
  final VoidCallback onChanged;
  final bool habilitado;
  final String textoUsarCelular;
  final String textoUsarCorreo;

  @override
  Widget build(BuildContext context) => Column(
    crossAxisAlignment: CrossAxisAlignment.stretch,
    children: [
      if (identificador.porCorreo)
        Campo(
          key: const Key('campo-correo-de-ingreso'),
          etiqueta: TextosIdentidad.correo,
          icono: IconosDeMarca.correo,
          ayuda: TextosIdentidad.sesionCorreoAyuda,
          ejemplo: TextosDelAlta.ejemploCorreo,
          controlador: identificador.correo,
          habilitado: habilitado,
          tipoDeTeclado: TextInputType.emailAddress,
          onChanged: (_) => onChanged(),
        )
      else
        Campo(
          etiqueta: TextosIdentidad.telefono,
          icono: IconosDeMarca.celular,
          prefijo: '+591',
          ayuda: TextosIdentidad.sesionCelularAyuda,
          ejemplo: TextosDelAlta.ejemploTelefono,
          controlador: identificador.telefono,
          habilitado: habilitado,
          tipoDeTeclado: TextInputType.phone,
          onChanged: (_) => onChanged(),
        ),
      Align(
        alignment: Alignment.centerLeft,
        child: TextButton(
          onPressed: !habilitado
              ? null
              : () {
                  identificador.porCorreo = !identificador.porCorreo;
                  onChanged();
                },
          child: Text(
            identificador.porCorreo ? textoUsarCelular : textoUsarCorreo,
          ),
        ),
      ),
    ],
  );
}
