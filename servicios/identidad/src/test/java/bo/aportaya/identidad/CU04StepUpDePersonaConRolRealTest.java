package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import bo.aportaya.identidad.aplicacion.CU04StepUp;
import bo.aportaya.identidad.dominio.puertos.DesafioDeFactor;
import bo.aportaya.identidad.infraestructura.AccesoRepositorio;
import bo.aportaya.identidad.infraestructura.CorreoDeAccesoRepositorio;
import bo.aportaya.identidad.infraestructura.DesafiosDeStepUpRepositorio;
import bo.aportaya.identidad.infraestructura.EmisorDeAcceso;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import com.nimbusds.jwt.SignedJWT;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import java.util.function.Supplier;
import org.jooq.exception.DataAccessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * El segundo factor de una PERSONA con el rol real del servicio ({@code svc_identidad}) y los repositorios reales. Como duenio
 * de la base esto siempre anduvo; con el rol real la politica de fila rechazaba abrir el desafio, y nadie podia confirmar nada.
 *
 * <p>Doble declarado (regla 65): solo el factor (TOTP), que acepta un codigo fijo.
 */
class CU04StepUpDePersonaConRolRealTest extends BaseDeReplicasDeIdentidad {

    private static final String CODIGO = "123456";

    private UUID persona;
    private CU04StepUp stepUp;

    @BeforeEach
    void armar() {
        persona = persona();
        fixtura.factor(persona, "TOTP", true, true);
        var factor = mock(DesafioDeFactor.class);
        when(factor.emitir(any(), any())).thenAnswer(i -> UUID.randomUUID());
        when(factor.validarPara(any(), any(), any(), eq(CODIGO))).thenReturn(true);
        stepUp = new CU04StepUp(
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
                mock(CorreoDeAccesoRepositorio.class));
    }

    private static <T> T con(String rolDeBase, Supplier<T> acto) {
        return transaccion.execute(t -> {
            siembra.execute("SET LOCAL ROLE "
                    + ("svc_identidad".equals(rolDeBase) ? "svc_identidad" : "svc_nucleo_financiero"));
            assertThat(siembra.fetchValue("SELECT current_user::text")).isEqualTo(rolDeBase);
            return acto.get();
        });
    }

    private static <T> T comoServicio(Supplier<T> acto) {
        return con("svc_identidad", acto);
    }

    /** Lo que hace nucleo-financiero al usar la evidencia: la misma sentencia, con SU rol (copia, regla 65). */
    private int consumirEnNucleo(UUID jti, UUID usuario) {
        return con(
                "svc_nucleo_financiero",
                () -> Datos.comoSistema(
                        dsl,
                        () -> siembra.execute(
                                """
                        INSERT INTO nucleo_financiero.evidencia_mfa_consumida (jti, usuario_id, proposito, consumida_en)
                        VALUES (?, ?, 'RETIRO', now()) ON CONFLICT (jti) DO NOTHING
                        """,
                                jti,
                                usuario)));
    }

    @Test
    @DisplayName("rls · la persona abre, verifica, recibe su evidencia y se usa una sola vez")
    void recorridoEntero() throws Exception {
        var desafio = comoServicio(() -> stepUp.abrir("RETIRO", como(persona)));
        assertThat(siembra.fetchValue("SELECT usuario_id FROM identidad.desafio_step_up WHERE id = ?", desafio.id()))
                .isEqualTo(persona);

        var evidencia = comoServicio(() -> stepUp.verificar(desafio.id(), CODIGO, como(persona)));

        var claims = SignedJWT.parse(evidencia.jwt()).getJWTClaimsSet();
        assertThat(claims.getSubject()).isEqualTo(persona.toString());
        assertThat(claims.getStringClaim("proposito")).isEqualTo("RETIRO");
        assertThat(claims.getStringClaim("acr")).isEqualTo("mfa");
        assertThat(claims.getJWTID()).isEqualTo(evidencia.jti().toString());
        assertThat(consumirEnNucleo(evidencia.jti(), persona)).isEqualTo(1);
        assertThat(consumirEnNucleo(evidencia.jti(), persona)).isZero();
        assertThatThrownBy(() -> comoServicio(() -> stepUp.verificar(desafio.id(), CODIGO, como(persona))))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU04-08"));
    }

    @Test
    @DisplayName("rechaza · un desafio ajeno no se verifica ni se quema: su duenio lo sigue pudiendo usar")
    void desafioAjeno() {
        UUID intrusa = persona();
        fixtura.factor(intrusa, "TOTP", true, true);
        var desafio = comoServicio(() -> stepUp.abrir("RETIRO", como(persona)));

        assertThatThrownBy(() -> comoServicio(() -> stepUp.verificar(desafio.id(), CODIGO, como(intrusa))))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU04-08"));

        assertThat(comoServicio(() -> stepUp.verificar(desafio.id(), CODIGO, como(persona)))
                        .jti())
                .isNotNull();
    }

    @Test
    @DisplayName("rechaza · la persona sigue sin leer ni escribir desafios con su rol, ni siquiera los suyos")
    void laPoliticaNoCambio() {
        var desafio = comoServicio(() -> stepUp.abrir("RETIRO", como(persona)));
        var datos = new Datos(dsl);
        Object visibles = comoServicio(() -> datos.conContexto(
                como(persona),
                d -> d.fetchValue("SELECT count(*) FROM identidad.desafio_step_up WHERE id = ?", desafio.id())));
        assertThat(visibles).isEqualTo(0L);
        assertThatThrownBy(() -> comoServicio(() -> datos.conContexto(
                        como(persona),
                        d -> d.execute(
                                """
                                INSERT INTO identidad.desafio_step_up
                                    (id, usuario_id, proposito, tipo_factor, emitido_en, expira_en)
                                VALUES (gen_random_uuid(), ?, 'RETIRO', 'TOTP', now(), now() + interval '5 minutes')
                                """,
                                persona))))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("row-level security");
    }

    @Test
    @DisplayName("compensa · el rol de sistema se suelta al terminar la sentencia, y tambien si falla")
    void elRolSeSuelta() {
        comoServicio(() -> {
            stepUp.abrir("RETIRO", como(persona));
            assertThat(rolDeLaSesion()).isEqualTo("PARTICIPANTE");
            return null;
        });
        // Falla en Java con la transaccion sana: el rol vuelve ahi mismo.
        comoServicio(() -> {
            new Datos(dsl).conContexto(como(persona), d -> {
                assertThatThrownBy(() -> Datos.comoSistema(d, () -> {
                            throw new IllegalStateException("corte sintetico");
                        }))
                        .hasMessage("corte sintetico");
                return null;
            });
            assertThat(rolDeLaSesion()).isEqualTo("PARTICIPANTE");
            return null;
        });
        // Falla la SENTENCIA y la base aborta la transaccion: al volver al punto anterior no queda el rol de sistema.
        comoServicio(() -> {
            new Datos(dsl).conContexto(como(persona), d -> {
                d.execute("SAVEPOINT antes");
                assertThatThrownBy(() -> Datos.comoSistema(d, () -> d.execute("SELECT 1/0")))
                        .isInstanceOf(DataAccessException.class);
                d.execute("ROLLBACK TO SAVEPOINT antes");
                return null;
            });
            assertThat(rolDeLaSesion()).isEqualTo("PARTICIPANTE");
            return null;
        });
    }

    private static String rolDeLaSesion() {
        return (String) siembra.fetchValue("SELECT current_setting('app.rol', true)");
    }

    @Test
    @DisplayName("rechaza · el factor reinscrito hace una hora no abre un step-up (AP-CU04-11); el de hace dos dias si")
    void esperaTrasReinscribir() {
        reinscribio(persona, OffsetDateTime.now().minusDays(2));
        assertThat(comoServicio(() -> stepUp.abrir("RETIRO", como(persona))).tipoDeFactor())
                .isEqualTo("TOTP");
        var haceUnaHora = OffsetDateTime.now().minusHours(1).truncatedTo(ChronoUnit.SECONDS);
        reinscribio(persona, haceUnaHora);

        assertThatThrownBy(() -> comoServicio(() -> stepUp.abrir("RETIRO", como(persona))))
                .isInstanceOfSatisfying(ErrorDeNegocio.class, e -> {
                    assertThat(e.codigo().valor()).isEqualTo("AP-CU04-11");
                    assertThat(OffsetDateTime.parse(
                                    e.detalle().get("habilitadoDesde").toString()))
                            .isEqualTo(haceUnaHora.plusHours(24));
                });

        // La espera es de quien reinscribio: la de otra persona no se le aplica.
        UUID otra = persona();
        fixtura.factor(otra, "TOTP", true, true);
        assertThat(comoServicio(() -> stepUp.abrir("RETIRO", como(otra))).id()).isNotNull();
    }

    private static void reinscribio(UUID quien, OffsetDateTime cuando) {
        siembra.execute(
                """
                INSERT INTO identidad.solicitud_recuperacion_acceso (usuario_id, alcance, estado, motivo, decidida_por,
                    decidida_en, motivo_decision, enfriamiento_hasta, completada_en, clave_idempotencia)
                VALUES (?, 'FACTOR', 'COMPLETADA', 'sintetico', ?, ?::timestamptz, 'sintetico',
                    ?::timestamptz, ?::timestamptz, ?)
                """,
                quien,
                persona(),
                cuando.toString(),
                cuando.plusDays(1).toString(),
                cuando.toString(),
                "e1-" + UUID.randomUUID());
    }
}
