package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.publicidad.socios.aplicacion.DeclararSinVinculo;
import bo.aportaya.publicidad.socios.aplicacion.ParecidoConLosDuenos;
import bo.aportaya.publicidad.socios.aplicacion.VinculosConElNegocio;
import bo.aportaya.publicidad.socios.aplicacion.VinculosConElNegocio.Respuesta;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.infraestructura.PartesDeclaradasRepositorio;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Condicion 190 y R-PUB-54 · quien no tiene documento comparable firma solo si declaro no tener relacion. PostgreSQL real con el
 * rol real; kyc e identidad son dobles declarados.
 */
class CU145DeclaracionSinVinculoTest extends BaseDeSocios {

    private final UUID consulta = usuario();

    private VinculosConElNegocio conRegla(boolean exigida) {
        return new VinculosConElNegocio(
                tx,
                new bo.aportaya.publicidad.socios.infraestructura.UsuariosDelSocioRepositorio(),
                new PartesDeclaradasRepositorio(),
                new ParecidoConLosDuenos(documentosEnKyc, accesos, Duration.ofMillis(1500)),
                Reloj.delSistema(),
                exigida);
    }

    private DeclararSinVinculo declarar(Reloj reloj) {
        return new DeclararSinVinculo(tx, conRegla(true), new PartesDeclaradasRepositorio(), reloj, true);
    }

    private Respuesta pregunta(UUID socio, UUID persona) {
        return conRegla(true).consultar(socio, persona, 12, "10.0.0.7", sesionDe(consulta));
    }

    private UUID socio() {
        return expedienteCompleto(usuario());
    }

    private static final Respuesta FALTA = new Respuesta(true, true);
    private static final Respuesta PUEDE = new Respuesta(false, false);

    @Test
    @DisplayName(
            "Dado una persona sin documento comparable y la declaración exigida · Cuando se pregunta si puede firmar por un negocio y después declara que no tiene relación · Entonces primero falta la declaración y después puede, sin ella nunca")
    void declaraYPuede() {
        UUID socio = socio();
        UUID persona = usuario();
        assertThat(pregunta(socio, persona)).isEqualTo(FALTA);
        ContextoSesion suya = sesionDe(persona);
        var vence = declarar(Reloj.delSistema()).declarar(socio, true, suya);
        assertThat(pregunta(socio, persona)).isEqualTo(PUEDE);
        assertThat(declarar(Reloj.delSistema()).declarar(socio, true, suya)).isEqualTo(vence);

        UUID decide = usuario();
        assertThat(conRegla(true).vinculado(socio, decide, 12, "10.0.0.7", sesionDe(consulta)))
                .as("quien decide un caso no firma plata: no se le pide declarar")
                .isFalse();

        UUID conDocumento = usuario();
        documentosEnKyc.documentos.put(conDocumento, "2000002");
        assertThat(pregunta(socio, conDocumento))
                .as("con documento no se le pide")
                .isEqualTo(PUEDE);
    }

    @Test
    @DisplayName(
            "Dado una declaración vigente · Cuando pasa un año o cambia el representante legal · Entonces vuelve a faltar, y declarar de nuevo la repone")
    void venceOCambian() {
        UUID socio = socio();
        UUID persona = usuario();
        Reloj haceMasDeUnAnio = () -> java.time.Instant.now().minus(Duration.ofDays(367));
        declarar(haceMasDeUnAnio).declarar(socio, true, sesionDe(persona));
        assertThat(pregunta(socio, persona)).isEqualTo(FALTA);

        declarar(Reloj.delSistema()).declarar(socio, true, sesionDe(persona));
        assertThat(pregunta(socio, persona)).isEqualTo(PUEDE);

        UUID otroRepresentante = usuario();
        identidad.niveles.put(otroRepresentante, "COMPLETO");
        designar(socio, otroRepresentante, sesionDe(usuario()));
        assertThat(pregunta(socio, persona)).as("cambio el representante").isEqualTo(FALTA);
        declarar(Reloj.delSistema()).declarar(socio, true, sesionDe(persona));
        assertThat(pregunta(socio, persona)).isEqualTo(PUEDE);
    }

    @Test
    @DisplayName(
            "Dado quien figura como parte, sin marcar la casilla o la regla apagada · Cuando intenta declarar o se pregunta por su firma · Entonces quien es parte no puede declarar, sin marcar no queda nada y apagada no se pide")
    void noCorresponde() {
        UUID socio = socio();
        UUID duena = usuario();
        documentosEnKyc.documentos.put(duena, "1000001");
        assertThatThrownBy(() -> declarar(Reloj.delSistema()).declarar(socio, true, sesionDe(duena)))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, e -> assertThat(e.codigo()).isEqualTo("AP-CU145-17"));
        UUID persona = usuario();
        assertThatThrownBy(() -> declarar(Reloj.delSistema()).declarar(socio, false, sesionDe(persona)))
                .isInstanceOf(ErrorDeSocio.class);
        assertThat(filasDe(socio)).isZero();
        assertThat(conRegla(false).consultar(socio, persona, 12, "10.0.0.7", sesionDe(consulta)))
                .isEqualTo(PUEDE);
    }

    @Test
    @DisplayName(
            "Dado una declaración guardada · Cuando por fuera de la aplicación se la edita, se la borra o se la guarda por más de un año · Entonces la base lo rechaza")
    void laBase() {
        UUID socio = socio();
        UUID persona = usuario();
        declarar(Reloj.delSistema()).declarar(socio, true, sesionDe(persona));
        assertThatThrownBy(() -> fixtura.execute(
                        "UPDATE publicidad.declaracion_sin_vinculo SET vence_en = now() WHERE socio_comercial_id = ?",
                        socio))
                .hasMessageContaining("declaracion_sin_vinculo");
        assertThatThrownBy(() -> fixtura.execute(
                        "DELETE FROM publicidad.declaracion_sin_vinculo WHERE socio_comercial_id = ?", socio))
                .hasMessageContaining("declaracion_sin_vinculo");
        assertThatThrownBy(() -> fixtura.execute(
                        """
                        INSERT INTO publicidad.declaracion_sin_vinculo (socio_comercial_id, declarante_id, vence_en)
                        VALUES (?, ?, now() + interval '2 years')
                        """,
                        socio,
                        persona))
                .hasMessageContaining("ck_declaracion_sin_vinculo_vigencia");
    }

    @Test
    @DisplayName("Dado la regla apagada · Cuando alguien intenta declarar · Entonces se rechaza y no se guarda nada")
    void apagadaNoSeDeclara() {
        UUID socio = socio();
        var apagada = new DeclararSinVinculo(
                tx, conRegla(false), new PartesDeclaradasRepositorio(), Reloj.delSistema(), false);
        assertThatThrownBy(() -> apagada.declarar(socio, true, sesionDe(usuario())))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, e -> assertThat(e.codigo()).isEqualTo("AP-CU145-17"));
        assertThat(filasDe(socio)).isZero();
    }

    private int filasDe(UUID socio) {
        return fixtura.fetchOne(
                        "SELECT count(*)::int FROM publicidad.declaracion_sin_vinculo WHERE socio_comercial_id = ?",
                        socio)
                .get(0, Integer.class);
    }
}
