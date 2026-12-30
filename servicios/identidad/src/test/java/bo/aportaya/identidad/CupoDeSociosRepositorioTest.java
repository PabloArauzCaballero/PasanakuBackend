package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.identidad.dominio.RepartoDeCorreos;
import bo.aportaya.identidad.dominio.RepartoDeCorreos.Motivo;
import bo.aportaya.identidad.dominio.RepartoDeCorreos.Parte;
import bo.aportaya.identidad.dominio.RepartoDeCorreos.Tope;
import bo.aportaya.identidad.infraestructura.CupoDeCorreosEnBase;
import bo.aportaya.plataforma.datos.Datos;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionTemplate;

/** Condicion 158 · los correos que pide un negocio no le sacan el suyo a nadie, y la reserva vale en los dos sentidos. */
class CupoDeSociosRepositorioTest extends BaseDeAccesoDeOperador {

    /** Los numeros de application.yml. */
    private static final RepartoDeCorreos EL_REAL =
            PiezasDeOperador.reparto(35, 15, 20, 200, 30, 10, 20, new Tope(10, 2), 4);

    private final AtomicReference<Instant> hora =
            new AtomicReference<>(Instant.now().truncatedTo(ChronoUnit.MICROS));
    private final List<UUID> creadas = new ArrayList<>();

    @BeforeEach
    void vaciar() {
        siembra.execute("DELETE FROM identidad.envio_de_correo");
    }

    @AfterEach
    void liberarElPiloto() {
        creadas.forEach(id -> siembra.execute("UPDATE identidad.usuario SET estado = 'ELIMINADO' WHERE id = ?", id));
    }

    private UUID persona() {
        UUID id = fixtura.usuario(TelefonosDePrueba.unico());
        creadas.add(id);
        return id;
    }

    private GestorComoServicio gestor() {
        return new GestorComoServicio(transaccion.getTransactionManager(), dsl);
    }

    private CupoDeCorreosEnBase elCupo() {
        return PiezasDeOperador.cupo(new Datos(dsl), gestor(), hora::get, EL_REAL);
    }

    private boolean recuperar(UUID usuario) {
        return new TransactionTemplate(gestor())
                .execute(t -> elCupo().pedir(dsl, Parte.RECUPERACION, usuario, null))
                .hay();
    }

    private void losDemasSiguen() {
        assertThat(elCupo().paraConfirmarDinero(persona()).hay()).as("dinero").isTrue();
        assertThat(recuperar(persona())).as("recuperar la clave").isTrue();
        assertThat(elCupo().paraIngresar(persona(), null).hay()).as("ingreso").isTrue();
    }

    @Test
    @DisplayName(
            "rechaza · con muchos negocios invitando sin parar, dinero, personal, recuperacion e ingreso siguen saliendo")
    void agotarSocio() {
        int salieron = 0;
        for (int i = 0; i < 60; i++) {
            salieron +=
                    elCupo().paraInvitarDeSocio(persona(), UUID.randomUUID()).hay() ? 1 : 0;
        }
        assertThat(salieron).isEqualTo(EL_REAL.de(Parte.SOCIO));
        assertThat(elCupo().paraInvitarDeSocio(persona(), UUID.randomUUID()).motivo())
                .isEqualTo(Motivo.PARTE);
        losDemasSiguen();
        UUID operador = operadorSinAutenticador(TelefonosDePrueba.unico());
        assertThat(elCupo().paraIngresar(operador, null).hay()).as("personal").isTrue();
        assertThat(elCupo().paraInvitar(operador).hay())
                .as("invitacion del personal")
                .isTrue();
    }

    @Test
    @DisplayName("rechaza · un solo negocio no gasta lo de los otros, tampoco reenviando")
    void unSoloNegocio() {
        UUID insistente = UUID.randomUUID();
        List<UUID> suyas = new ArrayList<>();
        int salieron = 0;
        for (int i = 0; i < 12; i++) {
            UUID invitada = persona();
            if (elCupo().paraInvitarDeSocio(invitada, insistente).hay()) {
                salieron++;
                suyas.add(invitada);
                hora.updateAndGet(h -> h.plusSeconds(1));
            }
        }
        assertThat(salieron).isEqualTo(EL_REAL.porNegocio());
        for (UUID invitada : suyas) {
            assertThat(elCupo().paraInvitarDeSocio(invitada, null).motivo())
                    .as("un reenvio cuenta contra el mismo negocio")
                    .isEqualTo(Motivo.NEGOCIO);
        }
        assertThat(elCupo().paraInvitarDeSocio(persona(), UUID.randomUUID()).hay())
                .as("otro negocio")
                .isTrue();
    }

    @Test
    @DisplayName("rechaza · reenviar muchas veces a la misma persona se corta, y al dia siguiente se puede otra vez")
    void lasMismasReinvitaciones() {
        UUID invitada = persona();
        int salieron = 0;
        for (int i = 0; i < 30; i++) {
            salieron += elCupo().paraInvitarDeSocio(invitada, i == 0 ? UUID.randomUUID() : null)
                            .hay()
                    ? 1
                    : 0;
        }
        assertThat(salieron).isEqualTo(2);
        assertThat(elCupo().paraInvitarDeSocio(invitada, null).motivo()).isEqualTo(Motivo.PERSONA);
        hora.updateAndGet(h -> h.plus(Duration.ofHours(24)));
        assertThat(elCupo().paraInvitarDeSocio(invitada, null).hay()).isTrue();
    }

    @Test
    @DisplayName(
            "rechaza · el personal toma lo que no usaron el alta y los negocios, y nunca lo de dinero, recuperacion ni ingreso")
    void agotarInterno() {
        int salieron = 0;
        for (int i = 0; i < EL_REAL.enComun() + 25; i++) {
            salieron += elCupo().paraInvitar(cadaDiez(i)).hay() ? 1 : 0;
        }
        assertThat(salieron).isEqualTo(EL_REAL.enComun());
        for (int i = 0; i < 20; i++) {
            UUID una = persona();
            for (int j = 0; j < 10; j++) {
                assertThat(elCupo().paraConfirmarDinero(una).hay()).isTrue();
            }
        }
        assertThat(contar("SELECT count(*) FROM identidad.envio_de_correo WHERE parte = 'DINERO'"))
                .isEqualTo(EL_REAL.de(Parte.DINERO));
        assertThat(recuperar(persona())).isTrue();
        assertThat(elCupo().paraIngresar(persona(), null).hay()).isTrue();
    }

    @Test
    @DisplayName("rechaza · con TODAS las otras partes agotadas a la vez, confirmar dinero conserva su tope entero")
    void dineroConservaElSuyo() {
        for (int i = 0; i < EL_REAL.enComun() + 10; i++) {
            int n = i;
            new TransactionTemplate(gestor()).execute(t -> elCupo().pedir(dsl, Parte.ALTA, null, "198.51.100." + n));
            elCupo().paraInvitarDeSocio(cadaDiez(n), UUID.randomUUID());
            elCupo().paraInvitar(cadaDiez(n));
            recuperar(cadaDiez(n));
            elCupo().paraIngresar(cadaDiez(n), null);
        }
        for (int i = 0; i < 30; i++) {
            UUID otra = persona();
            elCupo().paraInvitar(otra);
            elCupo().paraInvitarDeSocio(otra, UUID.randomUUID());
            recuperar(otra);
            elCupo().paraIngresar(otra, null);
        }
        UUID nadie = persona();
        assertThat(elCupo().paraInvitar(nadie).hay()).as("personal").isFalse();
        assertThat(elCupo().paraInvitarDeSocio(nadie, UUID.randomUUID()).hay())
                .as("negocios")
                .isFalse();
        assertThat(recuperar(nadie)).as("recuperar").isFalse();
        assertThat(elCupo().paraIngresar(nadie, null).hay()).as("ingreso").isFalse();

        int salieron = 0;
        for (int i = 0; i < 25; i++) {
            UUID una = persona();
            for (int j = 0; j < 10; j++) {
                salieron += elCupo().paraConfirmarDinero(una).hay() ? 1 : 0;
            }
        }
        assertThat(salieron).isEqualTo(EL_REAL.de(Parte.DINERO));
    }

    /** Una persona cada diez pedidos: el tope por cuenta no es lo que se mide. */
    private UUID cadaDiez(int i) {
        while (creadas.size() <= i / 10) {
            persona();
        }
        return creadas.get(i / 10);
    }
}
