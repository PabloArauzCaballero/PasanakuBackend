package bo.aportaya.tarifas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.tarifas.aplicacion.CU33DevolverComision.EntradaSolicitud;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-33 · cuatro ojos reales (P-13, R-TAR-22): la devolucion de una comision son DOS actos de DOS personas, cada una con
 * su propio token. Correcto, limite e invalido, contra PostgreSQL real.
 */
class CU33CuatroOjosTest extends BaseDeTarifas {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private Dinero bob(String monto) {
        return Dinero.de(monto, Moneda.BOB);
    }

    private String corto() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    private UUID devengoCobrado(String monto) {
        UUID tarifario = fixtura.tarifarioVigente("TAR-" + corto());
        UUID hecho = fixtura.hechoGenerador("ENTREGA-" + corto());
        UUID redondeo = fixtura.politicaDeRedondeo("CENT-" + corto(), "0.01", "BANCARIO");
        UUID concepto = fixtura.conceptoPorcentual(
                tarifario,
                hecho,
                redondeo,
                facturacion.cuentaDeIngreso(),
                "COM-SERV",
                "0.0030",
                null,
                null,
                false,
                false);
        fixtura.activar(tarifario);
        UUID usuario = fixtura.usuario();
        UUID devengo = facturacion.devengoCobrado(concepto, tarifario, usuario, monto, "2026-08");
        facturacion.factura(devengo, usuario, facturacion.datosDeFacturacion(usuario), monto, "VALIDADA", null);
        return devengo;
    }

    private UUID solicitar(UUID devengo, String monto, ContextoSesion quien) {
        return transaccion
                .execute(t -> devolucionCU.solicitar(
                        new EntradaSolicitud(
                                devengo,
                                "RECLAMO_PROCEDENTE",
                                "Reclamo procedente",
                                bob(monto),
                                "ABONO_BILLETERA",
                                Optional.empty(),
                                "devol-" + UUID.randomUUID()),
                        quien))
                .devolucionId();
    }

    private String estado(UUID devolucion) {
        return String.valueOf(
                dslFixtura.fetchValue("SELECT estado FROM tarifas.devolucion_comision WHERE id = ?", devolucion));
    }

    private int notas(UUID devolucion) {
        return contar(
                "SELECT count(*)::int FROM tarifas.nota_credito_debito WHERE devolucion_comision_id = ?", devolucion);
    }

    private int eventos(UUID devolucion) {
        return contar(
                """
                SELECT count(*)::int FROM tarifas.evento_dominio WHERE tipo = 'tarifas.comision_devuelta' AND agregado_id = ?
                """,
                devolucion);
    }

    @Test
    @DisplayName(
            "Dado un devengo cobrado por Bs 18 · Cuando una persona solicita devolver Bs 18 · Entonces la devolución queda SOLICITADA sin nota de crédito ni evento")
    void solicitarNoEjecuta() {
        UUID devengo = devengoCobrado("18.00");
        ContextoSesion solicita = contextoDe(fixtura.usuario());

        UUID devolucion = solicitar(devengo, "18.00", solicita);

        assertThat(estado(devolucion)).isEqualTo("SOLICITADA");
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM tarifas.devolucion_comision WHERE id = ? AND solicitada_por = ? AND autorizada_por IS NULL AND ejecutada_en IS NULL
                        """,
                        devolucion,
                        solicita.usuarioId()))
                .isEqualTo(1);
        assertThat(notas(devolucion)).isZero();
        assertThat(eventos(devolucion)).isZero();
    }

    @Test
    @DisplayName("rechaza: quien solicito no la autoriza (AP-CU33-04): sigue SOLICITADA y no sale nota ni evento")
    void rechazaLaMismaPersona() {
        UUID devengo = devengoCobrado("18.00");
        ContextoSesion solicita = contextoDe(fixtura.usuario());
        UUID devolucion = solicitar(devengo, "18.00", solicita);

        assertThatThrownBy(() -> transaccion.execute(t -> devolucionCU.autorizar(devolucion, solicita)))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(
                        e -> assertThat(((ErrorDeNegocio) e).codigo().valor()).isEqualTo("AP-CU33-04"));

        assertThat(estado(devolucion)).isEqualTo("SOLICITADA");
        assertThat(notas(devolucion)).isZero();
        assertThat(eventos(devolucion)).isZero();
    }

    @Test
    @DisplayName(
            "Dado un devengo cobrado a una persona · Cuando esa persona pide o autoriza su devolución · Entonces se rechaza con AP-CU33-06 y no sale plata ni nota de crédito")
    void quienPagoNoDecide() {
        UUID devengo = devengoCobrado("18.00");
        UUID pago = (UUID)
                dslFixtura.fetchValue("SELECT usuario_obligado_id FROM tarifas.devengo_comision WHERE id = ?", devengo);

        rechazaPorSuya(() -> solicitar(devengo, "18.00", contextoDe(pago)));
        assertThat(contar("SELECT count(*)::int FROM tarifas.devolucion_comision WHERE devengo_id = ?", devengo))
                .isZero();

        UUID devolucion = solicitar(devengo, "18.00", contextoDe(fixtura.usuario()));
        rechazaPorSuya(() -> transaccion.execute(t -> devolucionCU.autorizar(devolucion, contextoDe(pago))));
        assertThat(estado(devolucion)).isEqualTo("SOLICITADA");
        assertThat(notas(devolucion)).isZero();
        assertThat(eventos(devolucion)).isZero();

        // La base tambien, sea quien sea el que escribe.
        assertThat(rechazaLaBase("UPDATE tarifas.devolucion_comision SET autorizada_por = '%s' WHERE id = '%s'"
                        .formatted(pago, devolucion)))
                .contains("R-TAR-24");
        assertThat(rechazaLaBase("UPDATE tarifas.devolucion_comision SET solicitada_por = '%s' WHERE id = '%s'"
                        .formatted(pago, devolucion)))
                .contains("R-TAR-24");
    }

    private void rechazaPorSuya(org.assertj.core.api.ThrowableAssert.ThrowingCallable acto) {
        assertThatThrownBy(acto).isInstanceOf(ErrorDeNegocio.class).satisfies(e -> assertThat(
                        ((ErrorDeNegocio) e).codigo().valor())
                .isEqualTo("AP-CU33-06"));
    }

    @Test
    @DisplayName(
            "Dado una devolución SOLICITADA · Cuando otra persona la autoriza · Entonces queda EJECUTADA con una nota de crédito y un evento y con dos personas distintas")
    void otraPersonaAutoriza() {
        UUID devengo = devengoCobrado("18.00");
        ContextoSesion solicita = contextoDe(fixtura.usuario());
        ContextoSesion autoriza = contextoDe(fixtura.usuario());
        UUID devolucion = solicitar(devengo, "18.00", solicita);

        var salida = transaccion.execute(t -> devolucionCU.autorizar(devolucion, autoriza));

        assertThat(salida.devolucionId()).isEqualTo(devolucion);
        assertThat(salida.notaCreditoId()).isNotNull();
        assertThat(salida.devolucionTotal()).isTrue();
        assertThat(estado(devolucion)).isEqualTo("EJECUTADA");
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM tarifas.devolucion_comision WHERE id = ? AND solicitada_por = ? AND autorizada_por = ? AND solicitada_por <> autorizada_por
                        """,
                        devolucion,
                        solicita.usuarioId(),
                        autoriza.usuarioId()))
                .isEqualTo(1);
        assertThat(notas(devolucion)).isEqualTo(1);
        assertThat(eventos(devolucion)).isEqualTo(1);
        // s6 · regla 91.1.2: el importe viaja con su moneda (el mayor la contrasta con la del devengo).
        assertThat(dsl.fetchValue(
                        """
                        SELECT payload->>'moneda' FROM tarifas.evento_dominio
                         WHERE tipo = 'tarifas.comision_devuelta' AND agregado_id = ?
                        """,
                        devolucion))
                .isEqualTo("BOB");
    }

    @Test
    @DisplayName(
            "reintento: autorizar dos veces (aun otra persona) devuelve lo mismo y no emite otra nota ni otro evento")
    void autorizarDosVeces() {
        UUID devengo = devengoCobrado("18.00");
        ContextoSesion solicita = contextoDe(fixtura.usuario());
        ContextoSesion autoriza = contextoDe(fixtura.usuario());
        UUID devolucion = solicitar(devengo, "18.00", solicita);

        var primera = transaccion.execute(t -> devolucionCU.autorizar(devolucion, autoriza));
        var segunda = transaccion.execute(t -> devolucionCU.autorizar(devolucion, autoriza));
        var tercera = transaccion.execute(t -> devolucionCU.autorizar(devolucion, contextoDe(fixtura.usuario())));

        assertThat(segunda.notaCreditoId()).isEqualTo(primera.notaCreditoId());
        assertThat(tercera.notaCreditoId()).isEqualTo(primera.notaCreditoId());
        assertThat(segunda.cuf()).isEqualTo(primera.cuf());
        assertThat(notas(devolucion)).isEqualTo(1);
        assertThat(eventos(devolucion)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado dos devoluciones SOLICITADAS que juntas superan lo cobrado · Cuando se autoriza la segunda después de la primera · Entonces la segunda se rechaza (R-TAR-11) y sigue SOLICITADA")
    void elTopeSeVuelveAComprobarAlAutorizar() {
        UUID devengo = devengoCobrado("18.00");
        ContextoSesion solicita = contextoDe(fixtura.usuario());
        ContextoSesion autoriza = contextoDe(fixtura.usuario());
        UUID primera = solicitar(devengo, "18.00", solicita);
        UUID segunda = solicitar(devengo, "10.00", solicita);

        transaccion.execute(t -> devolucionCU.autorizar(primera, autoriza));

        assertThatThrownBy(() -> transaccion.execute(t -> devolucionCU.autorizar(segunda, autoriza)))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(
                        e -> assertThat(((ErrorDeNegocio) e).codigo().valor()).isEqualTo("AP-CU33-01"));
        assertThat(estado(segunda)).isEqualTo("SOLICITADA");
        assertThat(notas(segunda)).isZero();
    }

    @Test
    @DisplayName("rechaza: autorizar una devolucion que no existe es AP-CU33-05 y no escribe nada")
    void rechazaLaInexistente() {
        ContextoSesion autoriza = contextoDe(fixtura.usuario());

        assertThatThrownBy(() -> transaccion.execute(t -> devolucionCU.autorizar(UUID.randomUUID(), autoriza)))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(
                        e -> assertThat(((ErrorDeNegocio) e).codigo().valor()).isEqualTo("AP-CU33-05"));
    }

    @Test
    @DisplayName("rechaza (la base, R-TAR-22): ni escribiendo salteando el caso de uso se autoriza la misma persona")
    void rechazaLaBaseLaMismaPersona() {
        UUID devengo = devengoCobrado("18.00");
        ContextoSesion solicita = contextoDe(fixtura.usuario());
        UUID devolucion = solicitar(devengo, "18.00", solicita);

        assertThat(rechazaLaBase(
                        "UPDATE tarifas.devolucion_comision SET autorizada_por = solicitada_por WHERE id = '%s'"
                                .formatted(devolucion)))
                .contains("ck_devolucion_comision_cuatro_ojos");
        assertThat(rechazaLaBase(
                        "UPDATE tarifas.devolucion_comision SET estado = 'EJECUTADA', ejecutada_en = now() WHERE id = '%s'"
                                .formatted(devolucion)))
                .contains("ck_devolucion_comision_autorizante");
    }
}
