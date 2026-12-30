package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.grupos.aplicacion.Consultas;
import bo.aportaya.grupos.dominio.TitularParaCobro;
import bo.aportaya.grupos.infraestructura.CalendarioDeAportesRepositorio;
import bo.aportaya.grupos.infraestructura.ConsultasRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import java.time.LocalDate;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** CU-21 · de quien es hoy una participacion y si el periodo admite el pago, con la base y el rol {@code svc_grupos}. Datos sinteticos. */
class TitularParaCobroRepositorioTest extends BaseDeInicio {

    private Consultas consultas() {
        return new Consultas(new Datos(dsl), new ConsultasRepositorio(), new CalendarioDeAportesRepositorio());
    }

    /** Pregunta la cuenta de servicio de aportes, que no es de ningun grupo. */
    private Optional<TitularParaCobro> titular(UUID participante, UUID periodo) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_grupos");
            return consultas().titularParaCobro(participante, periodo, de(UUID.randomUUID()));
        });
    }

    private UUID iniciado(String nombre) {
        UUID grupo = grupoAbierto(4, del1Al(3), Set.of());
        dslFixtura.execute(
                "UPDATE grupos.grupo SET fecha_inicio = ?, nombre = ? WHERE id = ?", LocalDate.now(), nombre, grupo);
        transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_grupos");
            return inicio.iniciar(grupo, UUID.randomUUID(), de(organizador));
        });
        return grupo;
    }

    private UUID periodo(UUID grupo, int numero) {
        return dslFixtura
                .fetchOne("SELECT id FROM grupos.periodo WHERE grupo_id = ? AND numero = ?", grupo, (short) numero)
                .get(0, UUID.class);
    }

    private UUID delOrganizador(UUID grupo) {
        return dslFixtura
                .fetchOne(
                        "SELECT id FROM grupos.participante WHERE grupo_id = ? AND usuario_id = ?", grupo, organizador)
                .get(0, UUID.class);
    }

    @Test
    @DisplayName("correcto · dice la persona, el grupo y el numero, aunque quien pregunta no sea del grupo")
    void correcto() {
        UUID grupo = iniciado("Pasanaku sintetico cobro");

        assertThat(titular(delOrganizador(grupo), periodo(grupo, 2)))
                .contains(new TitularParaCobro(organizador, true, "Pasanaku sintetico cobro", 2));
    }

    @Test
    @DisplayName("correcto · si la participacion cambio de manos, dice la persona de hoy")
    void cambioDeManos() {
        UUID grupo = iniciado("Pasanaku sintetico manos");
        UUID participante = delOrganizador(grupo);
        UUID nueva = fixtura.usuario();
        dslFixtura.execute("UPDATE grupos.participante SET usuario_id = ? WHERE id = ?", nueva, participante);

        assertThat(titular(participante, periodo(grupo, 1)).orElseThrow().usuarioId())
                .isEqualTo(nueva);
    }

    @ParameterizedTest(name = "limite · periodo {0}: admite el pago = {1}, igual que la admisibilidad del pago a mano")
    @CsvSource({"PROGRAMADO,true", "ABIERTO,true", "EN_GRACIA,true", "CERRADO,true", "LIQUIDADO,true", "CANCELADO,false"
    })
    void estadoDelPeriodo(String estado, boolean admite) {
        UUID grupo = iniciado("Pasanaku sintetico estado");
        UUID periodo = periodo(grupo, 3);
        dslFixtura.execute("UPDATE grupos.periodo SET estado = ? WHERE id = ?", estado, periodo);

        assertThat(titular(delOrganizador(grupo), periodo).orElseThrow().periodoAbierto())
                .isEqualTo(admite);
        boolean aMano = transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_grupos");
            return consultas()
                    .admisibilidadDePago(delOrganizador(grupo), periodo, de(organizador))
                    .periodoAbierto();
        });
        assertThat(aMano).isEqualTo(admite);
    }

    @ParameterizedTest(name = "limite · participante {0}: hay a quien cobrarle = {1}")
    @CsvSource({
        "ACTIVO,true",
        "EN_MORA,true",
        "SUSPENDIDO,true",
        "RETIRADO,false",
        "EXPULSADO,false",
        "REEMPLAZADO,false",
        "ACEPTADO_PENDIENTE_FIRMA,false",
        "INVITADO,false",
        "POSTULANTE,false"
    })
    void estadoDelParticipante(String estado, boolean hay) {
        UUID grupo = iniciado("Pasanaku sintetico participante");
        UUID participante = delOrganizador(grupo);
        dslFixtura.execute("UPDATE grupos.participante SET estado = ? WHERE id = ?", estado, participante);

        assertThat(titular(participante, periodo(grupo, 1)).isPresent()).isEqualTo(hay);
    }

    @Test
    @DisplayName("invalido · un periodo de otro grupo, o algo que no existe: vacio")
    void invalido() {
        UUID mio = iniciado("Pasanaku sintetico propio");
        UUID ajeno = iniciado("Pasanaku sintetico ajeno");

        assertThat(titular(delOrganizador(mio), periodo(ajeno, 1))).isEmpty();
        assertThat(titular(UUID.randomUUID(), periodo(mio, 1))).isEmpty();
        assertThat(titular(delOrganizador(mio), UUID.randomUUID())).isEmpty();
    }

    @Test
    @DisplayName("limite · grupo cancelado con el periodo abierto: no se cobra solo; a mano sigue como estaba")
    void grupoCancelado() {
        UUID grupo = iniciado("Pasanaku sintetico cancelado");
        UUID participante = delOrganizador(grupo);
        UUID periodo = periodo(grupo, 1);
        dslFixtura.execute("UPDATE grupos.grupo SET estado = 'CANCELADO' WHERE id = ?", grupo);

        assertThat(titular(participante, periodo).orElseThrow().periodoAbierto())
                .isFalse();
        boolean aMano = transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_grupos");
            return consultas()
                    .admisibilidadDePago(participante, periodo, de(organizador))
                    .periodoAbierto();
        });
        assertThat(aMano).isTrue();
    }
}
