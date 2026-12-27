package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.garantia.aplicacion.AperturaAutomaticaDelExpediente.Resultado;
import bo.aportaya.garantia.dominio.puertos.ObligacionesEnMora;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-25 · la apertura automatica pregunta, abre, vuelve a preguntar y recien ahi avisa: lo que pasa en el medio. PostgreSQL real
 * con el rol del servicio.
 */
class CU25AbrirYConfirmarTest extends BaseDeAvisoDeMora {

    @Test
    @DisplayName(
            "compensa: si el pago entra entre la pregunta y la apertura, el expediente queda anulado y no es reincidencia")
    void pagadaEnElMedio() {
        var c = caso();
        var cuota = cuota(c, UUID.randomUUID());
        var respuestas = new java.util.concurrent.atomic.AtomicInteger();
        ObligacionesEnMora pagaEnElMedio = id -> debiendo(
                        cuota, respuestas.getAndIncrement() == 0 ? cuota.montoPendiente() : Dinero.cero(Moneda.BOB))
                .de(id);

        assertThat(procesar(cuota, c, pagaEnElMedio)).isEqualTo(Resultado.ANULADO);
        assertThat(anulados(cuota)).isEqualTo(1);
        assertThat(avisos(c.usuario())).as("nunca se le dijo que debía").isZero();
        assertThat(contarPrevios(c.usuario())).as("no cuenta como antecedente").isZero();

        assertThat(procesar(cuota, c, pagaEnElMedio)).isEqualTo(Resultado.DUPLICADO);
        assertThat(anulados(cuota)).isEqualTo(1);
    }

    @Test
    @DisplayName("reintento: si aportes se cae después de abrir, la revisión queda pendiente y el reintento la termina")
    void seCaeDespuesDeAbrir() {
        var c = caso();
        var cuota = cuota(c, UUID.randomUUID());
        var respuestas = new java.util.concurrent.atomic.AtomicInteger();
        assertThat(enDosTransacciones(
                        cuota,
                        c,
                        id -> respuestas.getAndIncrement() == 0
                                ? seDebe(cuota).de(id)
                                : ObligacionesEnMora.Resultado.sinRespuesta()))
                .isEqualTo(Resultado.EN_ESPERA);
        assertThat(esperaDe(cuota)).isEqualTo("POR_CONFIRMAR/SIN_RESPUESTA");
        assertThat(expedientes(cuota.obligacionId())).isEqualTo(1);
        assertThat(avisos(c.usuario()))
                .as("sin confirmar la deuda no se le avisa")
                .isZero();

        assertThat(enDosTransacciones(cuota, c, debiendo(cuota, Dinero.cero(Moneda.BOB))))
                .isEqualTo(Resultado.ANULADO);
        assertThat(anulados(cuota)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "evento duplicado: releer el aviso de quien pagó tarde no le anula el expediente ni vuelve a preguntar")
    void releerNoAnula() {
        var c = caso();
        var cuota = cuota(c, UUID.randomUUID());
        assertThat(procesar(cuota, c, seDebe(cuota))).isEqualTo(Resultado.ABIERTO);
        assertThat(procesar(cuota, c, id -> {
                    throw new AssertionError("no se vuelve a preguntar");
                }))
                .isEqualTo(Resultado.DUPLICADO);
        assertThat(anulados(cuota)).isZero();
    }

    @Test
    @DisplayName("compensa: si a la cuota se le corre la fecha mientras se abre, el expediente queda anulado")
    void reprogramadaEnElMedio() {
        var c = caso();
        var cuota = cuota(c, UUID.randomUUID());
        var hoy = bo.aportaya.plataforma.dominio.Reloj.delSistema().hoy();
        var respuestas = new java.util.concurrent.atomic.AtomicInteger();

        assertThat(procesar(cuota, c, id -> debiendo(
                                cuota,
                                cuota.montoPendiente(),
                                respuestas.getAndIncrement() == 0 ? hoy.minusDays(1) : hoy.plusDays(10))
                        .de(id)))
                .isEqualTo(Resultado.ANULADO);
        assertThat(anulados(cuota)).isEqualTo(1);
    }

    @Test
    @DisplayName("reintento: si aportes vuelve y la deuda sigue, el aviso a la persona sale una sola vez")
    void seConfirmaEnElReintento() {
        var c = caso();
        var cuota = cuota(c, UUID.randomUUID());
        var respuestas = new java.util.concurrent.atomic.AtomicInteger();
        enDosTransacciones(
                cuota,
                c,
                id -> respuestas.getAndIncrement() == 0
                        ? seDebe(cuota).de(id)
                        : ObligacionesEnMora.Resultado.sinRespuesta());

        assertThat(enDosTransacciones(cuota, c, seDebe(cuota))).isEqualTo(Resultado.ABIERTO);
        assertThat(enDosTransacciones(cuota, c, seDebe(cuota))).isEqualTo(Resultado.DUPLICADO);

        assertThat(expedientes(cuota.obligacionId())).isEqualTo(1);
        assertThat(avisos(c.usuario())).isEqualTo(1);
    }

    @Test
    @DisplayName("cuadre: lo que debe un grupo en dolares se guarda, se avisa y se muestra en dolares")
    void enDolares() {
        var c = caso();
        var cuota = cuota(c, UUID.randomUUID());

        assertThat(enDosTransacciones(cuota, c, debiendo(cuota, Dinero.de("500.00", Moneda.USD))))
                .isEqualTo(Resultado.ABIERTO);

        assertThat(dslFixtura.fetchValue(
                        "SELECT moneda FROM garantia.registro_incumplimiento WHERE obligacion_id = ?",
                        cuota.obligacionId()))
                .isEqualTo("USD");
        assertThat(dslFixtura.fetchValue(
                        """
                        SELECT payload->>'monto' || ' ' || (payload->>'moneda') FROM garantia.evento_dominio
                         WHERE tipo = 'garantia.incumplimiento_declarado' AND payload->>'usuarioId' = ?
                        """,
                        c.usuario().toString()))
                .isEqualTo("500.00 USD");
        var expediente = transaccion.execute(t -> new bo.aportaya.garantia.infraestructura.ExpedienteRepositorio()
                .porObligacion(dslFixtura, cuota.obligacionId())
                .orElseThrow());
        assertThat(expediente.montoInvolucrado()).isEqualTo(Dinero.de("500.00", Moneda.USD));
    }
}
