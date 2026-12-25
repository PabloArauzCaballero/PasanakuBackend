package bo.aportaya.identidad.socios.aplicacion;

import bo.aportaya.identidad.socios.dominio.PersonaDeSocio;
import bo.aportaya.identidad.socios.infraestructura.PersonasDeSocioRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-143, CU-145 (E7) · la persona detras del usuario de un socio: buscarla por correo, leer en que esta su acceso y
 * abrirle una cuenta si no tiene. Lo pide SOLO publicidad; el rastro de lectura lo deja ella, que sabe que operador pidio.
 */
@Service
public class PersonasDeSocio {

    static final CodigoError FALTAN_DATOS = CodigoError.de(145, 9);
    static final CodigoError DATOS_NO_ADMITIDOS = CodigoError.de(145, 10);
    private static final int MAYORIA_DE_EDAD = 18;

    private final Datos datos;
    private final PersonasDeSocioRepositorio personas;
    private final Reloj reloj;

    public PersonasDeSocio(Datos datos, PersonasDeSocioRepositorio personas, Reloj reloj) {
        this.datos = datos;
        this.personas = personas;
        this.reloj = reloj;
    }

    @Transactional(readOnly = true)
    public List<PersonaDeSocio> consultar(Collection<UUID> ids, ContextoSesion servicio) {
        return datos.conContexto(sistema(servicio), dsl -> personas.porIds(dsl, ids, ahora()));
    }

    @Transactional(readOnly = true)
    public Optional<PersonaDeSocio> buscar(String correo, ContextoSesion servicio) {
        return datos.conContexto(
                sistema(servicio), dsl -> personas.porCorreo(dsl, correo.trim().toLowerCase(Locale.ROOT), ahora()));
    }

    /**
     * Abre la cuenta con lo que declara quien invita, dentro de la transaccion de la invitacion. La base exige telefono y
     * fecha de nacimiento de toda persona que no es personal interno (R-SEG-18); si faltan, 422 y no se escribe nada.
     */
    UUID abrirCuenta(DSLContext dsl, String correo, String nombre, String telefono, LocalDate nacimiento) {
        if (telefono == null || nacimiento == null) {
            String campoQueFalta = telefono == null ? "telefono" : "fechaNacimiento";
            throw new ErrorDeNegocio(
                    FALTAN_DATOS,
                    "Ese correo todavia no tiene cuenta: hacen falta el telefono y la fecha de nacimiento.",
                    Map.of("campo", campoQueFalta));
        }
        if (nacimiento.isAfter(ahora().toLocalDate().minusYears(MAYORIA_DE_EDAD))) {
            throw new ErrorDeNegocio(
                    FALTAN_DATOS, "La persona tiene que ser mayor de edad.", Map.of("campo", "fechaNacimiento"));
        }
        if (personas.telefonoOcupado(dsl, telefono)) {
            throw new ErrorDeNegocio(
                    DATOS_NO_ADMITIDOS,
                    "No pudimos crear la cuenta con esos datos. Revisalos, o invita con el correo que esa persona ya usa en AportaYa.");
        }
        String[] partes = nombre.trim().split("\\s+");
        // Dos apellidos desde tres palabras: es la costumbre local. La persona lo corrige al verificar su identidad.
        int apellidos = partes.length < 3 ? partes.length - 1 : 2;
        String pila = recortar(String.join(" ", List.of(partes).subList(0, partes.length - apellidos)));
        String apellido = recortar(String.join(" ", List.of(partes).subList(partes.length - apellidos, partes.length)));
        return personas.crear(dsl, pila, apellido, correo, telefono, nacimiento, ahora());
    }

    private static String recortar(String texto) {
        return texto.length() > 80 ? texto.substring(0, 80) : texto;
    }

    private static ContextoSesion sistema(ContextoSesion servicio) {
        return ContextoSesion.deSistema(InvitacionesDeSocio.PROCESO, servicio.traza());
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }
}
