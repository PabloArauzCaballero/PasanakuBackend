import 'package:flutter/material.dart';

/// Desplaza hasta [clave] cuando ya se dibujó: un aviso arriba del formulario no se ve si la
/// persona bajó para escribir. Sin animación, como pide el movimiento reducido.
void llevarALaVista(GlobalKey clave) =>
    WidgetsBinding.instance.addPostFrameCallback((_) {
      final contexto = clave.currentContext;
      if (contexto != null) Scrollable.ensureVisible(contexto);
    });
