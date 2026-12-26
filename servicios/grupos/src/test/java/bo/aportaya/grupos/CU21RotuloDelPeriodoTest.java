package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.grupos.aplicacion.Consultas;
import bo.aportaya.grupos.infraestructura.CalendarioDeAportesRepositorio;
import bo.aportaya.grupos.infraestructura.ConsultasRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * B-58 · la admisibilidad del pago que `aportes` consulta antes de cobrar suma el rotulo del periodo (nombre del grupo y
 * numero) para el aviso del cobro. PostgreSQL real con el rol {@code svc_grupos}; datos sinteticos. Lo que se cuida: el
 * rotulo solo sale para el titular y solo de un periodo de SU grupo (sin fuga del nombre de un grupo ajeno).
 */
class CU21RotuloDelPeriodoTest extends BaseDeInicio {

    private Consultas consultas() {
        return new Consultas(new Datos(dsl), new ConsultasRepositorio(), new CalendarioDeAportesRepositorio());
    }

    private Consultas.Admisibilidad admisibilidad(UUID participante, UUID periodo, UUID usuario) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_grupos");
            return consultas().admisibilidadDePago(participante, periodo, de(usuario));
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
    @DisplayName(
            "Dado el titular de un cupo · Cuando aportes pregunta si puede cobrarle el periodo 2 · Entonces recibe "
                    + "ademas el nombre del grupo y el numero 2")
    void elTitularRecibeElRotulo() {
        UUID grupo = iniciado("Pasanaku sintetico B58");

        var a = admisibilidad(delOrganizador(grupo), periodo(grupo, 2), organizador);

        assertThat(a.esDelUsuario()).isTrue();
        assertThat(a.rotulo()).contains(new Consultas.Rotulo("Pasanaku sintetico B58", 2));
        // CU-09: la misma fecha que guarda la base; al titular, y a nadie mas.
        var ingreso = dslFixtura
                .fetchOne("SELECT fecha_ingreso FROM grupos.participante WHERE id = ?", delOrganizador(grupo))
                .get(0, java.time.OffsetDateTime.class);
        assertThat(a.participaDesde()).hasValueSatisfying(d -> assertThat(d).isEqualTo(ingreso));
    }

    @Test
    @DisplayName(
            "Dado el titular de un cupo · Cuando pregunta por un periodo de OTRO grupo · Entonces no recibe el nombre "
                    + "de ese grupo")
    void periodoAjenoSinRotulo() {
        UUID mio = iniciado("Grupo propio B58");
        UUID ajeno = iniciado("Grupo ajeno B58");

        var a = admisibilidad(delOrganizador(mio), periodo(ajeno, 1), organizador);

        assertThat(a.rotulo()).isEmpty();
    }

    @Test
    @DisplayName(
            "Dado alguien que no es el titular · Cuando pregunta por el participante de otro · Entonces solo sabe que "
                    + "no es suyo, sin rotulo")
    void quienNoEsTitularNoRecibeNada() {
        UUID grupo = iniciado("Grupo B58 de otro");

        var a = admisibilidad(delOrganizador(grupo), periodo(grupo, 1), fixtura.usuario());

        assertThat(a.esDelUsuario()).isFalse();
        assertThat(a.rotulo()).isEmpty();
        assertThat(a.participaDesde()).isEmpty();
    }
}
