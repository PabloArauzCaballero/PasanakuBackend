package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.util.Locale;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

/**
 * El deber de reserva sobre CU-41 y CU-42: a la persona no le llega nada que delate que su operacion se registro. No
 * avisa el motor, no lo muestra la base con su sesion y no queda escrito en la bitacora tecnica. Norma: GAFI R.21 b) y la
 * R.A. UIF/050/2026.
 */
class ReservaDeOperacionesRepositorioTest extends EscenarioDeUmbrales {

    private static final String EVENTOS = "SELECT count(*)::int FROM cumplimiento.evento_dominio";

    @Test
    @DisplayName("reserva: alcanzar el umbral no publica ningun evento, asi que nadie puede armar un aviso con el")
    void sinEventos() {
        int antes = contar(EVENTOS);
        avisar(confirmar("RECARGA", "1500.00", 0));
        avisar(confirmar("TRANSFERENCIA_P2P", "2500.00", 0));
        confirmar("RETIRO", "3000.00", 6);
        puestaAlDia().ejecutar();
        assertThat(registradas("PCC-01")).hasSize(2);
        assertThat(registradas("ROG-03")).isNotEmpty();
        assertThat(contar(EVENTOS)).isEqualTo(antes);
    }

    @Test
    @DisplayName("rls: con la sesion de la propia persona no se ve ni una fila, tampoco por la funcion del control")
    void laPersonaNoVeNada() {
        avisar(confirmar("RECARGA", "1500.00", 0));
        assertThat(visibles("PARTICIPANTE", REGISTROS)).isZero();
        assertThat(visibles("PARTICIPANTE", EVALUADAS)).isZero();
        // La funcion corre con los permisos de quien llama: si no ve las operaciones, no puede deducir faltantes.
        assertThat(visibles("PARTICIPANTE", FALTANTES)).isZero();
        // Contraprueba: las filas existen y quien tiene el permiso las ve.
        assertThat(visibles("BACKOFFICE", REGISTROS)).isPositive();
        assertThat(visibles("BACKOFFICE", EVALUADAS)).isPositive();
    }

    private static final String REGISTROS = "SELECT count(*)::int FROM cumplimiento.registro_operacion_relevante";
    private static final String EVALUADAS = "SELECT count(*)::int FROM cumplimiento.operacion_evaluada_uif";
    private static final String FALTANTES =
            "SELECT count(*)::int FROM cumplimiento.fn_uif_formularios_faltantes(DATE '2026-10-01', DATE '2026-12-31')";

    private int visibles(String rol, String consulta) {
        var ctx = ContextoSesion.de(usuario, rol, new Traza(UUID.randomUUID().toString()));
        return transaccion.execute(
                t -> new Datos(dsl).conContexto(ctx, d -> d.fetchOne(consulta).get(0, Integer.class)));
    }

    @Test
    @DisplayName("reserva: la bitacora tecnica no dice quien es, cuanto movio ni que se registro algo")
    void bitacoraMuda() {
        Logger raiz = (Logger) LoggerFactory.getLogger("bo.aportaya");
        Level previo = raiz.getLevel();
        ListAppender<ILoggingEvent> escuchadas = new ListAppender<>();
        escuchadas.start();
        raiz.addAppender(escuchadas);
        raiz.setLevel(Level.DEBUG);
        try {
            raiz.debug("contraprueba");
            avisar(confirmar("RECARGA", "1500.00", 0));
            confirmar("RETIRO", "1777.00", 0);
            puestaAlDia().ejecutar();
        } finally {
            raiz.setLevel(previo);
            raiz.detachAppender(escuchadas);
        }
        assertThat(registradas("PCC-01")).isNotEmpty();
        assertThat(escuchadas.list).isNotEmpty().allSatisfy(linea -> assertThat(
                        linea.getFormattedMessage().toLowerCase(Locale.ROOT))
                .doesNotContain(usuario.toString(), "1500", "1777", "pcc", "rog", "umbral", "formulario", "sospech"));
    }
}
