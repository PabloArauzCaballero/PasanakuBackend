package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import bo.aportaya.identidad.aplicacion.CU04StepUp;
import bo.aportaya.identidad.dominio.LigaduraDeRetiro;
import bo.aportaya.identidad.dominio.puertos.DesafioDeFactor;
import bo.aportaya.identidad.infraestructura.AccesoRepositorio;
import bo.aportaya.identidad.infraestructura.DesafiosDeStepUpRepositorio;
import bo.aportaya.identidad.infraestructura.EmisorDeAcceso;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jwt.SignedJWT;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.HashSet;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Pagar por QR, transferir y comprar se confirman con su PROPIO proposito, con el rol real del servicio ({@code
 * svc_identidad}). Los vectores son los del pacto que tambien lee nucleo-financiero.
 */
class CU04StepUpPorPropositoTest extends BaseDeReplicasDeIdentidad {

    private static <T> T comoServicio(Supplier<T> acto) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_identidad");
            assertThat(dsl.fetchValue("SELECT current_user::text")).isEqualTo("svc_identidad");
            return acto.get();
        });
    }

    private static JsonNode pacto() throws IOException {
        Path raiz = Path.of("").toAbsolutePath();
        while (!Files.isRegularFile(raiz.resolve(PACTO))) {
            raiz = raiz.getParent();
        }
        return new ObjectMapper().readTree(Files.readString(raiz.resolve(PACTO)));
    }

    private static LigaduraDeRetiro delVector(String proposito, JsonNode v) {
        return LigaduraDeRetiro.de(
                        proposito,
                        v.path("cuentaBilleteraId").asText(),
                        v.path("instrumentoDestinoId").asText(),
                        v.path("monto").asText(),
                        v.path("moneda").asText(),
                        v.path("claveIdempotencia").asText())
                .orElseThrow();
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "RETIRO",
                "PAGO_QR",
                "TRANSFERENCIA",
                "COMPRA",
                "PAGO_CUOTA",
                "PAGO_AUTOMATICO",
                "COMPRA_EN_MERCADO"
            })
    @DisplayName(
            "rls · con svc_identidad la evidencia sale con su proposito y con la huella del pacto, y sirve una vez")
    void cadaActoConSuProposito(String proposito) throws Exception {
        var pacto = pacto();
        JsonNode vector = null;
        for (JsonNode v : pacto.path("vectoresPorProposito")) {
            vector = proposito.equals(v.path("proposito").asText()) ? v : vector;
        }
        var ligadura = delVector(proposito, pacto.path("vector"));
        assertThat(ligadura.huella()).isEqualTo(vector.path("huella").asText());
        UUID usuario = persona();
        var identidad = replica(Reloj.delSistema());

        var desafio = comoServicio(
                () -> identidad.stepUp().abrir(proposito, Optional.empty(), Optional.of(ligadura), como(usuario)));
        String codigo = identidad.correo().ultimo().codigo();
        var evidencia = comoServicio(() -> identidad.stepUp().verificar(desafio.id(), codigo, como(usuario)));

        var claims = SignedJWT.parse(evidencia.jwt()).getJWTClaimsSet();
        assertThat(claims.getStringClaim("proposito")).isEqualTo(proposito);
        assertThat(claims.getStringClaim("ligadura")).isEqualTo(ligadura.huella());
        assertThat(claims.getSubject()).isEqualTo(usuario.toString());
        // La cuota la verifica aportes; una evidencia suya no entra en nucleo-financiero, ni al reves.
        assertThat(claims.getAudience())
                .containsExactly(
                        proposito.matches("PAGO_CUOTA|PAGO_AUTOMATICO")
                                ? "aportaya-aportes"
                                : "aportaya-nucleo-financiero");
        assertThatThrownBy(() -> comoServicio(() -> identidad.stepUp().verificar(desafio.id(), codigo, como(usuario))))
                .isInstanceOf(ErrorDeNegocio.class);
    }

    @Test
    @DisplayName("rechaza: los propositos nuevos sin ligadura, o con la ligadura de otro proposito (AP-CU04-12)")
    void sinLigadura() throws Exception {
        UUID usuario = persona();
        var stepUp = replica(Reloj.delSistema()).stepUp();
        var deUnRetiro = delVector("RETIRO", pacto().path("vector"));
        for (String proposito :
                new String[] {"PAGO_QR", "TRANSFERENCIA", "COMPRA", "PAGO_CUOTA", "PAGO_AUTOMATICO", "COMPRA_EN_MERCADO"
                }) {
            assertThatThrownBy(() -> comoServicio(() -> stepUp.abrir(proposito, como(usuario))))
                    .isInstanceOfSatisfying(
                            ErrorDeNegocio.class,
                            e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU04-12"));
            assertThatThrownBy(() -> comoServicio(
                            () -> stepUp.abrir(proposito, Optional.empty(), Optional.of(deUnRetiro), como(usuario))))
                    .isInstanceOfSatisfying(
                            ErrorDeNegocio.class,
                            e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU04-12"));
        }
        // El retiro conserva su convivencia: sin ligadura abre como siempre.
        assertThat(comoServicio(() -> stepUp.abrir("RETIRO", como(usuario))).id())
                .isNotNull();
    }

    @Test
    @DisplayName(
            "rls · con svc_identidad y los repositorios reales: el factor recien reinscrito no habilita un pago (AP-CU04-11)")
    void factorRecienReinscrito() throws Exception {
        UUID usuario = persona();
        fixtura.factor(usuario, "TOTP", true, true);
        var factor = mock(DesafioDeFactor.class);
        when(factor.emitir(any(), any())).thenAnswer(i -> UUID.randomUUID());
        var stepUp = new CU04StepUp(
                new Datos(dsl),
                new AccesoRepositorio(),
                factor,
                new EmisorDeAcceso("", ""),
                new Outbox("identidad"),
                Duration.ofMinutes(5),
                "aportaya-nucleo-financiero",
                Duration.ofHours(24),
                new DesafiosDeStepUpRepositorio(),
                Reloj.delSistema(),
                correos);
        var ligadura = delVector("PAGO_QR", pacto().path("vector"));
        Supplier<CU04StepUp.Desafio> abrir =
                () -> stepUp.abrir("PAGO_QR", Optional.empty(), Optional.of(ligadura), como(usuario));
        assertThat(comoServicio(abrir).tipoDeFactor()).isEqualTo("TOTP");

        dsl.execute(
                """
                INSERT INTO identidad.solicitud_recuperacion_acceso (usuario_id, alcance, estado, motivo, decidida_por,
                    decidida_en, motivo_decision, enfriamiento_hasta, completada_en, clave_idempotencia)
                VALUES (?, 'FACTOR', 'COMPLETADA', 'sintetico', ?, now() - interval '2 hours', 'sintetico',
                    now() + interval '23 hours', now() - interval '1 hour', ?)
                """,
                usuario,
                persona(),
                "e1-" + UUID.randomUUID());

        assertThatThrownBy(() -> comoServicio(abrir)).isInstanceOfSatisfying(ErrorDeNegocio.class, e -> assertThat(
                        e.codigo().valor())
                .isEqualTo("AP-CU04-11"));
    }

    @Test
    @DisplayName("rechaza: la misma cuenta, destino, monto y clave dan una huella distinta para cada proposito")
    void huellasDistintas() throws Exception {
        var huellas = new HashSet<String>();
        for (String p : LigaduraDeRetiro.PROPOSITOS) {
            huellas.add(delVector(p, pacto().path("vector")).huella());
        }
        assertThat(huellas).hasSize(7);
    }
}
