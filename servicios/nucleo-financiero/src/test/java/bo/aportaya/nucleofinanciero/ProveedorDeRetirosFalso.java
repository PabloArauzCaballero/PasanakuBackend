package bo.aportaya.nucleofinanciero;

import bo.aportaya.nucleofinanciero.dominio.DiscrepanciaDelProveedor;
import bo.aportaya.nucleofinanciero.dominio.puertos.ProveedorDeRetiros;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** El proveedor: una operacion por referencia, y fallos que se arman de a uno. */
final class ProveedorDeRetirosFalso implements ProveedorDeRetiros {
    final Map<UUID, Respuesta> operaciones = new HashMap<>();
    int envios;
    int consultas;
    boolean caido;
    /** Hay proveedor contratado: lo que decide si se acepta un retiro nuevo. */
    boolean contratado = true;
    /** El proximo envio se liquida pero la respuesta se pierde. */
    boolean liquidaYPierde;
    /** El proximo envio no llega al proveedor. */
    boolean pierdeAntes;

    DiscrepanciaDelProveedor hostil;

    @Override
    public boolean habilitado() {
        return contratado;
    }

    @Override
    public synchronized void pedir(Salida salida) {
        envios++;
        if (caido || pierdeAntes) {
            pierdeAntes = false;
            throw new ErrorDeNegocio(bo.aportaya.plataforma.dominio.CodigoError.de(10, 5), "sin respuesta");
        }
        operaciones.computeIfAbsent(
                salida.clave(),
                clave -> confirmacion(clave, salida.importe(), liquidaYPierde ? "CONFIRMADO" : "PENDIENTE"));
        if (liquidaYPierde) {
            liquidaYPierde = false;
            throw new ErrorDeNegocio(bo.aportaya.plataforma.dominio.CodigoError.de(10, 5), "sin respuesta");
        }
    }

    @Override
    public synchronized Optional<Respuesta> consultar(UUID referencia) {
        consultas++;
        if (hostil != null) {
            throw hostil;
        }
        if (caido) {
            throw new ErrorDeNegocio(bo.aportaya.plataforma.dominio.CodigoError.de(10, 5), "sin respuesta");
        }
        return Optional.ofNullable(operaciones.get(referencia));
    }

    synchronized void resuelve(UUID referencia, String estado) {
        var anterior = operaciones.get(referencia);
        operaciones.put(
                referencia, confirmacion(referencia, anterior.importe(), estado, UUID.fromString(anterior.referenciaDelBanco())));
    }

    synchronized void dice(UUID referencia, String monto, String estado) {
        operaciones.put(referencia, confirmacion(referencia, Dinero.de(monto, Moneda.BOB), estado, UUID.randomUUID()));
    }

    private static Respuesta confirmacion(UUID ref, Dinero monto, String estado) {
        return confirmacion(ref, monto, estado, UUID.randomUUID());
    }

    private static Respuesta confirmacion(UUID ref, Dinero monto, String estado, UUID transaccion) {
        return switch (estado) {
            case "CONFIRMADO" ->
                new Respuesta(
                        ref,
                        transaccion.toString(),
                        monto,
                        Estado.PAGADA,
                        Optional.empty(),
                        Optional.of(OffsetDateTime.now(ZoneOffset.UTC)));
            case "RECHAZADO" ->
                new Respuesta(
                        ref,
                        transaccion.toString(),
                        monto,
                        Estado.RECHAZADA,
                        Optional.of(MotivoDeRechazo.SIN_EXPLICAR),
                        Optional.empty());
            default ->
                new Respuesta(
                        ref, transaccion.toString(), monto, Estado.EN_CURSO, Optional.empty(), Optional.empty());
        };
    }
}
