package bo.aportaya.organizador;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.organizador.aplicacion.CU95DefinirAutomatizacion.EntradaRegla;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-95 · R-ORG-09: quien define una regla automatica no la enciende. Todo corre como {@code svc_organizador}. */
class CU95DosPersonasTest extends BaseDeOrganizador {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private static final String ALTA =
            """
            INSERT INTO organizador.regla_automatizacion
                (id, codigo, descripcion, disparador, expresion_disparo, condicion, accion,
                 requiere_confirmacion_humana, prioridad, activa)
            VALUES (?, ?, 'Regla de prueba', 'CRON', '0 8 * * *', 'dias = 3', 'ENVIAR_RECORDATORIO', false, 81, ?)
            """;

    private UUID definidaPor(ContextoSesion quien) {
        var entrada = new EntradaRegla(
                "REGLA-" + UUID.randomUUID().toString().substring(0, 8),
                "Regla de prueba",
                "CRON",
                "0 8 * * *",
                "dias_para_vencer = 3",
                "ENVIAR_RECORDATORIO",
                false,
                80);
        return transaccion.execute(t -> reglaCU.definir(entrada, quien)).reglaId();
    }

    private void noLaEnciende(UUID regla, ContextoSesion quien) {
        assertThatThrownBy(() -> transaccion.execute(t -> reglaCU.activar(regla, quien)))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU95-07"));
        assertThat(contar("SELECT count(*)::int FROM organizador.regla_automatizacion WHERE id = ? AND activa", regla))
                .isZero();
        assertThat(contar(
                        "SELECT count(*)::int FROM organizador.evento_dominio WHERE tipo = 'organizador.regla_activada' AND agregado_id = ?",
                        regla))
                .isZero();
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

    @Test
    @DisplayName(
            "Dada una regla definida por una persona · Cuando esa misma persona la enciende · Entonces AP-CU95-07 y la regla sigue apagada")
    void laMismaPersonaNo() {
        var quien = contextoDe(fixtura.usuario());
        noLaEnciende(definidaPor(quien), quien);
    }

    @Test
    @DisplayName(
            "Dada una regla definida por una persona · Cuando otra persona la enciende · Entonces queda activa y escrito quién la definió y quién la encendió")
    void otraPersonaSi() {
        var define = contextoDe(fixtura.usuario());
        var enciende = otraPersona();
        UUID regla = definidaPor(define);

        transaccion.execute(t -> reglaCU.activar(regla, enciende));

        assertThat(contar(
                        "SELECT count(*)::int FROM organizador.regla_automatizacion WHERE id = ? AND activa AND definida_por = ? AND activada_por = ? AND activada_en IS NOT NULL",
                        regla,
                        define.usuarioId(),
                        enciende.usuarioId()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza una regla apagada de la que no consta quién la definió: hay que volver a definirla")
    void sinAutorNoSeEnciende() {
        UUID regla = UUID.randomUUID();
        dslFixtura.execute(ALTA, regla, "VIEJA-" + regla.toString().substring(0, 8), false);
        noLaEnciende(regla, otraPersona());
    }

    @Test
    @DisplayName("rechaza por R-ORG-09: la base tampoco lo deja, aunque el servicio escriba sin el caso de uso")
    void rechazaRORG09() {
        UUID quien = fixtura.usuario();
        UUID otra = fixtura.usuario();
        UUID regla = definidaPor(contextoDe(quien));
        String encender = "UPDATE organizador.regla_automatizacion SET activa = true WHERE id = ?";
        String encenderPor = "UPDATE organizador.regla_automatizacion SET activa = true, activada_por = ? WHERE id = ?";

        assertThat(comoServicio(encender, regla)).contains("R-ORG-09");
        assertThat(comoServicio(encenderPor, quien, regla)).contains("R-ORG-09");
        assertThat(comoServicio(
                        "UPDATE organizador.regla_automatizacion SET definida_por = ? WHERE id = ?", otra, regla))
                .contains("R-ORG-09");
        assertThat(comoServicio(
                        "UPDATE organizador.regla_automatizacion SET activada_por = ? WHERE id = ?", otra, regla))
                .contains("R-ORG-09");
        assertThat(comoServicio("UPDATE organizador.regla_automatizacion SET definida_por = NULL WHERE id = ?", regla))
                .contains("R-ORG-09");
        for (String cambio : new String[] {
            "UPDATE organizador.regla_automatizacion SET condicion = 'siempre' WHERE id = ?",
            "UPDATE organizador.regla_automatizacion SET accion = 'GENERAR_COBROS' WHERE id = ?",
            "UPDATE organizador.regla_automatizacion SET requiere_confirmacion_humana = true WHERE id = ?",
            "UPDATE organizador.regla_automatizacion SET prioridad = 82 WHERE id = ?"
        }) {
            assertThat(comoServicio(cambio, regla)).as(cambio).contains("R-ORG-09");
        }
        assertThat(comoServicio(ALTA, UUID.randomUUID(), "NACE-ENCENDIDA", true))
                .contains("R-ORG-09");
        assertThat(comoServicio(encenderPor, otra, regla)).isEmpty();
    }
}
