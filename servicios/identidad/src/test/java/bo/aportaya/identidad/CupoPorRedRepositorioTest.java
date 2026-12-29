package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.identidad.dominio.RepartoDeCorreos;
import bo.aportaya.identidad.dominio.RepartoDeCorreos.Motivo;
import bo.aportaya.identidad.dominio.RepartoDeCorreos.Parte;
import bo.aportaya.identidad.dominio.RepartoDeCorreos.Tope;
import bo.aportaya.identidad.dominio.puertos.CupoDeCorreos.Lugar;
import bo.aportaya.identidad.infraestructura.CupoDeCorreosEnBase;
import bo.aportaya.plataforma.datos.Datos;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionTemplate;

/** Condicion 158 · con varias cuentas desde una misma red no se agota lo que comparten todas las personas. */
class CupoPorRedRepositorioTest extends BaseDeAccesoDeOperador {

    private static final String RED = "198.51.100.7";
    private static final String OTRA_RED = "203.0.113.9";
    private static final Instant AHORA = Instant.now().truncatedTo(ChronoUnit.MICROS);

    /** Los numeros de application.yml. */
    private static final RepartoDeCorreos EL_REAL = new RepartoDeCorreos(
            Map.of(
                    Parte.ALTA, new Tope(35, 35, 20),
                    Parte.RECUPERACION, new Tope(15, 3, 6),
                    Parte.INGRESO, new Tope(20, 4, 8),
                    Parte.DINERO, new Tope(200, 10),
                    Parte.SOCIO, new Tope(10, 2),
                    Parte.INTERNO, new Tope(30, 10)),
            4,
            80);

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

    /** La red del ultimo ingreso que salio bien, y despues un fallo desde otra: el fallo no cuenta. */
    private UUID pendienteQueEntroDesde(String red) {
        UUID id = persona();
        siembra.execute("UPDATE identidad.usuario SET estado = 'INCOMPLETO_KYC' WHERE id = ?", id);
        String alta =
                """
                INSERT INTO identidad.intento_autenticacion
                    (usuario_id, identificador_usado, fecha_hora, exitoso, ip_origen, agente_usuario, puntaje_riesgo)
                VALUES (?, 'sintetico', now() - make_interval(mins => ?), ?, ?::inet, 'prueba', 0)
                """;
        siembra.execute(alta, id, 5, true, red);
        siembra.execute(alta, id, 1, false, OTRA_RED);
        return id;
    }

    private GestorComoServicio gestor() {
        return new GestorComoServicio(transaccion.getTransactionManager(), dsl);
    }

    private CupoDeCorreosEnBase elCupo() {
        return PiezasDeOperador.cupo(new Datos(dsl), gestor(), () -> AHORA, EL_REAL);
    }

    private Lugar recuperar(UUID usuario, String red) {
        return new TransactionTemplate(gestor()).execute(t -> elCupo().pedir(dsl, Parte.RECUPERACION, usuario, red));
    }

    @Test
    @DisplayName(
            "rechaza · veinte cuentas desde una red no dejan sin codigo de ingreso ni de clave a quien esta en otra")
    void unaRedNoAgota() {
        int ingresos = 0;
        int claves = 0;
        for (int i = 0; i < 20; i++) {
            UUID una = persona();
            ingresos += elCupo().paraIngresar(una, RED).hay() ? 1 : 0;
            claves += recuperar(una, RED).hay() ? 1 : 0;
        }
        assertThat(ingresos).isEqualTo(EL_REAL.partes().get(Parte.INGRESO).porRed());
        assertThat(claves).isEqualTo(EL_REAL.partes().get(Parte.RECUPERACION).porRed());
        assertThat(elCupo().paraIngresar(persona(), RED).motivo()).isEqualTo(Motivo.RED);
        assertThat(recuperar(persona(), RED).motivo()).isEqualTo(Motivo.RED);
        UUID otra = persona();
        assertThat(elCupo().paraIngresar(otra, OTRA_RED).hay()).isTrue();
        assertThat(recuperar(otra, OTRA_RED).hay()).isTrue();
    }

    @Test
    @DisplayName("rechaza · cada parte cuenta lo suyo: gastar la red en ingresos no frena la clave ni el alta")
    void cadaParteLoSuyo() {
        for (int i = 0; i < 10; i++) {
            elCupo().paraIngresar(persona(), RED);
        }
        assertThat(recuperar(persona(), RED).hay()).isTrue();
        assertThat(new TransactionTemplate(gestor())
                        .execute(t -> elCupo().pedir(dsl, Parte.ALTA, null, RED))
                        .hay())
                .isTrue();
    }

    @Test
    @DisplayName(
            "rechaza · con la sesion abierta y la cuenta sin aprobar cuenta la red del ultimo ingreso que salio bien")
    void conLaSesionAbierta() {
        int salieron = 0;
        for (int i = 0; i < 12; i++) {
            salieron +=
                    elCupo().paraConfirmarDinero(pendienteQueEntroDesde(RED)).hay() ? 1 : 0;
        }
        assertThat(salieron).isEqualTo(EL_REAL.partes().get(Parte.INGRESO).porRed());
        assertThat(elCupo().paraConfirmarDinero(pendienteQueEntroDesde("192.0.2.4"))
                        .hay())
                .isTrue();
        assertThat(elCupo().paraConfirmarDinero(persona()).hay())
                .as("una cuenta aprobada usa lo de dinero")
                .isTrue();
    }

    @Test
    @DisplayName("rechaza · reenviar las invitaciones que no salieron tambien cuenta contra el negocio")
    void reenviarLasRechazadas() {
        UUID insistente = UUID.randomUUID();
        List<UUID> rechazadas = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            UUID invitada = persona();
            if (!elCupo().paraInvitarDeSocio(invitada, insistente).hay()) {
                rechazadas.add(invitada);
            }
        }
        assertThat(rechazadas).hasSize(8).allSatisfy(r -> assertThat(
                        elCupo().paraInvitarDeSocio(r, insistente).motivo())
                .isEqualTo(Motivo.NEGOCIO));
        int sinNegocio = 0;
        for (UUID r : rechazadas) {
            sinNegocio += elCupo().paraInvitarDeSocio(r, null).hay() ? 1 : 0;
        }
        assertThat(sinNegocio)
                .as("los que no se sabe de quien son comparten un tope")
                .isEqualTo(4);
        assertThat(elCupo().paraInvitarDeSocio(persona(), UUID.randomUUID()).hay())
                .as("otro negocio sigue invitando")
                .isTrue();
    }
}
