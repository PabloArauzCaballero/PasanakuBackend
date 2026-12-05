import Flutter
import UIKit

class SceneDelegate: FlutterSceneDelegate {

  // DIAGNÓSTICO (rama claude/celular-deep-link-intermitente, NO va al arreglo): marca en el
  // log del simulador cuándo UIKit entrega la URL a la escena y si la raíz es el
  // FlutterViewController con engine en esta misma escena. Solo esquema y host: el resto
  // del enlace de invitación lleva un secreto.
  override func scene(_ scene: UIScene, openURLContexts URLContexts: Set<UIOpenURLContext>) {
    for contexto in URLContexts {
      NSLog(
        "[enlace-diag] nativo escena openURLContexts %@://%@",
        contexto.url.scheme ?? "-", contexto.url.host ?? "-")
    }
    let raiz = window?.rootViewController as? FlutterViewController
    let engine = raiz?.engine
    let escenaDelEngine = engine?.viewController?.view.window?.windowScene
    NSLog(
      "[enlace-diag] nativo raiz=%@ engine=%@ mismaEscena=%@ estadoEscena=%ld",
      raiz == nil ? "no-flutter" : "flutter", engine == nil ? "nil" : "ok",
      escenaDelEngine === scene ? "si" : "no", scene.activationState.rawValue)
    super.scene(scene, openURLContexts: URLContexts)
    NSLog("[enlace-diag] nativo super.scene(openURLContexts:) devolvio")
  }
}
