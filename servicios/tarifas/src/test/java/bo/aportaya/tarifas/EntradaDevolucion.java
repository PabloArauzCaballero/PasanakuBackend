package bo.aportaya.tarifas;

import bo.aportaya.plataforma.dominio.Dinero;
import java.util.Optional;
import java.util.UUID;

/**
 * El pedido de devolucion de una comision tal como lo escriben las pruebas de CU-33: motivo, importe, forma y clave.
 * {@code autorizadaPor} se conserva por compatibilidad de lectura y se IGNORA: desde el contrato 3.0.0 (cuatro ojos,
 * P-13) quien solicita es el actor del token y quien autoriza es OTRA persona en otra peticion
 * ({@link BaseDeTarifas#devolverEnDosPasos}).
 */
record EntradaDevolucion(
        UUID devengoId,
        String motivo,
        String detalle,
        Dinero monto,
        String forma,
        Optional<UUID> reclamoId,
        UUID autorizadaPor,
        String claveIdempotencia) {}
