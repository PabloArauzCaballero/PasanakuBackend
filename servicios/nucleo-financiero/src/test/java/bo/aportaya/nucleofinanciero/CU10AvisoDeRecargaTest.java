package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.AvisoDePagoDeRecarga;
import bo.aportaya.nucleofinanciero.aplicacion.AvisoDePagoDeRecarga.Resultado;
import bo.aportaya.nucleofinanciero.dominio.puertos.LectorDeAvisoDeRecarga;
import bo.aportaya.nucleofinanciero.infraestructura.LectorDeAvisoSimulado;
import bo.aportaya.nucleofinanciero.infraestructura.RecargasPorPreguntarRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.VerificadorDeFirmaWebhook;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

/** CU-10 · el aviso firmado de la pasarela apura la pregunta al banco; nunca acredita por lo que dice. */
class CU10AvisoDeRecargaTest extends BaseDeRecargaSinAcreditar {

    private static final String PASARELA = "SINTETICA";
    private static final String SECRETO = "secreto-sintetico-de-la-prueba-de-avisos";

    private AvisoDePagoDeRecarga avisos;

    @BeforeEach
    void armar() {
        avisos = con(SECRETO, new LectorDeAvisoSimulado());
    }

    private AvisoDePagoDeRecarga con(String secreto, LectorDeAvisoDeRecarga lector) {
        var fabrica = new StaticListableBeanFactory();
        if (lector != null) {
            fabrica.addBean("lector", lector);
        }
        return new AvisoDePagoDeRecarga(
                flujo,
                new RecargasPorPreguntarRepositorio(),
                new Datos(dsl),
                transaccion.getTransactionManager(),
                fabrica.getBeanProvider(LectorDeAvisoDeRecarga.class),
                Reloj.delSistema(),
                PASARELA,
                secreto);
    }

    private static String cuerpo(UUID orden) {
        return "{\"referencia\":\"" + orden + "\",\"importe\":\"999999.00\",\"estado\":\"PAGADO\"}";
    }

    private Resultado avisar(String cuerpo) {
        return avisar(cuerpo, Instant.now());
    }

    private Resultado avisar(String cuerpo, Instant cuando) {
        String hora = String.valueOf(cuando.getEpochSecond());
        return avisos.recibir(PASARELA, cuerpo, VerificadorDeFirmaWebhook.firmar(hora, cuerpo, SECRETO), hora);
    }

    @Test
    @DisplayName(
            "Dado un aviso firmado de la pasarela por una recarga que el banco confirma · Cuando llega una o más veces, aunque la orden haya vencido hace días · Entonces se acredita una sola vez, por lo que dice el banco y no por lo que dice el aviso")
    void acreditaLoQueDiceElBanco() {
        UUID orden = vencida("60.00", Duration.ofHours(100));
        cobrada(orden, "60.00", ahora().minusHours(99));

        assertThat(consulta().consultar(sistema, 10).consultadas())
                .as("ya paso el plazo de 72 horas")
                .isZero();
        assertThat(avisar(cuerpo(orden))).isEqualTo(Resultado.RECIBIDO);
        assertThat(avisar(cuerpo(orden))).isEqualTo(Resultado.RECIBIDO);

        assertThat(saldo()).isEqualTo(60);
    }

    @Test
    @DisplayName(
            "Dado un aviso firmado de una recarga que el banco todavía no confirma · Cuando llega · Entonces no se acredita nada y se le pide a la pasarela que insista")
    void elBancoTodaviaNo() {
        UUID orden = pedir("60.00");

        assertThat(avisar(cuerpo(orden))).isEqualTo(Resultado.REINTENTAR);
        assertThat(saldo()).isZero();

        cobrada(orden, "60.00", ahora());
        assertThat(avisar(cuerpo(orden))).isEqualTo(Resultado.RECIBIDO);
        assertThat(saldo()).isEqualTo(60);
    }

    @Test
    @DisplayName("rechaza pedir que insista cuando ya no hay nada que preguntar: quedo para Tesoreria o no existe")
    void nadaQuePreguntar() {
        UUID orden = pedir("60.00");
        cobrada(orden, "55.00", ahora());

        assertThat(avisar(cuerpo(orden))).isEqualTo(Resultado.RECIBIDO);
        assertThat(registrado(orden)).isEqualTo("IMPORTE_DISTINTO|55.00|PENDIENTE");
        assertThat(avisar(cuerpo(UUID.randomUUID()))).isEqualTo(Resultado.RECIBIDO);
        assertThat(avisar("no es un aviso")).isEqualTo(Resultado.RECIBIDO);
        assertThat(saldo()).isZero();
    }

    @Test
    @DisplayName(
            "rechaza un aviso con firma mala, de otra pasarela o fuera de los cinco minutos, sin preguntarle nada al banco")
    void noAutentico() {
        UUID orden = pedir("60.00");
        cobrada(orden, "60.00", ahora());
        String cuerpo = cuerpo(orden);
        String hora = String.valueOf(Instant.now().getEpochSecond());
        String firma = VerificadorDeFirmaWebhook.firmar(hora, cuerpo, SECRETO);

        assertThat(avisos.recibir(PASARELA, cuerpo, "0".repeat(64), hora)).isEqualTo(Resultado.NO_AUTENTICO);
        assertThat(avisos.recibir(PASARELA, cuerpo + " ", firma, hora)).isEqualTo(Resultado.NO_AUTENTICO);
        assertThat(avisos.recibir("OTRA", cuerpo, firma, hora)).isEqualTo(Resultado.NO_AUTENTICO);
        assertThat(avisos.recibir(PASARELA, cuerpo, null, hora)).isEqualTo(Resultado.NO_AUTENTICO);
        assertThat(avisar(cuerpo, Instant.now().minusSeconds(320))).isEqualTo(Resultado.NO_AUTENTICO);
        assertThat(avisar(cuerpo, Instant.now().plusSeconds(320))).isEqualTo(Resultado.NO_AUTENTICO);

        assertThat(preguntas.get()).isZero();
        assertThat(saldo()).isZero();
        assertThat(avisar(cuerpo, Instant.now().minusSeconds(290)))
                .as("dentro de la ventana")
                .isEqualTo(Resultado.RECIBIDO);
    }

    @Test
    @DisplayName("rechaza todo si no hay secreto o no hay quien lea el aviso, y no arranca con un secreto corto")
    void cerradoPorOmision() {
        String cuerpo = cuerpo(UUID.randomUUID());
        String hora = String.valueOf(Instant.now().getEpochSecond());
        String firma = VerificadorDeFirmaWebhook.firmar(hora, cuerpo, SECRETO);

        assertThat(con("", new LectorDeAvisoSimulado()).recibir(PASARELA, cuerpo, firma, hora))
                .isEqualTo(Resultado.NO_AUTENTICO);
        assertThat(con(SECRETO, null).recibir(PASARELA, cuerpo, firma, hora)).isEqualTo(Resultado.NO_AUTENTICO);
        assertThatThrownBy(() -> con("corto", null)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("concurrencia: tres avisos a la vez y el trabajo de las vencidas dejan un solo abono")
    void todoALaVez() throws Exception {
        UUID orden = vencida("60.00", Duration.ofHours(2));
        cobrada(orden, "60.00", ahora().minusHours(1));
        var pool = Executors.newFixedThreadPool(4);
        try {
            List<Future<?>> tareas = new ArrayList<>();
            tareas.add(pool.submit(() -> consulta().consultar(sistema, 10)));
            for (int i = 0; i < 3; i++) {
                tareas.add(pool.submit(() -> assertThat(avisar(cuerpo(orden))).isEqualTo(Resultado.RECIBIDO)));
            }
            for (var t : tareas) {
                t.get();
            }
        } finally {
            pool.shutdownNow();
        }
        assertThat(saldo()).isEqualTo(60);
        assertThat(contar("SELECT count(*) FROM nucleo_financiero.transaccion_billetera WHERE origen_id = ?", orden))
                .isEqualTo(1);
    }
}
