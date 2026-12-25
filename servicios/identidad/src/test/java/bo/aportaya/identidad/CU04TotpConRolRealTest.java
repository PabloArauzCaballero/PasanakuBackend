package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.aplicacion.EnrolarTotp;
import bo.aportaya.identidad.infraestructura.FactorTotpRepositorio;
import bo.aportaya.identidad.infraestructura.LlavesDeFactor;
import bo.aportaya.identidad.infraestructura.VerificadorTotp;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.web.clientes.CodigoTotp;
import java.time.Instant;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * R2-05 · enrolar el TOTP con el ROL REAL del servicio ({@code svc_identidad}) SIEMPRE, no solo en el modo barrido: es lo
 * que hace que la CI proteja el arreglo de {@code FactorTotpRepositorio.iniciar}. Antes hacia {@code DELETE} sobre
 * {@code identidad.factor_mfa} y el rol no tiene DELETE (solo SELECT, INSERT y UPDATE): con el rol real iniciar fallaba
 * siempre con «permission denied». Datos y llave SINTETICOS.
 */
class CU04TotpConRolRealTest extends BaseDeCU04 {

    private static final String LLAVE = "llave-sintetica-de-integracion-32-caracteres";

    private EnrolarTotp enrolar;

    @BeforeEach
    void armarTotp() {
        var datos = new Datos(dsl);
        var factores = new FactorTotpRepositorio();
        var llaves = new LlavesDeFactor("1:" + LLAVE, "1");
        var verificador =
                new VerificadorTotp(datos, factores, llaves, Reloj.delSistema(), transaccion.getTransactionManager());
        enrolar = new EnrolarTotp(
                datos,
                factores,
                llaves,
                verificador,
                new Outbox("identidad"),
                Reloj.delSistema(),
                PiezasDeOperador.respaldos());
    }

    @Test
    @DisplayName("rls: con el rol real, iniciar el TOTP dos veces deja un solo enrolamiento pendiente y lo confirma el"
            + " codigo del segundo, no el del primero")
    void iniciarDosVecesConElRolReal() {
        UUID usuario = participanteConCredencial(telefonoUnico());

        EnrolarTotp.Inicio primero = comoServicio(() -> enrolar.iniciar(ctx(usuario)));
        EnrolarTotp.Inicio segundo = comoServicio(() -> enrolar.iniciar(ctx(usuario)));

        assertThat(pendientesDe(usuario)).isEqualTo(1);
        String codigoViejo =
                CodigoTotp.de(primero.semillaBase32(), Instant.now().minusSeconds(30));
        assertThatThrownBy(() -> comoServicio(() -> enrolar.confirmar(segundo.factorId(), codigoViejo, ctx(usuario))))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU04-04"));
        // El paso actual, no el anterior: si la ventana de 30 s cambia entre calcularlo y confirmarlo queda a un paso,
        // dentro de la tolerancia. Con el anterior quedaba a dos y la prueba fallaba en el borde (CI, 18:39:30.27Z).
        String codigoNuevo = CodigoTotp.de(segundo.semillaBase32(), Instant.now());
        comoServicio(() -> enrolar.confirmar(segundo.factorId(), codigoNuevo, ctx(usuario)));
        assertThat(confirmadosDe(usuario)).isEqualTo(1);
    }

    private <T> T comoServicio(Supplier<T> acto) {
        return transaccion.execute(estado -> {
            dsl.execute("SET LOCAL ROLE svc_identidad");
            return acto.get();
        });
    }

    private static ContextoSesion ctx(UUID usuario) {
        return ContextoSesion.de(
                usuario, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
    }

    private int pendientesDe(UUID usuario) {
        return (Integer) dsl.fetchValue(
                """
                SELECT count(*)::int FROM identidad.factor_mfa
                WHERE usuario_id = ? AND tipo = 'TOTP' AND confirmado_en IS NULL
                """,
                usuario);
    }

    private int confirmadosDe(UUID usuario) {
        return (Integer) dsl.fetchValue(
                """
                SELECT count(*)::int FROM identidad.factor_mfa
                WHERE usuario_id = ? AND tipo = 'TOTP' AND confirmado_en IS NOT NULL AND activo
                """,
                usuario);
    }

    private static String telefonoUnico() {
        return "+5917%07d".formatted(Math.floorMod(UUID.randomUUID().getMostSignificantBits(), 10_000_000L));
    }
}
