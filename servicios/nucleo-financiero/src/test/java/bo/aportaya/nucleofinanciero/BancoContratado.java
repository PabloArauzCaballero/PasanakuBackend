package bo.aportaya.nucleofinanciero;

import bo.aportaya.nucleofinanciero.dominio.puertos.ProveedorDeRetiros;
import bo.aportaya.plataforma.dominio.BancoPagador;
import java.util.Optional;
import java.util.UUID;

/** Un {@link BancoPagador} de ensayo, contratado para los retiros. */
public record BancoContratado(BancoPagador banco) implements ProveedorDeRetiros {

    @Override
    public boolean habilitado() {
        return true;
    }

    @Override
    public void pedir(Salida salida) {
        banco.pedir(salida);
    }

    @Override
    public Optional<Respuesta> consultar(UUID clave) {
        return banco.consultar(clave);
    }
}
