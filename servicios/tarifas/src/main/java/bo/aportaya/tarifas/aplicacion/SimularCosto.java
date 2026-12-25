package bo.aportaya.tarifas.aplicacion;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.tarifas.dominio.CalculoDeComision.LineaDesglose;
import bo.aportaya.tarifas.infraestructura.TarifarioRepositorio;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-30 · cuanto costaria una operacion, para la pagina publica de tarifas. La cuenta es la misma que se cobra ({@link
 * PrecioDeUnaOperacion}); aca no se guarda ni se emite nada, y no hay sesion de nadie.
 *
 * <p>Que hechos se pueden preguntar lo cierra el contrato: solo los que paga una persona. Las reglas de los negocios y de los
 * proveedores no salen por una ruta publica. El precio congelado de un grupo tampoco: es de ese grupo.
 */
@Service
public class SimularCosto {

    /** El identificador de proceso del actor Sistema; no es una persona ni una fila de usuario. */
    private static final UUID PROCESO = UUID.fromString("00000000-0000-0000-0000-00000000a5e6");

    private final Datos datos;
    private final TarifarioRepositorio tarifarios;
    private final PrecioDeUnaOperacion precios;
    private final Reloj reloj;
    private final String tarifario;

    public SimularCosto(
            Datos datos,
            TarifarioRepositorio tarifarios,
            PrecioDeUnaOperacion precios,
            Reloj reloj,
            @Value("${aportaya.tarifas.simulacion.tarifario:GENERAL}") String tarifario) {
        this.datos = datos;
        this.tarifarios = tarifarios;
        this.precios = precios;
        this.reloj = reloj;
        this.tarifario = tarifario;
    }

    @Transactional(readOnly = true)
    public Costo simular(String hecho, Dinero importe, String traza) {
        var ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(ContextoSesion.deSistema(PROCESO, new Traza(traza)), dsl -> {
            UUID vigente = tarifarios
                    .vigente(dsl, tarifario, ahora)
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(30, 2), "No hay tarifas publicadas."));
            var precio = precios.calcular(dsl, vigente, hecho, importe, ahora);
            var c = precio.calculo();
            return new Costo(importe, c.montoComision(), c.montoImpuesto(), c.montoTotal(), precio.desglose());
        });
    }

    public record Costo(Dinero importe, Dinero comision, Dinero impuesto, Dinero total, List<LineaDesglose> desglose) {}
}
