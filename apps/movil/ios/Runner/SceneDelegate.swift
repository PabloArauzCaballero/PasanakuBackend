import Flutter
import UIKit

class SceneDelegate: FlutterSceneDelegate {

  private static let esquemaPropio = "aportaya"

  /// Con la app abierta, un enlace `aportaya://` llega al enrutador en el acto.
  ///
  /// Flutter 3.44.8 (`FlutterEngine.sendDeepLinkToFramework`) espera el primer cuadro en la
  /// cola global `QOS_CLASS_BACKGROUND` antes de mandar `pushRouteInformation`. Es la cola de
  /// menor prioridad del sistema: con el teléfono cargado, un enlace de invitación llegó 13 y
  /// 23 s tarde y después del enlace siguiente, así que la app terminaba en la invitación
  /// vieja (docs/trabajo/2026-12-05-deep-link-intermitente). Si la vista ya está pintando no
  /// hay primer cuadro que esperar: se manda el mismo mensaje por el mismo canal que usa el
  /// engine, sin el salto por esa cola. Cualquier otro caso (otro esquema, o Flutter todavía
  /// sin pintar) sigue el camino de Flutter.
  override func scene(_ scene: UIScene, openURLContexts URLContexts: Set<UIOpenURLContext>) {
    let propios = URLContexts.filter { $0.url.scheme == Self.esquemaPropio }
    guard !propios.isEmpty,
      let controlador = window?.rootViewController as? FlutterViewController,
      controlador.isDisplayingFlutterUI
    else {
      return super.scene(scene, openURLContexts: URLContexts)
    }
    for contexto in propios {
      controlador.engine.navigationChannel.invokeMethod(
        "pushRouteInformation", arguments: ["location": contexto.url.absoluteString])
    }
    let ajenos = URLContexts.subtracting(propios)
    if !ajenos.isEmpty {
      super.scene(scene, openURLContexts: ajenos)
    }
  }
}
