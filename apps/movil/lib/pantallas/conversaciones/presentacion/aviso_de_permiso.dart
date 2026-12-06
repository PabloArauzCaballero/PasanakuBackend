import 'package:flutter/material.dart';

import '../textos.dart';

/// Explica por qué falta el permiso y ofrece ir a Ajustes (el sistema no vuelve
/// a preguntar después de un «no»). Devuelve `true` si eligió ir a Ajustes.
Future<bool> avisarPermiso(
  BuildContext context, {
  required String titulo,
  required String explicacion,
}) async =>
    await showDialog<bool>(
      context: context,
      builder: (context) => AlertDialog(
        title: Text(titulo),
        content: Text(explicacion),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(context, false),
            child: const Text(TextosDelChat.ahoraNo),
          ),
          FilledButton(
            onPressed: () => Navigator.pop(context, true),
            child: const Text(TextosDelChat.abrirAjustes),
          ),
        ],
      ),
    ) ??
    false;
