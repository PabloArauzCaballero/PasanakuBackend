package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.infraestructura.FondoDelGrupoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * El fondo de cada grupo nace cuando el grupo inicia. La cuenta del plan en la que vive la fija Contabilidad y se
 * configura: sin la de bolivianos el servicio no arranca, y un grupo en una moneda sin cuenta no crea fondo.
 */
@Service
@ConditionalOnProperty(name = "aportaya.modelo-a.habilitado", havingValue = "true")
public class CrearFondoDelGrupo {

    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-0000000000f7");

    private final Datos datos;
    private final FondoDelGrupoRepositorio fondos;
    private final Map<Moneda, UUID> cuentas = new EnumMap<>(Moneda.class);

    public CrearFondoDelGrupo(
            Datos datos,
            FondoDelGrupoRepositorio fondos,
            @Value("${aportaya.modelo-a.cuenta-contable-del-fondo.bob}") String cuentaBob,
            @Value("${aportaya.modelo-a.cuenta-contable-del-fondo.usd:}") String cuentaUsd) {
        this.datos = datos;
        this.fondos = fondos;
        if (cuentaBob.isBlank()) {
            throw new IllegalStateException(
                    "El modelo A necesita la cuenta contable del fondo: falta MODELO_A_CUENTA_DEL_FONDO_BOB.");
        }
        cuentas.put(Moneda.BOB, UUID.fromString(cuentaBob));
        if (!cuentaUsd.isBlank()) {
            cuentas.put(Moneda.USD, UUID.fromString(cuentaUsd));
        }
    }

    /** {@code false} si el grupo ya tenia su fondo: repetir el aviso no crea otro. */
    @Transactional
    public boolean alIniciar(UUID grupoId, Moneda moneda, UUID correlationId) {
        UUID cuenta = cuentas.get(moneda);
        if (cuenta == null) {
            throw new IllegalStateException("Sin cuenta contable del fondo para " + moneda + ": no se crea.");
        }
        var ctx = ContextoSesion.deSistema(PROCESO, new Traza(correlationId.toString()));
        return datos.conContexto(ctx, dsl -> fondos.crearSiFalta(dsl, grupoId, moneda, cuenta));
    }
}
