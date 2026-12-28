package bo.aportaya.erp;

import bo.aportaya.plataforma.pruebas.web.ControladorDobladoDeIdempotencia;
import bo.aportaya.plataforma.pruebas.web.PruebaDeIdempotenciaPersistida;
import org.springframework.context.annotation.Import;

/**
 * F1.L5.M09 · todas las mutaciones de erp con `Idempotency-Key` persistida (ver la clase base).
 * Las propiedades son las que pide el arranque de este servicio (como en {@code ArranqueTest}).
 */
@Import(ControladorDobladoDeIdempotencia.ConfiguracionDelDoble.class)
@org.springframework.test.context.TestPropertySource(
        properties = {
            "ERP_SERVICIO_CLAVE=",
            "ERP_LLAVE_CIFRADO_CUENTAS=llave-de-prueba-sintetica-para-cuentas-1234",
            "ARCHIVOS_URL=http://localhost:1",
            "ARCHIVOS_USUARIO=prueba",
            "ARCHIVOS_CLAVE=prueba-sin-almacen"
        })
class IdempotenciaPersistidaTest extends PruebaDeIdempotenciaPersistida {

    @Override
    protected String esquema() {
        return "erp";
    }

    @org.junit.jupiter.api.Test
    @org.junit.jupiter.api.DisplayName("la huella que queda guardada va con llave: no es el resumen del pedido a secas")
    void laHuellaGuardadaVaConLlave() throws Exception {
        String ruta = mutaciones().getFirst();
        String cuerpo = "{\"n\":7}";
        llamar(ruta, "k-" + java.util.UUID.randomUUID(), cuerpo, bo.aportaya.plataforma.pruebas.web.Sesiones.USUARIO);

        String guardada = jdbc.queryForObject("SELECT hash_solicitud FROM erp.respuesta_idempotente", String.class);
        String[] partes = ruta.split(" ", 2);
        String sinLlave = java.util.HexFormat.of()
                .formatHex(java.security.MessageDigest.getInstance("SHA-256")
                        .digest((partes[0] + " " + partes[1] + "?\n" + cuerpo)
                                .getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        org.assertj.core.api.Assertions.assertThat(guardada).hasSize(64).isNotEqualTo(sinLlave);
    }
}
