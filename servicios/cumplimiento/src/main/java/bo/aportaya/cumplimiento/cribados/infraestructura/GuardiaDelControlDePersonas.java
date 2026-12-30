package bo.aportaya.cumplimiento.cribados.infraestructura;

import bo.aportaya.cumplimiento.cribados.aplicacion.ControlDePersonas;
import bo.aportaya.cumplimiento.cribados.dominio.CriteriosDeCotejo;
import bo.aportaya.cumplimiento.cribados.dominio.CriteriosDelCribado;
import bo.aportaya.cumplimiento.cribados.dominio.DocumentosEnKyc;
import bo.aportaya.cumplimiento.cribados.dominio.FuenteDeListas;
import bo.aportaya.cumplimiento.cribados.dominio.PersonasDeIdentidad;
import java.util.ArrayList;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

/**
 * Al arrancar: si se pide cribar personas y falta con que, el servicio NO arranca y dice que falta; encenderlo a medias dejaria a
 * toda persona nueva sin poder sacar dinero. Apagado arranca igual, y queda anotado: donde es exigido suena la alarma ALR-42.
 * Va antes de que arranquen los oyentes: si no, la primera alta tras encenderlo se anotaria como de alguien que ya operaba.
 * Que una fuente este caida un rato no es esto: ahi se reintenta y suena ALR-08.
 */
@Component
public class GuardiaDelControlDePersonas implements SmartInitializingSingleton {

    private final ControlDePersonas control;
    private final FuenteDeListas listas;
    private final PersonasDeIdentidad identidad;
    private final DocumentosEnKyc kyc;
    private final CriteriosDelCribado criterios;
    private final boolean encendido;
    private final boolean exigido;

    public GuardiaDelControlDePersonas(
            ControlDePersonas control,
            FuenteDeListas listas,
            PersonasDeIdentidad identidad,
            DocumentosEnKyc kyc,
            CriteriosDelCribado criterios,
            Environment entorno,
            @Value("${cumplimiento.cribado.personas.habilitado}") boolean encendido) {
        this.control = control;
        this.listas = listas;
        this.identidad = identidad;
        this.kyc = kyc;
        this.criterios = criterios;
        this.encendido = encendido;
        // Lista blanca: un perfil que no se conoce cuenta como produccion. Sin perfil es una prueba o una maquina de
        // desarrollo.
        this.exigido = entorno.getActiveProfiles().length > 0
                && !entorno.acceptsProfiles(Profiles.of("local", "test", "staging"));
    }

    @Override
    public void afterSingletonsInstantiated() {
        var faltan = new ArrayList<>(ControlDePersonas.loQueFalta(listas, identidad, kyc));
        if (criterios.configurados().isEmpty()) {
            faltan.add("la configuracion reservada (" + String.join(", ", CriteriosDeCotejo.VARIABLES) + ")");
        }
        if (encendido && !faltan.isEmpty()) {
            throw new IllegalStateException(
                    "No se puede encender el cribado de personas: falta " + String.join(", ", faltan) + ".");
        }
        control.alArrancar(encendido, exigido);
    }
}
