package bo.aportaya.tarifas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.tarifas.aplicacion.CU33DevolverComision.EntradaDevolucion;
import bo.aportaya.tarifas.aplicacion.CU33DevolverComision.SalidaDevolucion;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * REV1-R2-01 · CU-33 con el ROL REAL de la base ({@code svc_tarifas}) y el rol de negocio que de verdad autoriza
 * reversos: en las semillas el unico rol con {@code REVERSO_AUTORIZAR} es {@code RESPONSABLE_RIESGOS}
 * (10-roles-y-permisos.sql). {@code factura_electronica} tiene RLS que solo deja ver a BACKOFFICE, CUMPLIMIENTO,
 * AUDITOR o al sistema: con ese rol la factura quedaba invisible y CU-33 devolvia la plata SIN nota de credito, sin
 * error. La plata y el papel van atados (R-TAR-10): o salen los dos, o no sale ninguno.
 */
class CU33RolRealTest extends BaseDeTarifas {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private String corto() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    private UUID devengoCobrado(boolean facturado) {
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
        UUID devengo = facturacion.devengoCobrado(concepto, tarifario, usuario, "18.00", "2026-08");
        if (facturado) {
            facturacion.factura(devengo, usuario, facturacion.datosDeFacturacion(usuario), "18.00", "VALIDADA", null);
        }
        return devengo;
    }

    private ContextoSesion responsableDeRiesgos() {
        return ContextoSesion.de(
                fixtura.usuario(),
                "RESPONSABLE_RIESGOS",
                new Traza(UUID.randomUUID().toString()));
    }

    private SalidaDevolucion devolverComoServicio(UUID devengo, ContextoSesion quien) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_tarifas");
            return devolucionCU.devolver(
                    new EntradaDevolucion(
                            devengo,
                            "RECLAMO_PROCEDENTE",
                            "Reclamo procedente",
                            Dinero.de("18.00", Moneda.BOB),
                            "ABONO_BILLETERA",
                            Optional.empty(),
                            quien.usuarioId(),
                            "devol-rol-" + corto()),
                    quien);
        });
    }

    private int devoluciones(UUID devengo) {
        return contar("SELECT count(*)::int FROM tarifas.devolucion_comision WHERE devengo_id = ?", devengo);
    }

    private int notas(UUID devengo) {
        return contar(
                """
                SELECT count(*)::int FROM tarifas.nota_credito_debito n
                  JOIN tarifas.devolucion_comision d ON d.id = n.devolucion_comision_id
                 WHERE d.devengo_id = ?
                """,
                devengo);
    }

    @Test
    @DisplayName("rls: con svc_tarifas y RESPONSABLE_RIESGOS la devolucion de una comision facturada emite su nota de"
            + " credito en la misma transaccion (REV1-R2-01, R-TAR-10)")
    void devolverFacturadaConElRolReal() {
        UUID devengo = devengoCobrado(true);

        var salida = devolverComoServicio(devengo, responsableDeRiesgos());

        System.out.printf(
                "REV1-R2-01 facturado: notaCreditoId=%s devoluciones=%d notas=%d%n",
                salida.notaCreditoId(), devoluciones(devengo), notas(devengo));
        assertThat(salida.notaCreditoId()).isNotNull();
        assertThat(salida.cuf()).isNotBlank();
        assertThat(devoluciones(devengo)).isEqualTo(1);
        assertThat(notas(devengo)).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza devolver una comision sin factura (AP-CU33-03): nunca sale la plata sin el papel, y no se"
            + " escribe nada (REV1-R2-01)")
    void rechazaSinFactura() {
        UUID devengo = devengoCobrado(false);

        assertThatThrownBy(() -> devolverComoServicio(devengo, responsableDeRiesgos()))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(
                        e -> assertThat(((ErrorDeNegocio) e).codigo().valor()).isEqualTo("AP-CU33-03"));
        assertThat(devoluciones(devengo)).isZero();
        assertThat(notas(devengo)).isZero();
    }
}
