package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.infraestructura.RegistroRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * F1.L4.M13 · el aviso al dueno de un correo cuando alguien pide un codigo para abrir una cuenta con ese correo
 * (la ruta publica de verificacion de correo ya no dice «ese correo tiene cuenta»; ver {@link AvisoDeAltaAjena}).
 */
@Service
public class AvisarAlDuenioDelCorreo {

    private final Datos datos;
    private final RegistroRepositorio registros;
    private final AvisoDeAltaAjena avisos;

    @Autowired
    public AvisarAlDuenioDelCorreo(
            Datos datos,
            RegistroRepositorio registros,
            Outbox outbox,
            Reloj reloj,
            @Value("${aportaya.identidad.aviso-alta-ajena.tope-por-dia:3}") int topePorDia) {
        this.datos = datos;
        this.registros = registros;
        this.avisos = new AvisoDeAltaAjena(outbox, reloj, topePorDia);
    }

    /** Avisa si el correo tiene cuenta. Sin cuenta no hace nada. No devuelve si avisó: quien llama no debe poder saberlo. */
    @Transactional
    public void avisar(String correo, ContextoSesion ctx) {
        datos.conContexto(ctx, dsl -> {
            registros
                    .usuarioPorCorreo(dsl, correo)
                    .ifPresent(duenio -> avisos.avisar(
                            dsl, duenio, UUID.fromString(ctx.traza().id())));
            return null;
        });
    }
}
