package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.dominio.DevolucionDelFondo;
import bo.aportaya.garantia.dominio.SobranteDeRecargos;
import bo.aportaya.garantia.dominio.puertos.AportadoPorParticipante;
import bo.aportaya.garantia.infraestructura.RecargosDelFondoRepositorio;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Suma a la devolucion del fondo la parte de cada uno en los recargos por atraso que sobraron. APAGADO por omision: mueve
 * plata y no lo enciende nadie sin la decision del dueno sobre la segunda firma.
 */
@Component
public class RepartoDeRecargosSobrantes {

    private static final int REINTENTAR_EN_SEGUNDOS = 30;

    private final boolean habilitado;
    private final AportadoPorParticipante aportado;
    private final RecargosDelFondoRepositorio recargos = new RecargosDelFondoRepositorio();

    public RepartoDeRecargosSobrantes(
            @Value("${aportaya.garantia.recargos-sobrantes.habilitado:false}") boolean habilitado,
            AportadoPorParticipante aportado) {
        this.habilitado = habilitado;
        this.aportado = aportado;
    }

    boolean habilitado() {
        return habilitado;
    }

    /** @param base lo que ya le vuelve a cada aportante del fondo; puede venir vacia */
    List<DevolucionDelFondo.Devolucion> sumar(
            DSLContext dsl,
            UUID fondoId,
            UUID grupoId,
            Dinero saldo,
            List<DevolucionDelFondo.Devolucion> base) {
        if (!habilitado) {
            return base;
        }
        var moneda = saldo.moneda();
        Dinero devuelto = base.stream()
                .map(DevolucionDelFondo.Devolucion::aDevolver)
                .reduce(Dinero.cero(moneda), Dinero::mas);
        var sobrante = saldo.monto().subtract(devuelto.monto()).min(recargos.netos(dsl, fondoId));
        if (sobrante.signum() <= 0) {
            return base;
        }
        // Falla cerrado: sin saber cuanto aporto cada uno no se devuelve nada, ni la parte que si se conoce.
        var deCadaUno = aportado.delGrupo(grupoId, moneda)
                .orElseThrow(() -> new ServicioNoDisponible(
                        CodigoError.de(29, 7),
                        "No pudimos confirmar cuanto aporto cada uno: no se devuelve nada todavia. Reintenta en unos"
                                + " segundos.",
                        REINTENTAR_EN_SEGUNDOS));
        var partes = SobranteDeRecargos.repartir(Dinero.de(sobrante, moneda), deCadaUno);
        var lineas = new LinkedHashMap<UUID, DevolucionDelFondo.Devolucion>();
        base.forEach(d -> lineas.put(d.participanteId(), d));
        partes.forEach((participante, parte) -> {
            var previa = lineas.getOrDefault(
                    participante,
                    new DevolucionDelFondo.Devolucion(participante, Dinero.cero(moneda), Dinero.cero(moneda)));
            lineas.put(
                    participante,
                    new DevolucionDelFondo.Devolucion(
                            participante, previa.aportado(), previa.aDevolver().mas(parte), parte));
        });
        return new ArrayList<>(lineas.values());
    }
}
