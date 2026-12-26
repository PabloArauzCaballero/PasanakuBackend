package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * CU-14 · una solicitud de reverso que no se va a autorizar se rechaza y libera la transaccion (R-BIL-27, R-BIL-46). Por HTTP,
 * con el rol REAL del servicio; {@code publicidad} es un doble declarado por HTTP (regla 65).
 */
@org.springframework.test.context.TestPropertySource(properties = "aportaya.reversos.pago-con-qr.habilitado=true")
class CU14RechazarReversoTest extends BaseDeNegocioPorQr {

    private static final String MOTIVO = "Se cobro dos veces la misma venta en el mostrador del local.";
    private static final String RECHAZO = "Quien la pidio ahora trabaja en ese negocio: la pide otra persona.";

    private Http operador(UUID quien, MockHttpServletRequestBuilder operacion, String cuerpo, String permiso) {
        try {
            var r = mvc.perform(operacion
                            .contentType("application/json")
                            .content(cuerpo)
                            .header("Idempotency-Key", UUID.randomUUID().toString())
                            .with(Sesiones.enSesion(quien, UUID.randomUUID(), "BACKOFFICE", permiso)))
                    .andReturn()
                    .getResponse();
            return new Http(r.getStatus(), r.getContentAsString(java.nio.charset.StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private Http pide(UUID quien, UUID transaccion) {
        return operador(
                quien,
                post("/billetera/reversos"),
                "{\"transaccionOriginalId\":\"%s\",\"tipo\":\"ERROR_OPERATIVO\",\"motivo\":\"%s\"}"
                        .formatted(transaccion, MOTIVO),
                "REVERSO_AUTORIZAR");
    }

    private Http autoriza(UUID quien, UUID solicitud) {
        return operador(quien, post("/billetera/reversos/{id}/autorizacion", solicitud), "", "REVERSO_AUTORIZAR");
    }

    private void ajenoAlNegocio(UUID quien) {
        otros.contesta("/socios/interno/" + negocio + "/representantes/" + quien, 404, "{\"codigo\":\"AP-VAL-05\"}");
    }

    private static UUID solicitudDe(Http r) {
        assertThat(r.estado()).as(r.crudo()).isEqualTo(201);
        return UUID.fromString(r.json().path("solicitudId").asText());
    }

    private UUID pagoAlNegocio() {
        var pagado = pagar(persona, billetera, qr("80.00"), "80.00", UUID.randomUUID());
        return UUID.fromString(pagado.json().path("transaccionId").asText());
    }

    private Http rechaza(UUID quien, UUID solicitud, String motivo) {
        return operador(
                quien,
                post("/billetera/reversos/{id}/rechazo", solicitud),
                "{\"motivo\":\"%s\"}".formatted(motivo),
                "REVERSO_AUTORIZAR");
    }

    private String estadoDe(UUID solicitud) {
        return dslFixtura
                .fetchValue("SELECT estado FROM nucleo_financiero.solicitud_reverso WHERE id = ?", solicitud)
                .toString();
    }

    private UUID ajena() {
        UUID quien = fixtura.usuario();
        ajenoAlNegocio(quien);
        return quien;
    }

    /** Cerrada, la transaccion queda libre: otra persona pide el reverso y una mas lo autoriza. */
    private void sePideDeNuevoYSeEjecuta(UUID pago) {
        assertThat(saldos(billetera)).isEqualTo("920.00/0.00");
        UUID nueva = solicitudDe(pide(ajena(), pago));
        assertThat(autoriza(ajena(), nueva).estado()).isEqualTo(201);
        assertThat(saldos(billetera)).isEqualTo("1000.00/0.00");
    }

    @Test
    @DisplayName(
            "Dada una solicitud de reverso cuyo solicitante pasó a tener parte en la transacción · Cuando otra persona sin parte la autoriza · Entonces se rechaza con AP-CU14-10, la solicitud queda CADUCADA sin mover saldo y el reverso se puede pedir de nuevo y ejecutar")
    void caducaSola() {
        UUID pago = pagoAlNegocio();
        UUID entraAlNegocio = ajena();
        UUID solicitud = solicitudDe(pide(entraAlNegocio, pago));
        UUID tercera = ajena();
        // No se sabe si quien la pidio tiene parte: no caduca nada, se reintenta.
        otros.contesta("/socios/interno/" + negocio + "/representantes/" + entraAlNegocio, 500, "{}");
        assertThat(autoriza(tercera, solicitud).codigo()).isEqualTo("AP-CU14-09");
        assertThat(estadoDe(solicitud)).isEqualTo("SOLICITADA");

        representa(negocio, entraAlNegocio, "ATENCION", "ACTIVO");
        // Alguien con parte no la hace caducar.
        assertThat(autoriza(cajero, solicitud).codigo()).isEqualTo("AP-CU14-08");
        assertThat(estadoDe(solicitud)).isEqualTo("SOLICITADA");

        assertThat(autoriza(tercera, solicitud).codigo()).isEqualTo("AP-CU14-10");
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM nucleo_financiero.solicitud_reverso
                         WHERE id = ? AND estado = 'CADUCADA' AND rechazada_por IS NULL AND autorizada_por IS NULL
                           AND motivo_rechazo IS NOT NULL AND resuelta_en IS NOT NULL""",
                        solicitud))
                .isEqualTo(1);
        assertThat(autoriza(tercera, solicitud).codigo()).isEqualTo("AP-CU14-05");
        sePideDeNuevoYSeEjecuta(pago);
    }

    @Test
    @DisplayName("rechaza · una solicitud de antes, pedida por el titular, caduca al querer autorizarla (R-BIL-46)")
    void solicitudDeAntes() {
        UUID pago = pagoAlNegocio();
        UUID solicitud = deAntes(pago, persona);
        ajenoAlNegocio(persona);

        assertThat(autoriza(ajena(), solicitud).codigo()).isEqualTo("AP-CU14-10");

        assertThat(estadoDe(solicitud)).isEqualTo("CADUCADA");
        sePideDeNuevoYSeEjecuta(pago);
    }

    /** Una solicitud escrita antes de la regla: sin pasar por los disparadores. */
    private UUID deAntes(UUID pago, UUID quien) {
        UUID solicitud = UUID.randomUUID();
        dslFixtura.transaction(c -> {
            var tx = org.jooq.impl.DSL.using(c);
            tx.execute("SET LOCAL session_replication_role = replica");
            tx.execute(
                    """
                    INSERT INTO nucleo_financiero.solicitud_reverso
                        (id, transaccion_original_id, solicitada_por, clave_idempotencia, tipo, motivo, estado)
                    VALUES (?, ?, ?, ?, 'ERROR_OPERATIVO', ?, 'SOLICITADA')""",
                    solicitud,
                    pago,
                    quien,
                    "de-antes-" + solicitud,
                    MOTIVO);
        });
        return solicitud;
    }

    @Test
    @DisplayName(
            "Dada una solicitud de reverso pendiente · Cuando quien la pidió, u otra persona sin parte, la rechaza explicando por qué · Entonces queda RECHAZADA con quién y por qué, no se mueve saldo y el reverso se puede pedir de nuevo")
    void seRechazaYSePideDeNuevo() {
        UUID pago = pagoAlNegocio();
        UUID quienPidio = ajena();
        UUID propia = solicitudDe(pide(quienPidio, pago));
        representa(negocio, quienPidio, "ATENCION", "ACTIVO");
        // Retirar la propia se puede siempre, aun con parte.
        assertThat(rechaza(quienPidio, propia, RECHAZO).estado()).isEqualTo(200);

        UUID solicitud = solicitudDe(pide(ajena(), pago));
        UUID otra = ajena();
        assertThat(rechaza(otra, solicitud, RECHAZO).estado()).isEqualTo(200);
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM nucleo_financiero.solicitud_reverso
                         WHERE id = ? AND estado = 'RECHAZADA' AND rechazada_por = ? AND motivo_rechazo = ?
                           AND resuelta_en IS NOT NULL AND autorizada_por IS NULL""",
                        solicitud,
                        otra,
                        RECHAZO))
                .isEqualTo(1);
        // Repetirlo no cambia nada; una tercera persona, o autorizar lo rechazado, llegan tarde.
        assertThat(rechaza(otra, solicitud, RECHAZO).estado()).isEqualTo(200);
        assertThat(rechaza(ajena(), solicitud, RECHAZO).codigo()).isEqualTo("AP-CU14-05");
        assertThat(autoriza(ajena(), solicitud).codigo()).isEqualTo("AP-CU14-05");
        sePideDeNuevoYSeEjecuta(pago);
    }

    @RepeatedTest(value = 3, name = "concurrencia: rechazar y autorizar a la vez, gana uno solo ({currentRepetition})")
    void rechazarYAutorizarALaVez() throws Exception {
        UUID pago = pagoAlNegocio();
        UUID solicitud = solicitudDe(pide(ajena(), pago));
        UUID a = ajena();
        UUID b = ajena();
        CountDownLatch largada = new CountDownLatch(1);
        ExecutorService hilos = Executors.newFixedThreadPool(2);
        try {
            Future<Http> autorizacion = hilos.submit(() -> {
                largada.await();
                return autoriza(a, solicitud);
            });
            Future<Http> rechazo = hilos.submit(() -> {
                largada.await();
                return rechaza(b, solicitud, RECHAZO);
            });
            largada.countDown();
            boolean autorizo = autorizacion.get().estado() == 201;
            boolean rechazo200 = rechazo.get().estado() == 200;

            assertThat(autorizo).isNotEqualTo(rechazo200);
            assertThat(autorizo ? rechazo.get().codigo() : autorizacion.get().codigo())
                    .isEqualTo("AP-CU14-05");
            assertThat(estadoDe(solicitud)).isEqualTo(autorizo ? "EJECUTADA" : "RECHAZADA");
            assertThat(saldos(billetera)).isEqualTo(autorizo ? "1000.00/0.00" : "920.00/0.00");
        } finally {
            hilos.shutdownNow();
        }
    }

    @Test
    @DisplayName(
            "Dada una solicitud de reverso pendiente · Cuando la rechaza quien tiene parte en la transacción · Entonces se rechaza con AP-CU14-08 y la solicitud sigue pendiente")
    void quienTieneParteNoRechaza() {
        UUID pago = pagoAlNegocio();
        UUID solicitud = solicitudDe(pide(ajena(), pago));
        ajenoAlNegocio(persona);

        assertThat(rechaza(persona, solicitud, RECHAZO).codigo()).isEqualTo("AP-CU14-08");
        assertThat(rechaza(cajero, solicitud, RECHAZO).codigo()).isEqualTo("AP-CU14-08");
        assertThat(rechazaLaBase(
                        """
                        UPDATE nucleo_financiero.solicitud_reverso
                           SET estado = 'RECHAZADA', rechazada_por = '%s', motivo_rechazo = '%s', resuelta_en = now()
                         WHERE id = '%s'"""
                                .formatted(persona, RECHAZO, solicitud)))
                .contains("R-BIL-46");
        assertThat(estadoDe(solicitud)).isEqualTo("SOLICITADA");
    }

    @Test
    @DisplayName("rechaza · sin motivo suficiente, sin sesion de permiso o una que no existe: nada cambia")
    void entradasInvalidas() {
        UUID solicitud = solicitudDe(pide(ajena(), pagoAlNegocio()));
        UUID quien = ajena();

        assertThat(rechaza(quien, solicitud, "no va").estado()).isEqualTo(400);
        assertThat(operador(
                                quien,
                                post("/billetera/reversos/{id}/rechazo", solicitud),
                                "{\"motivo\":\"%s\"}".formatted(RECHAZO),
                                "AUDITORIA_LEER")
                        .estado())
                .isEqualTo(403);
        assertThat(rechaza(quien, UUID.randomUUID(), RECHAZO).codigo()).isEqualTo("AP-CU14-05");
        assertThat(estadoDe(solicitud)).isEqualTo("SOLICITADA");
    }

    @Test
    @DisplayName("rls · solo nucleo pregunta en la base si alguien tiene una billetera en una transaccion")
    void laPreguntaEsSoloDeNucleo() {
        for (String[] caso : new String[][] {{"svc_nucleo_financiero", "true"}, {"svc_publicidad", "false"}}) {
            assertThat(dslFixtura.fetchValue(
                            "SELECT has_function_privilege(?, 'nucleo_financiero.fn_bil_tiene_billetera_en(uuid, uuid)', 'EXECUTE')",
                            caso[0]))
                    .as(caso[0])
                    .isEqualTo(Boolean.valueOf(caso[1]));
        }
    }
}
