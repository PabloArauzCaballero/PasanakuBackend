package bo.aportaya.publicidad.aplicacion;

import bo.aportaya.publicidad.infraestructura.CompraAAliadoRepositorio;
import bo.aportaya.publicidad.infraestructura.CompraAAliadoRepositorio.Compra;
import java.time.OffsetDateTime;
import org.jooq.DSLContext;

/** Las claves de idempotencia de confirmar y cancelar: una clave es de UNA compra y de UNA operacion (AP-CU139-08). */
final class OperacionesDeCompra {

    private final CompraAAliadoRepositorio compras;

    OperacionesDeCompra(CompraAAliadoRepositorio compras) {
        this.compras = compras;
    }

    /** La clave no puede ser de otra operacion. No la registra: un codigo mal escrito se corrige con la misma clave. */
    void exigirLibre(DSLContext dsl, Compra c, String tipo, String clave) {
        compras.operacion(dsl, clave)
                .filter(previa ->
                        !previa.compraId().equals(c.id()) || !previa.tipo().equals(tipo))
                .ifPresent(ajena -> {
                    throw CU139ComprarAAliado.otraOperacion();
                });
    }

    void registrar(DSLContext dsl, Compra c, String tipo, String clave, OffsetDateTime ahora) {
        if (!compras.registrarOperacion(dsl, c.id(), tipo, clave, ahora)) {
            exigirLibre(dsl, c, tipo, clave);
        }
    }
}
