package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.aplicacion.CU04StepUp;
import bo.aportaya.identidad.dominio.LigaduraDeRetiro;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-04 · el codigo de una operacion se presenta en la sesion que lo pidio, y entrar y confirmar no se estorban. */
class CodigoPorSesionRepositorioTest extends BaseDeReplicasDeIdentidad {

    private static final UUID CUENTA = UUID.randomUUID();
    private static final UUID DESTINATARIO = UUID.randomUUID();

    private Instant hora = Instant.now().truncatedTo(ChronoUnit.MICROS);
    private final Replica identidad = replica(() -> hora);
    private final UUID ana = persona();
    private final UUID telefono = UUID.randomUUID();
    private final UUID otraSesion = UUID.randomUUID();

    private ContextoSesion en(UUID sesion) {
        return new ContextoSesion(
                ana, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()), "equipo", sesion);
    }

    private CU04StepUp.Desafio retirar(String clave, UUID sesion) {
        var retiro = LigaduraDeRetiro.de("RETIRO", CUENTA.toString(), DESTINATARIO.toString(), "50.00", "BOB", clave);
        return transaccion.execute(t -> identidad.stepUp().abrir("RETIRO", Optional.empty(), retiro, en(sesion)));
    }

    private String confirmar(CU04StepUp.Desafio desafio, String codigo, UUID sesion) {
        try {
            verificarComoEnProduccion(identidad.stepUp(), desafio.id(), codigo, en(sesion));
            return "confirmada";
        } catch (ErrorDeNegocio rechazo) {
            return rechazo.codigo().valor() + " " + rechazo.getMessage();
        }
    }

    private boolean pedirCodigoParaEntrar() {
        return transaccion.execute(t ->
                identidad.factor().emitirParaIngresar(ana, "CORREO", DESTINO).id() != null);
    }

    private boolean entrarCon(String codigo) {
        return transaccion.execute(t -> identidad.factor().validar(ana, "CORREO", codigo));
    }

    private String ultimoCodigo() {
        return identidad.correo().ultimo().codigo();
    }

    @Test
    @DisplayName("correcto: renovar la sesion a mitad no molesta, porque sigue siendo la misma")
    void laMismaSesion() {
        var desafio = retirar("k-1", telefono);

        assertThat(confirmar(desafio, ultimoCodigo(), telefono)).isEqualTo("confirmada");
    }

    @Test
    @DisplayName("invalido: en otra sesion pide un codigo nuevo y lo dice; el que se pide ahi sirve")
    void otraSesion() {
        var desafio = retirar("k-1", telefono);

        assertThat(confirmar(desafio, ultimoCodigo(), otraSesion))
                .isEqualTo("AP-CU04-04 Ese codigo ya no sirve. Pedi uno nuevo.");

        hora = hora.plusSeconds(61);
        var nuevo = retirar("k-1", otraSesion);
        assertThat(identidad.correo().enviados).hasSize(2);
        assertThat(confirmar(nuevo, ultimoCodigo(), otraSesion)).isEqualTo("confirmada");
    }

    @Test
    @DisplayName("limite: el mismo pedido desde otra sesion no reusa el codigo de la primera: espera el minuto")
    void otraSesionEspera() {
        Instant primero = hora;
        var desafio = retirar("k-1", telefono);

        assertThatThrownBy(() -> retirar("k-1", otraSesion)).isInstanceOfSatisfying(ErrorDeNegocio.class, e -> {
            assertThat(e.codigo().valor()).isEqualTo("AP-CU04-17");
            assertThat(e.detalle())
                    .containsEntry("desde", primero.plusSeconds(60).toString());
        });
        assertThat(confirmar(desafio, ultimoCodigo(), telefono)).isEqualTo("confirmada");
    }

    @Test
    @DisplayName("correcto: el codigo para entrar y el de una operacion salen en el mismo minuto, y sirven los dos")
    void entrarYConfirmarNoSeEstorban() {
        assertThat(pedirCodigoParaEntrar()).isTrue();
        String deIngreso = ultimoCodigo();
        var desafio = retirar("k-1", telefono);
        String deRetiro = ultimoCodigo();

        assertThat(identidad.correo().enviados).hasSize(2);
        assertThat(entrarCon(deIngreso)).isTrue();
        assertThat(confirmar(desafio, deRetiro, telefono)).isEqualTo("confirmada");
    }

    @Test
    @DisplayName("limite: cada uno espera su propio minuto")
    void cadaUnoSuMinuto() {
        pedirCodigoParaEntrar();
        assertThat(entrarCon("no-es")).isFalse();
        hora = hora.plusSeconds(30);
        retirar("k-1", telefono);

        assertThat(pedirCodigoParaEntrar()).isFalse();
        assertThatThrownBy(() -> retirar("k-2", telefono)).isInstanceOf(ErrorDeNegocio.class);
        hora = hora.plusSeconds(31);
        assertThat(pedirCodigoParaEntrar()).isTrue();
        assertThatThrownBy(() -> retirar("k-2", telefono)).isInstanceOf(ErrorDeNegocio.class);
        assertThat(identidad.correo().enviados).hasSize(3);
    }

    @Test
    @DisplayName("convivencia: un codigo de la version anterior, sin proposito, hace esperar a los dos")
    void elDeAntesCuentaEnLosDos() {
        pedirCodigoParaEntrar();
        siembra.execute(
                """
                UPDATE identidad.token_verificacion SET proposito_operacion = NULL, huella_operacion = NULL
                 WHERE usuario_id = ?
                """,
                ana);

        assertThat(pedirCodigoParaEntrar()).isFalse();
        assertThatThrownBy(() -> retirar("k-1", telefono)).isInstanceOf(ErrorDeNegocio.class);
        assertThat(identidad.correo().enviados).hasSize(1);
    }
}
