package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.aportes.aplicacion.CU21AbrirCuotaDelPeriodo;
import bo.aportaya.aportes.aplicacion.CU21AbrirCuotaDelPeriodo.Resultado;
import bo.aportaya.aportes.aplicacion.CalendarioDelPeriodo;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * P-16 · niveles limite e invalido de la mora al abrir: gracia que vence HOY; el mismo evento dos veces; el mismo periodo
 * con otro id; dos aperturas a la vez; otro grupo; apertura sin cupos (se revierte entera, sin mora a medias).
 */
class CU21P16AperturaRepetidaTest extends BaseDeMoraAlAbrir {

    // ---------------------------------------------------------------- limite

    @Test
    @DisplayName("Dado una cuota del periodo 1 impaga cuya gracia vence HOY · Cuando se abre el periodo 2 · Entonces "
            + "sigue PENDIENTE: todavia no esta vencida")
    void graciaQueVenceHoyNoEsMora() {
        var g = grupoConPeriodoUnoGenerado(1);
        UUID cuota = cuotasDelUno(g).get(0);
        LocalDate finDeGracia = dsl.fetchOne(
                        "SELECT fecha_fin_gracia FROM aportes.obligacion_aporte WHERE id = ?", cuota)
                .get(0, LocalDate.class);

        var salida = procesar(evento(g.dos()), el(finDeGracia));

        assertThat(salida.creadas()).isEqualTo(1);
        assertThat(salida.enMora()).isZero();
        assertThat(estado(cuota)).isEqualTo("PENDIENTE");
        assertThat(avisosDeMora(cuota)).isZero();
    }

    @Test
    @DisplayName(
            "Dado una apertura ya procesada · Cuando el mismo aviso llega otra vez (reintento) · Entonces no cambia "
                    + "nada: ni otra cuota, ni otro rastro, ni otro aviso de mora")
    void reintentoDelMismoEvento() {
        var g = grupoConPeriodoUnoGenerado(2);
        var e = evento(g.dos());
        procesar(e);

        var segunda = procesar(e);

        assertThat(segunda.resultado()).isEqualTo(Resultado.DUPLICADO);
        assertThat(segunda.enMora()).isZero();
        assertThat(cuotasDe(g.periodo2())).isEqualTo(2);
        assertThat(cuotasDelUno(g)).allSatisfy(id -> {
            assertThat(estado(id)).isEqualTo("EN_MORA");
            assertThat(rastros(id)).isEqualTo(1);
            assertThat(avisosDeMora(id)).isEqualTo(1);
        });
    }

    @Test
    @DisplayName("Dado una apertura ya procesada · Cuando el mismo periodo llega reabierto con otro id de evento · "
            + "Entonces se procesa sin crear cuotas ni volver a pasar a mora ni avisar de nuevo")
    void reaperturaConOtroEvento() {
        var g = grupoConPeriodoUnoGenerado(2);
        procesar(evento(g.dos()));

        var reapertura = procesar(evento(g.dos()));

        assertThat(reapertura.resultado()).isEqualTo(Resultado.GENERADA);
        assertThat(reapertura.creadas()).isZero();
        assertThat(reapertura.enMora()).isZero();
        assertThat(avisosDeMoraDelGrupo(g.p().grupoId())).isEqualTo(2);
        assertThat(cuotasDelUno(g)).allSatisfy(id -> assertThat(rastros(id)).isEqualTo(1));
    }

    @Test
    @DisplayName(
            "Dado dos aperturas del mismo periodo procesadas a la vez con distinto id · Cuando terminan · Entonces "
                    + "cada cuota impaga paso a mora UNA vez, con un rastro y un aviso, y el periodo 2 tiene una cuota por cupo")
    void dosAperturasConcurrentes() throws Exception {
        var g = grupoConPeriodoUnoGenerado(3);
        int rondas = 2;
        ExecutorService hilos = Executors.newFixedThreadPool(rondas);
        try {
            var barrera = new CyclicBarrier(rondas);
            List<Future<CU21AbrirCuotaDelPeriodo.Salida>> salidas = new ArrayList<>();
            for (int i = 0; i < rondas; i++) {
                salidas.add(hilos.submit(() -> {
                    barrera.await(10, TimeUnit.SECONDS);
                    return procesar(evento(g.dos()));
                }));
            }
            int enMora = 0;
            int creadas = 0;
            for (var s : salidas) {
                var salida = s.get(60, TimeUnit.SECONDS);
                enMora += salida.enMora();
                creadas += salida.creadas();
            }
            assertThat(enMora).isEqualTo(3);
            assertThat(creadas).isEqualTo(3);
        } finally {
            hilos.shutdownNow();
        }
        assertThat(cuotasDe(g.periodo2())).isEqualTo(3);
        assertThat(avisosDeMoraDelGrupo(g.p().grupoId())).isEqualTo(3);
        assertThat(cuotasDelUno(g)).allSatisfy(id -> {
            assertThat(estado(id)).isEqualTo("EN_MORA");
            assertThat(rastros(id)).isEqualTo(1);
        });
    }

    @Test
    @DisplayName(
            "Dado otro grupo con una cuota vencida e impaga · Cuando se abre el periodo 2 de este grupo · Entonces "
                    + "la cuota del otro grupo no se toca")
    void otroGrupoNoSeToca() {
        var ajeno = grupoConPeriodoUnoGenerado(1);
        UUID cuotaAjena = cuotasDelUno(ajeno).get(0);
        var g = grupoConPeriodoUnoGenerado(1);

        procesar(evento(g.dos()));

        assertThat(estado(cuotaAjena)).isEqualTo("PENDIENTE");
        assertThat(avisosDeMora(cuotaAjena)).isZero();
        assertThat(estado(cuotasDelUno(g).get(0))).isEqualTo("EN_MORA");
    }

    // ---------------------------------------------------------------- invalido y grupo sin turnos

    @Test
    @DisplayName(
            "Dado una apertura del periodo 2 que llega sin cupos · Cuando se procesa · Entonces se rechaza entera: "
                    + "la cuota impaga del periodo 1 sigue PENDIENTE y no queda aviso de mora")
    void aperturaInvalidaNoDejaMoraAMedias() {
        var g = grupoConPeriodoUnoGenerado(1);
        UUID cuota = cuotasDelUno(g).get(0);
        var sinCupos = new CalendarioDelPeriodo.Periodo(
                g.periodo2(), g.p().grupoId(), 2, "ABIERTO", LIMITE_2, GRACIA_2, List.of());

        assertThatThrownBy(() -> procesar(evento(sinCupos))).isInstanceOf(ErrorDeNegocio.class);

        assertThat(estado(cuota)).isEqualTo("PENDIENTE");
        assertThat(avisosDeMora(cuota)).isZero();
        assertThat(rastros(cuota)).isZero();
    }
}
