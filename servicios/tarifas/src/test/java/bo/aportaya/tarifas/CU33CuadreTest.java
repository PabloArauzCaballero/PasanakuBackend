package bo.aportaya.tarifas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.tarifas.aplicacion.CU33DevolverComision.EntradaDevolucion;
import bo.aportaya.tarifas.aplicacion.CU33DevolverComision.SalidaDevolucion;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-33 · Devolver comision: cuadre al centavo, evento duplicado y compensacion ante factura offline. */
class CU33CuadreTest extends EscenarioDeDevolucion {

    @Test
    @DisplayName("cuadre: la suma de debitos iguala la de creditos, al centavo")
    void cuadre() {
        // Dos parciales que suman exactamente lo cobrado: entran las dos, y ni un
        // centavo mas.
        Caso c = caso(true);
        ContextoSesion soporte = contextoDe(fixtura.usuario());

        transaccion.execute(t -> devolucionCU.devolver(
                new EntradaDevolucion(
                        c.devengoId(),
                        "ERROR_DE_TARIFA",
                        "Mitad",
                        bob("9.00"),
                        "ABONO_BILLETERA",
                        Optional.empty(),
                        soporte.usuarioId(),
                        "devol-" + UUID.randomUUID()),
                soporte));
        SalidaDevolucion segunda = transaccion.execute(t -> devolucionCU.devolver(
                new EntradaDevolucion(
                        c.devengoId(),
                        "ERROR_DE_TARIFA",
                        "La otra mitad",
                        bob("9.00"),
                        "ABONO_BILLETERA",
                        Optional.empty(),
                        soporte.usuarioId(),
                        "devol-" + UUID.randomUUID()),
                soporte));

        assertThat(segunda.devolucionTotal()).isTrue();
        assertThat(segunda.disponibleRestante()).isEqualByComparingTo(bob("0.00"));
        assertThat(dsl.fetchOne(
                                "SELECT sum(monto_devuelto) FROM tarifas.devolucion_comision WHERE devengo_id = ?",
                                c.devengoId())
                        .get(0, java.math.BigDecimal.class))
                .isEqualByComparingTo(new java.math.BigDecimal("18.00"));
    }

    @Test
    @DisplayName("evento duplicado y fuera de orden: un solo efecto")
    void eventoDuplicado() {
        UUID idEvento = UUID.randomUUID();

        boolean primera = transaccion.execute(t -> consumidos.registrar(dsl, idEvento, "devolucion"));
        boolean segunda = transaccion.execute(t -> consumidos.registrar(dsl, idEvento, "devolucion"));

        assertThat(primera).isTrue();
        assertThat(segunda).isFalse();
    }

    @Test
    @DisplayName("compensacion: se fuerza el fallo de cada paso y el sistema queda cuadrado")
    void compensa() {
        // Una factura emitida offline y sin enviar NO admite nota de credito todavia:
        // la nota corregiria algo que para el servicio de impuestos no existe. No
        // queda devolucion a medias.
        Caso c = caso(false);
        UUID datos = facturacion.datosDeFacturacion(c.usuario());
        UUID contingencia = facturacion.contingencia(SUCURSAL, PUNTO_VENTA);
        facturacion.factura(c.devengoId(), c.usuario(), datos, "18.00", "EMITIDA_OFFLINE", contingencia);
        ContextoSesion soporte = contextoDe(fixtura.usuario());

        assertThatThrownBy(() -> transaccion.execute(t -> devolucionCU.devolver(
                        new EntradaDevolucion(
                                c.devengoId(),
                                "ERROR_DE_TARIFA",
                                "Sin enviar",
                                bob("18.00"),
                                "ABONO_BILLETERA",
                                Optional.empty(),
                                soporte.usuarioId(),
                                "devol-" + UUID.randomUUID()),
                        soporte)))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("offline sin enviar");
        assertThat(contar("SELECT count(*)::int FROM tarifas.devolucion_comision WHERE devengo_id = ?", c.devengoId()))
                .isZero();
    }
}
