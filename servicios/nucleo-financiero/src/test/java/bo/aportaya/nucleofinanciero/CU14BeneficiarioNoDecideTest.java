package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import bo.aportaya.nucleofinanciero.aplicacion.CU17BloquearPorAutoridad.EntradaBloqueo;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * R-BIL-41 (condicion 105) · quien tiene una billetera en la operacion no la decide: ni el titular, ni un miembro del
 * negocio, ni un integrante del grupo. Por HTTP, con el rol REAL del servicio; {@code publicidad} y {@code grupos} son dobles
 * declarados por HTTP (regla 65) en sus tres niveles: es, no es, no contesta.
 */
class CU14BeneficiarioNoDecideTest extends BaseDeNegocioPorQr {

    private static final String MOTIVO = "Se cobro dos veces la misma venta en el mostrador del local.";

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

    private Http levanta(UUID quien, UUID bloqueo) {
        return operador(
                quien, post("/billetera/bloqueos/{id}/levantamiento", bloqueo), "", "BLOQUEO_AUTORIDAD_LEVANTAR");
    }

    private void ajenoAlNegocio(UUID quien) {
        otros.contesta("/socios/interno/" + negocio + "/representantes/" + quien, 404, "{}");
    }

    private void enElGrupo(UUID grupo, UUID quien, boolean pertenece) {
        otros.contesta(
                "/grupos/" + grupo + "/personas/" + quien + "/pertenencia",
                200,
                "{\"grupoId\":\"%s\",\"usuarioId\":\"%s\",\"pertenece\":%s}".formatted(grupo, quien, pertenece));
    }

    private static UUID solicitudDe(Http r) {
        assertThat(r.estado()).as(r.crudo()).isEqualTo(201);
        return UUID.fromString(r.json().path("solicitudId").asText());
    }

    private UUID pagoAlNegocio() {
        var pagado = pagar(persona, billetera, qr("80.00"), "80.00", UUID.randomUUID());
        return UUID.fromString(pagado.json().path("transaccionId").asText());
    }

    private int solicitudesDe(UUID transaccion) {
        return contar(
                "SELECT count(*)::int FROM nucleo_financiero.solicitud_reverso WHERE transaccion_original_id = ?",
                transaccion);
    }

    private void nadaSeMovio() {
        assertThat(saldos(billetera)).isEqualTo("920.00/0.00");
        assertThat(saldos(cuentaDelNegocio())).isEqualTo("80.00/0.00");
    }

    private UUID bloqueo(UUID cuenta, UUID registra) {
        return transaccion
                .execute(t -> bloqueoCU.ejecutar(
                        new EntradaBloqueo(
                                cuenta,
                                "JUZGADO",
                                "INMOVILIZACION",
                                "OF-" + UUID.randomUUID().toString().substring(0, 8),
                                Optional.of(Dinero.de("100.00", Moneda.BOB)),
                                "PARCIAL",
                                "https://oficios/sintetico.pdf",
                                "a".repeat(64)),
                        contextoDe(registra)))
                .bloqueoId();
    }

    private UUID grupo() {
        return (UUID) dslFixtura
                .fetchOne(
                        "SELECT grupo_id FROM aportes.obligacion_aporte WHERE id = ?",
                        obligaciones.obligacionDeAporte(fixtura.usuario()))
                .get(0);
    }

    private UUID billeteraDeGrupo(UUID grupo) {
        UUID id = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO nucleo_financiero.cuenta_billetera
                    (id, numero_cuenta, tipo, grupo_id, moneda, estado, nivel_debida_diligencia, saldo_disponible,
                     saldo_retenido, permite_saldo_negativo, fecha_apertura, version)
                VALUES (?, ?, 'GRUPO', ?, 'BOB', 'ACTIVA', 'ESTANDAR', 0, 0, false, now(), 0)""",
                id,
                "GRU-" + id.toString().substring(0, 12),
                grupo);
        return id;
    }

    /** Una transaccion cuadrada entre dos billeteras, por el libro (como {@code fixtura.acreditar}). */
    private UUID mover(UUID desde, UUID hacia, BigDecimal monto) {
        UUID transaccionId = UUID.randomUUID();
        dslFixtura.transaction(config -> {
            var tx = org.jooq.impl.DSL.using(config);
            tx.execute(
                    """
                    INSERT INTO nucleo_financiero.transaccion_billetera
                        (id, tipo, estado, moneda, monto_total, origen_tipo, origen_id, canal, clave_idempotencia,
                         hash_registro, ocurrida_en, registrada_en)
                    VALUES (?, 'APORTE_A_GRUPO', 'APLICADA', 'BOB', ?, 'AJUSTE', gen_random_uuid(), 'API', ?,
                            repeat('a', 64), now(), now())""",
                    transaccionId,
                    monto,
                    "mov-" + transaccionId);
            int orden = 1;
            for (var pata : List.of(Map.entry(desde, "DEBITO"), Map.entry(hacia, "CREDITO"))) {
                tx.execute(
                        """
                        INSERT INTO nucleo_financiero.movimiento_billetera
                            (id, transaccion_id, cuenta_billetera_id, orden, sentido, monto, saldo_disponible_posterior,
                             saldo_retenido_posterior, glosa, registrado_en)
                        VALUES (gen_random_uuid(), ?, ?, ?, ?, ?, 0, 0, 'Movimiento de prueba', now())""",
                        transaccionId,
                        pata.getKey(),
                        orden++,
                        pata.getValue(),
                        monto);
            }
        });
        return transaccionId;
    }

    @Test
    @DisplayName(
            "Dada una persona con una billetera en la transacción · Cuando pide su reverso · Entonces se rechaza con AP-CU14-07 y no queda solicitud")
    void elTitularNoPide() {
        UUID pago = pagoAlNegocio();
        ajenoAlNegocio(persona);

        var r = pide(persona, pago);

        assertThat(r.estado()).as(r.crudo()).isEqualTo(422);
        assertThat(r.codigo()).isEqualTo("AP-CU14-07");
        assertThat(solicitudesDe(pago)).isZero();
        nadaSeMovio();
    }

    @Test
    @DisplayName(
            "Dada una solicitud de reverso hecha por otra persona · Cuando la autoriza quien tiene una billetera en la transacción · Entonces se rechaza con AP-CU14-07 y no se mueve saldo")
    void elTitularNoAutoriza() {
        UUID pago = pagoAlNegocio();
        UUID otra = fixtura.usuario();
        UUID tercera = fixtura.usuario();
        ajenoAlNegocio(otra);
        ajenoAlNegocio(persona);
        ajenoAlNegocio(tercera);
        UUID solicitud = solicitudDe(pide(otra, pago));

        assertThat(autoriza(persona, solicitud).codigo()).isEqualTo("AP-CU14-07");
        nadaSeMovio();

        // Con dos personas ajenas sigue funcionando: la solicitud no quedo quemada.
        assertThat(autoriza(tercera, solicitud).estado()).isEqualTo(201);
        assertThat(saldos(billetera)).isEqualTo("1000.00/0.00");
        assertThat(saldos(cuentaDelNegocio())).isEqualTo("0.00/0.00");
    }

    @Test
    @DisplayName(
            "Dado un pago a un negocio · Cuando un miembro del negocio pide o autoriza su reverso · Entonces se rechaza con AP-CU14-07 y no se mueve saldo · Y si no se puede saber si es miembro se rechaza con AP-CU14-08")
    void elMiembroDelNegocioNoDecide() {
        UUID pago = pagoAlNegocio();
        assertThat(pide(cajero, pago).codigo()).isEqualTo("AP-CU14-07");
        assertThat(solicitudesDe(pago)).isZero();

        UUID otra = fixtura.usuario();
        otros.contesta("/socios/interno/" + negocio + "/representantes/" + otra, 500, "{}");
        assertThat(pide(otra, pago).codigo()).isEqualTo("AP-CU14-08");
        assertThat(solicitudesDe(pago)).isZero();

        ajenoAlNegocio(otra);
        UUID solicitud = solicitudDe(pide(otra, pago));
        assertThat(autoriza(cajero, solicitud).codigo()).isEqualTo("AP-CU14-07");

        // Quien pidio entro al negocio despues de pedir: tampoco se autoriza.
        UUID tercera = fixtura.usuario();
        ajenoAlNegocio(tercera);
        representa(negocio, otra, "ATENCION", "ACTIVO");
        assertThat(autoriza(tercera, solicitud).codigo()).isEqualTo("AP-CU14-07");
        nadaSeMovio();
    }

    @Test
    @DisplayName(
            "Dada una transacción que toca la billetera de un grupo · Cuando un integrante del grupo pide o autoriza su reverso · Entonces se rechaza con AP-CU14-07 · Y si no se puede saber si lo integra se rechaza con AP-CU14-08")
    void elIntegranteDelGrupoNoDecide() {
        UUID grupo = grupo();
        UUID aporte = mover(billetera, billeteraDeGrupo(grupo), new BigDecimal("50.00"));
        UUID integrante = fixtura.usuario();
        UUID ajena = fixtura.usuario();
        UUID otraAjena = fixtura.usuario();
        enElGrupo(grupo, integrante, true);

        assertThat(pide(integrante, aporte).codigo()).isEqualTo("AP-CU14-07");
        // El doble contesta 500 a lo que nadie le dijo: no se sabe.
        assertThat(pide(ajena, aporte).codigo()).isEqualTo("AP-CU14-08");
        assertThat(solicitudesDe(aporte)).isZero();

        enElGrupo(grupo, ajena, false);
        enElGrupo(grupo, otraAjena, false);
        UUID solicitud = solicitudDe(pide(ajena, aporte));
        assertThat(autoriza(integrante, solicitud).codigo()).isEqualTo("AP-CU14-07");
        assertThat(autoriza(otraAjena, solicitud).estado()).isEqualTo(201);
    }

    @Test
    @DisplayName("rechaza la base al titular como solicitante, como autorizador y al levantar su bloqueo (R-BIL-41)")
    void laBaseTambien() {
        UUID pago = pagoAlNegocio();
        assertThat(rechazaLaBase(
                        """
                        INSERT INTO nucleo_financiero.solicitud_reverso
                            (transaccion_original_id, solicitada_por, clave_idempotencia, tipo, motivo, estado)
                        VALUES ('%s', '%s', 'r-bil-41', 'ERROR_OPERATIVO', '%s', 'SOLICITADA')"""
                                .formatted(pago, persona, MOTIVO)))
                .contains("R-BIL-41");

        UUID otra = fixtura.usuario();
        ajenoAlNegocio(otra);
        solicitudDe(pide(otra, pago));
        assertThat(rechazaLaBase(
                        "UPDATE nucleo_financiero.solicitud_reverso SET autorizada_por = '%s' WHERE transaccion_original_id = '%s'"
                                .formatted(persona, pago)))
                .contains("R-BIL-41");
        assertThat(rechazaLaBase(
                        """
                        INSERT INTO nucleo_financiero.reverso_transaccion
                            (transaccion_original_id, autorizada_por, tipo, motivo, monto_reversado, estado)
                        VALUES ('%s', '%s', 'ERROR_OPERATIVO', '%s', 80.00, 'AUTORIZADO')"""
                                .formatted(pago, persona, MOTIVO)))
                .contains("R-BIL-41");
        UUID bloqueo = bloqueo(billetera, otra);
        assertThat(rechazaLaBase(
                        "UPDATE nucleo_financiero.bloqueo_saldo SET estado = 'LEVANTADO', levantada_por = '%s', levantado_en = now() WHERE id = '%s'"
                                .formatted(persona, bloqueo)))
                .contains("R-BIL-41");
    }

    @Test
    @DisplayName(
            "Dado un bloqueo vigente registrado por otra persona · Cuando el titular de la billetera intenta levantarlo · Entonces se rechaza con AP-CU17-07 y el saldo sigue retenido")
    void elTitularNoLevantaSuBloqueo() {
        UUID bloqueo = bloqueo(billetera, fixtura.usuario());

        assertThat(levanta(persona, bloqueo).codigo()).isEqualTo("AP-CU17-07");
        assertThat(saldos(billetera)).isEqualTo("900.00/100.00");

        assertThat(levanta(fixtura.usuario(), bloqueo).estado()).isEqualTo(200);
        assertThat(saldos(billetera)).isEqualTo("1000.00/0.00");
    }
}
