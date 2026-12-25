package bo.aportaya.tarifas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.tarifas.aplicacion.CU34PublicarTarifario.EntradaPublicacion;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-34 · R-TAR-24: quien publica un tarifario no lo pone en vigencia. Todo corre como {@code svc_tarifas}. */
class CU34DosPersonasTest extends BaseDeTarifas {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private UUID publicadoPor(ContextoSesion quien) {
        UUID base =
                fixtura.tarifarioVigente("TAR-" + UUID.randomUUID().toString().substring(0, 8));
        fixtura.activar(base);
        var entrada = new EntradaPublicacion(
                base,
                "Version nueva",
                "REDUCCION",
                0,
                quien.usuarioId(),
                "ACTA-1",
                "https://aportaya.test/v2",
                "b".repeat(64),
                "CORREO",
                false,
                "{}",
                "{}",
                BigDecimal.ZERO,
                0);
        return transaccion.execute(t -> tarifarioCU.publicar(entrada, quien)).tarifarioNuevoId();
    }

    /** Lo que contesta la base a esa escritura hecha por el servicio, sin pasar por el caso de uso. */
    private String comoServicio(String sql, Object... parametros) {
        try {
            transaccion.executeWithoutResult(t -> {
                dsl.execute(sql, parametros);
                t.setRollbackOnly();
            });
            return "";
        } catch (RuntimeException e) {
            return raizDe(e);
        }
    }

    private String estado(UUID id) {
        return dslFixtura
                .fetchOne("SELECT estado FROM catalogo.tarifario WHERE id = ?", id)
                .get(0, String.class);
    }

    @Test
    @DisplayName(
            "Dado un tarifario publicado por una persona · Cuando esa misma persona lo pone en vigencia · Entonces AP-CU34-08 y el tarifario sigue en preaviso")
    void laMismaPersonaNo() {
        var quien = contextoDe(fixtura.usuario());
        UUID nuevo = publicadoPor(quien);

        assertThatThrownBy(() -> transaccion.execute(t -> tarifarioCU.ponerVigente(nuevo, quien)))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU34-08"));
        assertThat(estado(nuevo)).isEqualTo("EN_PREAVISO");
        assertThat(contar(
                        "SELECT count(*)::int FROM tarifas.evento_dominio WHERE tipo = 'tarifas.tarifario_vigente' AND agregado_id = ?",
                        nuevo))
                .isZero();
    }

    @Test
    @DisplayName(
            "Dado un tarifario publicado por una persona · Cuando otra persona lo pone en vigencia · Entonces rige y queda escrito quién lo publicó y quién lo puso en vigencia")
    void otraPersonaSi() {
        var publica = contextoDe(fixtura.usuario());
        var activa = otraPersona();
        UUID nuevo = publicadoPor(publica);

        transaccion.execute(t -> tarifarioCU.ponerVigente(nuevo, activa));

        assertThat(contar(
                        "SELECT count(*)::int FROM catalogo.tarifario WHERE id = ? AND estado = 'VIGENTE' AND aprobado_por = ? AND puesto_vigente_por = ?",
                        nuevo,
                        publica.usuarioId(),
                        activa.usuarioId()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza por R-TAR-24: la base tampoco lo deja, aunque el servicio escriba sin el caso de uso")
    void rechazaRTAR24() {
        UUID quien = fixtura.usuario();
        UUID otra = fixtura.usuario();
        UUID nuevo = publicadoPor(contextoDe(quien));
        String vigente = "UPDATE catalogo.tarifario SET estado = 'VIGENTE' WHERE id = ?";
        String vigentePor = "UPDATE catalogo.tarifario SET estado = 'VIGENTE', puesto_vigente_por = ? WHERE id = ?";

        assertThat(comoServicio(vigente, nuevo)).contains("R-TAR-24");
        assertThat(comoServicio(vigentePor, quien, nuevo)).contains("R-TAR-24");
        assertThat(comoServicio("UPDATE catalogo.tarifario SET aprobado_por = ? WHERE id = ?", otra, nuevo))
                .contains("R-TAR-24");
        assertThat(comoServicio("UPDATE catalogo.tarifario SET aprobado_por = NULL WHERE id = ?", nuevo))
                .contains("R-TAR-24");
        assertThat(comoServicio("UPDATE catalogo.tarifario SET puesto_vigente_por = ? WHERE id = ?", otra, nuevo))
                .contains("R-TAR-24");
        assertThat(
                        comoServicio(
                                """
                        INSERT INTO catalogo.tarifario
                            (id, codigo, version, nombre, estado, moneda_base, vigente_desde, dias_preaviso, publicado_en,
                             url_publicacion, hash_documento)
                        VALUES (gen_random_uuid(), 'NACE-VIGENTE', 1, 'x', 'VIGENTE', 'BOB', now(), 0, now(),
                                'https://x.test', repeat('d', 64))
                        """))
                .contains("R-TAR-24");
        assertThat(estado(nuevo)).isEqualTo("EN_PREAVISO");
    }
}
