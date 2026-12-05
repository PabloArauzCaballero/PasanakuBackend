import java.net.URI; import java.net.http.*; import java.time.Duration;
// Mismo patron que ProveedorPythonLocal: un HttpClient compartido, GET /control/estado y luego POST /control/fallo.
public class Repro {
  public static void main(String[] a) throws Exception {
    int puerto = Integer.parseInt(a[0]), n = Integer.parseInt(a[1]); String clave = a[2];
    var http = HttpClient.newHttpClient(); var base = URI.create("http://127.0.0.1:" + puerto);
    int fallos = 0; String primero = null, conn = null;
    for (int i = 0; i < n; i++) {
      var g = http.send(HttpRequest.newBuilder(base.resolve("/control/estado")).header("Authorization", "Bearer " + clave).timeout(Duration.ofSeconds(3)).build(), HttpResponse.BodyHandlers.ofString());
      if (conn == null) conn = g.version() + " Connection=" + g.headers().firstValue("Connection").orElse("(ausente)");
      try {
        http.send(HttpRequest.newBuilder(base.resolve("/control/fallo")).header("Authorization", "Bearer " + clave).header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString("{\"modo\":\"PERDER_ANTES\",\"cantidad\":1}")).build(), HttpResponse.BodyHandlers.ofString());
      } catch (java.io.IOException e) { fallos++; if (primero == null) primero = "i=" + i + ": " + e; }
    }
    System.out.println("respuesta GET: " + conn + " | pares GET+POST: " + n + " | IOException en POST: " + fallos + (primero == null ? "" : " | primero " + primero));
  }
}
