package bo.aportaya.nucleofinanciero;

import bo.aportaya.nucleofinanciero.infraestructura.CotizadorPorHttp;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.UUID;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.client.RestClient;

/**
 * El mismo pedido de comision, hecho por otra maquina virtual de Java: es lo que pasa cuando el servicio se reinicia o
 * contesta otra replica. En un solo proceso no se ve, porque el orden de un {@code Map.of} se fija al arrancar.
 */
final class OtroArranque {

    private OtroArranque() {}

    /** @return lo que contesto {@code tarifas}: el id de la cotizacion, o {@code SIN_PRECIO}. */
    static String cotizar(String tarifario, UUID referencia, String clave) throws Exception {
        var sesion =
                (Jwt) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        Path argumentos = Files.createTempFile("otro-arranque-", ".args");
        Path salida = Files.createTempFile("otro-arranque-", ".txt");
        try {
            Files.writeString(
                    argumentos, "-cp \"" + System.getProperty("java.class.path").replace("\\", "\\\\") + "\"");
            var proceso = new ProcessBuilder(
                            Path.of(System.getProperty("java.home"), "bin", "java")
                                    .toString(),
                            "@" + argumentos,
                            OtroArranque.class.getName(),
                            TarifasReal.url(),
                            tarifario,
                            referencia.toString(),
                            clave,
                            salida.toString(),
                            sesion.getTokenValue())
                    .redirectErrorStream(true)
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .start();
            if (proceso.waitFor() != 0) {
                throw new IllegalStateException("el otro arranque termino mal");
            }
            return Files.readString(salida);
        } finally {
            Files.deleteIfExists(argumentos);
            Files.deleteIfExists(salida);
        }
    }

    public static void main(String[] a) throws IOException {
        var jwt = Jwt.withTokenValue(a[5])
                .header("alg", "RS256")
                .subject("prueba")
                .build();
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken(jwt, null));
        String contesto = new CotizadorPorHttp(RestClient.builder(), a[0], a[1], Duration.ofSeconds(20))
                .cotizar("COMPRA_A_ALIADO", UUID.fromString(a[2]), Dinero.de("120.00", Moneda.BOB), a[3])
                .flatMap(c -> c.id())
                .map(UUID::toString)
                .orElse("SIN_PRECIO");
        Files.write(Path.of(a[4]), contesto.getBytes(StandardCharsets.UTF_8));
    }
}
