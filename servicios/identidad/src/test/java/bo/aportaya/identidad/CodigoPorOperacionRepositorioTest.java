package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.aplicacion.CU04StepUp;
import bo.aportaya.identidad.dominio.AtaduraDeEvidencia;
import bo.aportaya.identidad.dominio.LigaduraDeRetiro;
import bo.aportaya.identidad.infraestructura.SecretoDeInvitacion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-04 · un codigo por correo confirma solo aquello para lo que se pidio. PostgreSQL real y el rol del servicio. */
class CodigoPorOperacionRepositorioTest extends BaseDeReplicasDeIdentidad {

    private static final UUID CUENTA = UUID.randomUUID();
    private static final UUID DESTINATARIO = UUID.randomUUID();

    private Instant hora = Instant.now().truncatedTo(ChronoUnit.MICROS);
    private final Replica identidad = replica(() -> hora);
    private final UUID ana = persona();

    private static LigaduraDeRetiro retiro(String monto, String clave) {
        return LigaduraDeRetiro.de("RETIRO", CUENTA.toString(), DESTINATARIO.toString(), monto, "BOB", clave)
                .orElseThrow();
    }

    private static LigaduraDeRetiro compra(String monto, String clave) {
        return LigaduraDeRetiro.de("COMPRA", CUENTA.toString(), DESTINATARIO.toString(), monto, "BOB", clave)
                .orElseThrow();
    }

    private CU04StepUp.Desafio abrir(LigaduraDeRetiro operacion) {
        return transaccion.execute(t ->
                identidad.stepUp().abrir(operacion.proposito(), Optional.empty(), Optional.of(operacion), como(ana)));
    }

    private CU04StepUp.Desafio abrir(AtaduraDeEvidencia acto) {
        return transaccion.execute(t ->
                identidad.stepUp().abrir("ADMIN", Optional.of(acto), Optional.<LigaduraDeRetiro>empty(), como(ana)));
    }

    private String confirmar(CU04StepUp.Desafio desafio, String codigo) {
        try {
            return verificarComoEnProduccion(identidad.stepUp(), desafio.id(), codigo, como(ana))
                            .jwt()
                            .isBlank()
                    ? "sin evidencia"
                    : "confirmada";
        } catch (ErrorDeNegocio rechazo) {
            return rechazo.codigo().valor();
        }
    }

    private void exigeEspera(Runnable pedido, Instant desde) {
        assertThatThrownBy(pedido::run).isInstanceOfSatisfying(ErrorDeNegocio.class, e -> {
            assertThat(e.codigo().valor()).isEqualTo("AP-CU04-17");
            assertThat(e.detalle()).containsEntry("desde", desde.toString());
        });
    }

    private String ultimoCodigo() {
        return identidad.correo().ultimo().codigo();
    }

    private int enviados() {
        return identidad.correo().enviados.size();
    }

    @Test
    @DisplayName("correcto: volver a la misma operacion usa el codigo que ya llego, sin otro correo")
    void laMismaOperacion() {
        abrir(retiro("50.00", "k-1"));
        var otraVez = abrir(retiro("50.00", "k-1"));

        assertThat(enviados()).isEqualTo(1);
        assertThat(confirmar(otraVez, ultimoCodigo())).isEqualTo("confirmada");
    }

    @Test
    @DisplayName(
            "limite: otra operacion antes del minuto dice desde cuando, y el codigo de la primera sigue siendo suyo")
    void otraAntesDelMinuto() {
        Instant primero = hora;
        var chica = abrir(retiro("50.00", "k-1"));
        hora = hora.plusSeconds(20);

        exigeEspera(() -> abrir(retiro("5000.00", "k-2")), primero.plusSeconds(60));
        exigeEspera(() -> abrir(retiro("50.00", "k-2")), primero.plusSeconds(60));
        exigeEspera(() -> abrir(compra("50.00", "k-1")), primero.plusSeconds(60));

        assertThat(enviados()).isEqualTo(1);
        assertThat(confirmar(chica, ultimoCodigo())).isEqualTo("confirmada");
    }

    @Test
    @DisplayName("limite: pasado el minuto, otra operacion manda su codigo y el de la anterior deja de servir")
    void otraPasadoElMinuto() {
        var primera = abrir(retiro("50.00", "k-1"));
        String codigoViejo = ultimoCodigo();
        hora = hora.plusSeconds(61);
        var segunda = abrir(retiro("70.00", "k-2"));
        String codigoNuevo = ultimoCodigo();

        assertThat(enviados()).isEqualTo(2);
        assertThat(confirmar(primera, codigoViejo)).isEqualTo("AP-CU04-04");
        assertThat(confirmar(segunda, codigoNuevo)).isEqualTo("confirmada");
    }

    @Test
    @DisplayName("invalido: el codigo de una operacion no confirma otra, y presentarlo en la otra no lo gasta")
    void noSeCruzan() {
        var primera = abrir(retiro("50.00", "k-1"));
        hora = hora.plusSeconds(61);
        var segunda = abrir(compra("50.00", "k-1"));
        String deLaSegunda = ultimoCodigo();

        assertThat(confirmar(primera, deLaSegunda)).isEqualTo("AP-CU04-04");
        assertThat(confirmar(segunda, deLaSegunda)).isEqualTo("confirmada");
    }

    @Test
    @DisplayName("invalido: el codigo para entrar no confirma una operacion, ni el de una operacion abre la sesion")
    void elIngresoEsAparte() {
        var retiro = abrir(retiro("50.00", "k-1"));
        String deRetiro = ultimoCodigo();
        assertThat(entrarCon(deRetiro)).isFalse();

        hora = hora.plusSeconds(61);
        transaccion.execute(t -> identidad.factor().emitir(ana, "CORREO", DESTINO));
        String deIngreso = ultimoCodigo();
        assertThat(enviados()).isEqualTo(2);
        assertThat(confirmar(retiro, deIngreso)).isEqualTo("AP-CU04-04");
        assertThat(entrarCon(deIngreso)).isTrue();
    }

    @Test
    @DisplayName("limite: entrar y confirmar no se hacen esperar ni se reemplazan, ni en el mismo minuto")
    void cadaLadoConSuMinuto() {
        var retiro = abrir(retiro("50.00", "k-1"));
        String deRetiro = ultimoCodigo();
        transaccion.execute(t -> identidad.factor().emitir(ana, "CORREO", DESTINO));
        String deIngreso = ultimoCodigo();

        assertThat(enviados()).isEqualTo(2);
        assertThat(confirmar(retiro, deRetiro)).isEqualTo("confirmada");
        assertThat(entrarCon(deIngreso)).isTrue();
    }

    private Boolean entrarCon(String codigo) {
        return transaccion.execute(t -> identidad.factor().validar(ana, "CORREO", codigo));
    }

    @Test
    @DisplayName("invalido: la firma de un operador para un acto no sirve para otro recurso")
    void losActosDeOperador() {
        var uno = new AtaduraDeEvidencia("aportaya-entregas", "VERIFICAR_CUENTA_DESTINO", CUENTA, null, null);
        var otro = new AtaduraDeEvidencia("aportaya-entregas", "VERIFICAR_CUENTA_DESTINO", DESTINATARIO, null, null);
        var primero = abrir(uno);
        exigeEspera(() -> abrir(otro), hora.plusSeconds(60));
        assertThat(confirmar(primero, ultimoCodigo())).isEqualTo("confirmada");
    }

    @Test
    @DisplayName(
            "convivencia: un codigo guardado por la version anterior no confirma; se dice que se pida otro y el otro sirve")
    void codigoDeLaVersionAnterior() {
        var desafio = abrir(retiro("50.00", "k-1"));
        String codigo = ultimoCodigo();
        comoLoGuardabaLaVersionAnterior(codigo);

        assertThat(confirmar(desafio, codigo)).isEqualTo("AP-CU04-04");
        exigeEspera(() -> abrir(retiro("50.00", "k-1")), hora.plusSeconds(60));

        hora = hora.plusSeconds(61);
        var nuevo = abrir(retiro("50.00", "k-1"));
        assertThat(confirmar(nuevo, ultimoCodigo())).isEqualTo("confirmada");
    }

    @Test
    @DisplayName("convivencia: la version anterior no reconoce el codigo de esta: compara otra huella")
    void laVersionAnteriorNoLoAcepta() {
        abrir(retiro("50.00", "k-1"));

        assertThat(siembra.fetchOne(
                                "SELECT hash_token FROM identidad.token_verificacion WHERE usuario_id = ? AND estado = 'ENVIADO'",
                                ana)
                        .get(0, String.class))
                .isNotEqualTo(huellaDeLaVersionAnterior(ultimoCodigo()));
    }

    private String huellaDeLaVersionAnterior(String codigo) {
        return new SecretoDeInvitacion(PEPPER).firmar("desafio-factor", ana + ":" + codigo);
    }

    private void comoLoGuardabaLaVersionAnterior(String codigo) {
        assertThat(siembra.execute(
                        """
                        UPDATE identidad.token_verificacion
                           SET hash_token = ?, proposito_operacion = NULL, huella_operacion = NULL
                         WHERE usuario_id = ? AND estado = 'ENVIADO'
                        """,
                        huellaDeLaVersionAnterior(codigo),
                        ana))
                .isEqualTo(1);
    }
}
