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
    let t0 = CACurrentMediaTime()
    // ARREGLO (mismo que la rama claude/celular-deep-link-en-caliente) + marcas.
    let propios = URLContexts.filter { $0.url.scheme == "aportaya" }
    if !propios.isEmpty, let controlador = raiz, controlador.isDisplayingFlutterUI {
      for contexto in propios {
        controlador.engine.navigationChannel.invokeMethod(
          "pushRouteInformation", arguments: ["location": contexto.url.absoluteString])
      }
      NSLog("[enlace-diag] nativo ARREGLO: pushRouteInformation directo")
      let ajenos = URLContexts.subtracting(propios)
      if !ajenos.isEmpty { super.scene(scene, openURLContexts: ajenos) }
    } else {
      super.scene(scene, openURLContexts: URLContexts)
      NSLog("[enlace-diag] nativo camino de Flutter (super)")
    }
    // Mismo salto que FlutterEngine.waitForFirstFrame (cola global QOS_CLASS_BACKGROUND).
    DispatchQueue.global(qos: .background).async {
      let ms = Int((CACurrentMediaTime() - t0) * 1000)
      NSLog("[enlace-diag] nativo cola BACKGROUND corrio a +%ld ms", ms)
      DispatchQueue.main.async {
        NSLog("[enlace-diag] nativo main tras BACKGROUND a +%ld ms", Int((CACurrentMediaTime() - t0) * 1000))
      }
    }
    DispatchQueue.global(qos: .userInitiated).async {
      NSLog("[enlace-diag] nativo cola USER_INITIATED corrio a +%ld ms", Int((CACurrentMediaTime() - t0) * 1000))
    }
    // Ping directo a Dart sin pasar por la cola BACKGROUND.
    if let mensajero = engine?.binaryMessenger {
      FlutterBasicMessageChannel(
        name: "bo.aportaya/diag_enlace", binaryMessenger: mensajero,
        codec: FlutterStringCodec.sharedInstance()
      ).sendMessage("ping")
      NSLog("[enlace-diag] nativo ping enviado a Dart")
    }
  }
}
