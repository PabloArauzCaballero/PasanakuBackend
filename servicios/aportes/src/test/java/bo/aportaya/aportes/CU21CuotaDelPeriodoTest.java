package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.aportes.aplicacion.CU21AbrirCuotaDelPeriodo;
import bo.aportaya.aportes.aplicacion.CU21AbrirCuotaDelPeriodo.PeriodoAbierto;
import bo.aportaya.aportes.aplicacion.CU21AbrirCuotaDelPeriodo.Resultado;
import bo.aportaya.aportes.aplicacion.CalendarioDelPeriodo;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * B-15 / R8-01 · las cuotas de un periodo nacen cuando llega {@code grupos.periodo_abierto}, sin el endpoint de
 * operaciones. Contra PostgreSQL real con el rol de produccion ({@code SET LOCAL ROLE svc_aportes}); datos sinteticos. Los
 * tres niveles del contrato del evento: correcto (tres cupos → tres cuotas), limite (el mismo mensaje dos veces; el mismo
 * periodo con otro id) e invalido (periodo no ABIERTO, sin cupos). El doble de `grupos` del armado cuenta preguntas: el
 * consumidor no debe preguntar nada.
 */
class CU21CuotaDelPeriodoTest extends BaseDeCalendario {

    private static final LocalDate LIMITE = LocalDate.of(2026, 6, 12);
    private static final LocalDate GRACIA = LocalDate.of(2026, 6, 15);

    private CU21AbrirCuotaDelPeriodo abridor() {
        return new CU21AbrirCuotaDelPeriodo(
                new Datos(dsl), consumidos, generador(), mora(Reloj.delSistema()), retirados(Reloj.delSistema()));
    }

    private CU21AbrirCuotaDelPeriodo.Salida procesarConRolReal(PeriodoAbierto e) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_aportes");
            return abridor().procesar(e);
        });
    }

    private static PeriodoAbierto evento(UUID eventoId, CalendarioDelPeriodo.Periodo periodo) {
        return new PeriodoAbierto(eventoId, UUID.randomUUID(), periodo);
    }

    /** El periodo 2 tal como lo trae el evento: ABIERTO, con los cupos de la fixtura y Bs 500 cada uno. */
    private static CalendarioDelPeriodo.Periodo periodoDos(FixturaDeAportes.PeriodoDePrueba p, String estado) {
        var cupos = p.cupos().stream()
                .map(c -> new CalendarioDelPeriodo.Cupo(c.cupoId(), c.participanteId(), bob("500.00")))
                .toList();
        return new CalendarioDelPeriodo.Periodo(p.periodoId(), p.grupoId(), 2, estado, LIMITE, GRACIA, cupos);
    }

    private int cuotas(UUID periodoId) {
        return contar(
                "SELECT count(*)::int FROM aportes.obligacion_aporte WHERE periodo_id = ? AND tipo = 'APORTE_PERIODICO' AND estado = 'PENDIENTE'",
                periodoId);
    }

    private int marcas(UUID eventoId) {
        return contar("SELECT count(*)::int FROM aportes.evento_consumido WHERE id_evento = ?", eventoId);
    }

    @Test
    @DisplayName("Dado un período que se abre con tres cupos ocupados · Cuando aportes recibe el aviso de apertura "
            + "del período · Entonces cada cupo tiene su obligación del período PENDIENTE por el aporte pactado · "
            + "Y se avisa una sola vez que las obligaciones se generaron")
    void correcto() {
        fixtura.feriado(LocalDate.of(2026, 6, 6), "Dia del Maestro - sintetico de prueba");
        var p = fixtura.periodoAbierto(3, LIMITE, GRACIA);

        var salida = procesarConRolReal(evento(UUID.randomUUID(), periodoDos(p, "ABIERTO")));

        assertThat(salida.resultado()).isEqualTo(Resultado.GENERADA);
        assertThat(salida.creadas()).isEqualTo(3);
        assertThat(cuotas(p.periodoId())).isEqualTo(3);
        assertThat(contar(
                        "SELECT count(*)::int FROM aportes.obligacion_aporte WHERE periodo_id = ? AND monto_esperado = 500.00",
                        p.periodoId()))
                .isEqualTo(3);
        assertThat(eventosDeGeneracion(p.periodoId())).isEqualTo(1);
        assertThat(grupos.preguntas).isZero();
    }

    @Test
    @DisplayName("Dado un aviso de apertura que llega dos veces · Cuando se procesa el segundo · Entonces no se crea "
            + "ninguna obligación nueva ni se repite el aviso de generación")
    void limiteMismoMensajeDosVeces() {
        fixtura.feriado(LocalDate.of(2026, 6, 6), "Dia del Maestro - sintetico de prueba");
        var p = fixtura.periodoAbierto(3, LIMITE, GRACIA);
        UUID eventoId = UUID.randomUUID();
        procesarConRolReal(evento(eventoId, periodoDos(p, "ABIERTO")));

        var segunda = procesarConRolReal(evento(eventoId, periodoDos(p, "ABIERTO")));

        assertThat(segunda.resultado()).isEqualTo(Resultado.DUPLICADO);
        assertThat(segunda.creadas()).isZero();
        assertThat(cuotas(p.periodoId())).isEqualTo(3);
        assertThat(marcas(eventoId)).isEqualTo(1);
        assertThat(eventosDeGeneracion(p.periodoId())).isEqualTo(1);
    }

    @Test
    @DisplayName("Dado un período cuyas obligaciones ya existen, aunque las haya creado otro camino · Cuando llega "
            + "otro aviso de apertura del mismo período · Entonces no se crea ninguna obligación nueva ni se "
            + "repite el aviso de generación")
    void limiteOtroIdMismoPeriodo() {
        fixtura.feriado(LocalDate.of(2026, 6, 6), "Dia del Maestro - sintetico de prueba");
        var p = fixtura.periodoAbierto(2, LIMITE, GRACIA);
        // Otro camino: la generacion de operaciones (POST /aportes/periodos/{id}/obligaciones), con grupos simulado.
        afirma(p, LIMITE, GRACIA);
        assertThat(generar(p.periodoId()).creadas()).isEqualTo(2);

        var reemision = procesarConRolReal(evento(UUID.randomUUID(), periodoDos(p, "ABIERTO")));

        assertThat(reemision.resultado()).isEqualTo(Resultado.GENERADA);
        assertThat(reemision.creadas()).isZero();
        assertThat(cuotas(p.periodoId())).isEqualTo(2);
        assertThat(eventosDeGeneracion(p.periodoId())).isEqualTo(1);
    }

    @Test
    @DisplayName("Dado un aviso de apertura de un período que no está abierto · Cuando se procesa · Entonces se "
            + "rechaza por PERIODO_CERRADO sin crear obligaciones ni darlo por procesado")
    void invalidoPeriodoNoAbierto() {
        var p = fixtura.periodoAbierto(2, LIMITE, GRACIA);
        UUID eventoId = UUID.randomUUID();

        assertThatThrownBy(() -> procesarConRolReal(evento(eventoId, periodoDos(p, "PROGRAMADO"))))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(
                        e -> assertThat(((ErrorDeNegocio) e).codigo().valor()).isEqualTo("AP-CU21-04"));

        assertThat(cuotas(p.periodoId())).isZero();
        assertThat(marcas(eventoId)).isZero();
    }

    @Test
    @DisplayName("Dado un aviso de apertura sin cupos · Cuando se procesa · Entonces se rechaza sin crear "
            + "obligaciones ni darlo por procesado")
    void invalidoSinCupos() {
        var p = fixtura.periodoAbierto(2, LIMITE, GRACIA);
        UUID eventoId = UUID.randomUUID();
        var sinCupos =
                new CalendarioDelPeriodo.Periodo(p.periodoId(), p.grupoId(), 2, "ABIERTO", LIMITE, GRACIA, List.of());

        assertThatThrownBy(() -> procesarConRolReal(evento(eventoId, sinCupos))).isInstanceOf(ErrorDeNegocio.class);

        assertThat(cuotas(p.periodoId())).isZero();
        assertThat(marcas(eventoId)).isZero();
    }
}
