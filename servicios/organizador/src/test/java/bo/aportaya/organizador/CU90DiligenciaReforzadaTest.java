package bo.aportaya.organizador;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.organizador.aplicacion.CU90PostularOrganizador.EntradaPostulacion;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-90 · R-UIF-09 desde el corte (H4.S3.M4, decision de Pablo 2026-12-04): la diligencia reforzada la contesta kyc
 * (aca su doble declarado {@link KycDePrueba}, que lee la verificacion de la base de prueba) y la postulacion deja
 * constancia local antes de escribir la solicitud. Tres niveles: aprobada y propia pasa; inexistente, ajena o sin
 * aprobar es AP-CU90-06; kyc caido es AP-CU90-07. En los dos rechazos no queda nada escrito.
 */
class CU90DiligenciaReforzadaTest extends BaseDeOrganizador {

    @AfterEach
    void limpiar() {
        kyc.levantar();
        fixtura.limpiar();
    }

    private UUID postular(UUID kycReforzadoId, ContextoSesion ctx) {
        return transaccion
                .execute(t -> postulacionCU.postular(
                        new EntradaPostulacion(
                                "Motivacion", "Experiencia", kycReforzadoId, new BigDecimal("82.00"), Map.of()),
                        ctx))
                .solicitudId();
    }

    private void rechazaCon(String codigo, UUID kycReforzadoId, UUID usuario) {
        assertThatThrownBy(() -> postular(kycReforzadoId, contextoDe(usuario)))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo(codigo));
        assertThat(contar("SELECT count(*)::int FROM organizador.solicitud_organizador WHERE usuario_id = ?", usuario))
                .isZero();
    }

    @Test
    @DisplayName("Dado un usuario cuya verificación reforzada aprobada confirma kyc como suya · Cuando postula"
            + " · Entonces la postulación queda PENDIENTE con esa verificación"
            + " · Y queda la constancia local de lo que contestó kyc")
    void aprobadaPropia() {
        UUID usuario = fixtura.usuario();
        UUID verificacion = fixtura.kycAprobado(usuario);

        UUID solicitud = postular(verificacion, contextoDe(usuario));

        assertThat(contar(
                        "SELECT count(*)::int FROM organizador.solicitud_organizador WHERE id = ? AND kyc_reforzado_id = ?",
                        solicitud,
                        verificacion))
                .isEqualTo(1);
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM organizador.diligencia_reforzada_comprobada
                         WHERE id = ? AND usuario_id = ? AND nivel = 'AVANZADO'
                        """,
                        verificacion,
                        usuario))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "rechaza por R-UIF-09 (limite): una verificacion de OTRA persona, aunque este aprobada, es AP-CU90-06 y no se"
                    + " escribe nada")
    void deOtraPersona() {
        UUID duena = fixtura.usuario();
        UUID verificacion = fixtura.kycAprobado(duena);
        UUID otra = fixtura.usuario();

        rechazaCon("AP-CU90-06", verificacion, otra);
        assertThat(contar(
                        "SELECT count(*)::int FROM organizador.diligencia_reforzada_comprobada WHERE id = ?",
                        verificacion))
                .isZero();
    }

    @Test
    @DisplayName("rechaza por R-UIF-09 (limite): una verificacion propia que todavia no esta aprobada es AP-CU90-06")
    void sinAprobar() {
        UUID usuario = fixtura.usuario();
        UUID verificacion = fixtura.kycAprobado(usuario);
        dslFixtura.execute("UPDATE kyc.verificacion_kyc SET estado = 'EN_REVISION' WHERE id = ?", verificacion);

        rechazaCon("AP-CU90-06", verificacion, usuario);
    }

    @Test
    @DisplayName("rechaza por R-UIF-09 (invalido): un id que kyc no conoce es AP-CU90-06 y no se escribe nada")
    void inexistente() {
        rechazaCon("AP-CU90-06", UUID.randomUUID(), fixtura.usuario());
    }

    @Test
    @DisplayName("reintento: con kyc caido es AP-CU90-07 (error del contrato, no un 500) y no se escribe"
            + " nada; levantado, la misma postulacion pasa")
    void kycCaido() {
        UUID usuario = fixtura.usuario();
        UUID verificacion = fixtura.kycAprobado(usuario);
        kyc.caer();

        rechazaCon("AP-CU90-07", verificacion, usuario);

        kyc.levantar();
        assertThat(postular(verificacion, contextoDe(usuario))).isNotNull();
    }

    @Test
    @DisplayName("rechaza por R-UIF-09 sin id y sin preguntarle a kyc, y una postulacion pendiente se devuelve sin"
            + " preguntar")
    void soloPreguntaCuandoHaceFalta() {
        UUID usuario = fixtura.usuario();
        UUID verificacion = fixtura.kycAprobado(usuario);
        int antes = kyc.preguntas();

        rechazaCon("AP-CU90-06", null, usuario);
        assertThat(kyc.preguntas()).isEqualTo(antes);

        UUID primera = postular(verificacion, contextoDe(usuario));
        int despues = kyc.preguntas();
        assertThat(postular(verificacion, contextoDe(usuario))).isEqualTo(primera);
        assertThat(kyc.preguntas()).as("la pendiente se devuelve sin ir a kyc").isEqualTo(despues);
    }
}
