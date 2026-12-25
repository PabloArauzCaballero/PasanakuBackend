package bo.aportaya.tarifas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.tarifas.aplicacion.CU34PublicarTarifario.EntradaPublicacion;
import bo.aportaya.tarifas.aplicacion.CU34PublicarTarifario.SalidaPublicacion;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-34 · AP-CU34-07 (contract 5.2.0): a base tariff has at most one successor version. */
class CU34VersionSiguienteTest extends BaseDeTarifas {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private record Base(String codigo, UUID tarifarioId, ContextoSesion ctx) {}

    private Base base() {
        String codigo = "TAR-" + UUID.randomUUID().toString().substring(0, 8);
        UUID tarifario = fixtura.tarifarioVigente(codigo);
        fixtura.activar(tarifario);
        return new Base(codigo, tarifario, contextoDe(fixtura.usuario()));
    }

    private EntradaPublicacion publicacion(UUID baseId, UUID aprobador, String tipoCambio, int dias) {
        return new EntradaPublicacion(
                baseId,
                "Version siguiente",
                tipoCambio,
                dias,
                aprobador,
                "ACTA-2026-12",
                "https://aportaya.test/tarifario/siguiente",
                "c".repeat(64),
                "CORREO",
                false,
                "{}",
                "{}",
                BigDecimal.ZERO,
                0);
    }

    private int versiones(String codigo) {
        return contar("SELECT count(*)::int FROM catalogo.tarifario WHERE codigo = ?", codigo);
    }

    @Test
    @DisplayName(
            "Dado un tarifario vigente sin sucesor · Cuando se publica la version siguiente · Entonces queda v+1 EN_PREAVISO")
    void correcto() {
        Base b = base();
        SalidaPublicacion s = transaccion.execute(t -> tarifarioCU.publicar(
                publicacion(b.tarifarioId(), b.ctx().usuarioId(), "INCREMENTO", 30), UUID.randomUUID(), b.ctx()));

        assertThat(s.estado()).isEqualTo("EN_PREAVISO");
        assertThat(versiones(b.codigo())).isEqualTo(2);
    }

    @Test
    @DisplayName(
            "Dado una version siguiente ya publicada · Cuando se reintenta con la MISMA clave · Entonces devuelve la misma version")
    void limiteMismaClave() {
        Base b = base();
        UUID clave = UUID.randomUUID();
        SalidaPublicacion primera = transaccion.execute(t -> tarifarioCU.publicar(
                publicacion(b.tarifarioId(), b.ctx().usuarioId(), "INCREMENTO", 30), clave, b.ctx()));
        SalidaPublicacion segunda = transaccion.execute(t -> tarifarioCU.publicar(
                publicacion(b.tarifarioId(), b.ctx().usuarioId(), "INCREMENTO", 30), clave, b.ctx()));

        assertThat(segunda.tarifarioNuevoId()).isEqualTo(primera.tarifarioNuevoId());
        assertThat(versiones(b.codigo())).isEqualTo(2);
    }

    @Test
    @DisplayName(
            "Dado una version siguiente ya publicada · Cuando se publica otra desde la misma base con OTRA clave · Entonces AP-CU34-07 y nada se escribe")
    void invalidoOtraClave() {
        Base b = base();
        transaccion.execute(t -> tarifarioCU.publicar(
                publicacion(b.tarifarioId(), b.ctx().usuarioId(), "REDUCCION", 0), UUID.randomUUID(), b.ctx()));

        assertThatThrownBy(() -> transaccion.execute(t -> tarifarioCU.publicar(
                        publicacion(b.tarifarioId(), b.ctx().usuarioId(), "INCREMENTO", 30),
                        UUID.randomUUID(),
                        b.ctx())))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU34-07"));
        assertThat(versiones(b.codigo())).isEqualTo(2);
        assertThat(contar(
                        "SELECT count(*)::int FROM tarifas.cambio_tarifario WHERE tarifario_anterior_id = ?",
                        b.tarifarioId()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado una base ya SUSTITUIDA por una version vigente · Cuando se publica desde la base vieja · Entonces AP-CU34-07")
    void invalidoBaseVieja() {
        Base b = base();
        SalidaPublicacion v2 = transaccion.execute(t -> tarifarioCU.publicar(
                publicacion(b.tarifarioId(), b.ctx().usuarioId(), "REDUCCION", 0), UUID.randomUUID(), b.ctx()));
        transaccion.execute(t -> tarifarioCU.ponerVigente(v2.tarifarioNuevoId(), otraPersona()));

        assertThatThrownBy(() -> transaccion.execute(t -> tarifarioCU.publicar(
                        publicacion(b.tarifarioId(), b.ctx().usuarioId(), "REDUCCION", 0), UUID.randomUUID(), b.ctx())))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU34-07"));
        assertThat(versiones(b.codigo())).isEqualTo(2);
    }
}
