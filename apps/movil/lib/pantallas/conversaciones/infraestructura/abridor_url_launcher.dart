import 'package:url_launcher/url_launcher.dart';

import '../dominio/mapas.dart';

/// [AbridorDeMapas] con `url_launcher` (BSD-3): fuera de la app, nunca un WebView.
class AbridorUrlLauncher implements AbridorDeMapas {
  const AbridorUrlLauncher();

  @override
  Future<bool> abrir(Uri url) async {
    try {
      return await launchUrl(url, mode: LaunchMode.externalApplication);
    } on Object {
      return false;
    }
  }
}
