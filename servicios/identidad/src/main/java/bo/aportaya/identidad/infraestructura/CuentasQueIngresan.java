package bo.aportaya.identidad.infraestructura;

import bo.aportaya.identidad.aplicacion.EntradaAutenticacion;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.datos.TransaccionAparte;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import org.springframework.stereotype.Repository;

/** Si quien intenta entrar es una cuenta de servicio. Se pregunta siempre, exista o no la cuenta. */
@Repository
public class CuentasQueIngresan {

    private static final String DE_SERVICIO =
            """
            SELECT EXISTS (
              SELECT 1 FROM identidad.usuario u
                JOIN identidad.asignacion_rol a ON a.usuario_id = u.id AND a.revocada_en IS NULL
                JOIN identidad.rol r ON r.id = a.rol_id
               WHERE r.codigo LIKE 'SERVICIO\\_%' AND u.eliminado_en IS NULL
                 AND (u.telefono_e164 = ? OR lower(u.correo) = lower(?)))
            """;

    private final Datos datos;
    private final TransaccionAparte aparte;

    public CuentasQueIngresan(Datos datos, TransaccionAparte aparte) {
        this.datos = datos;
        this.aparte = aparte;
    }

    public boolean esDeServicio(EntradaAutenticacion entrada) {
        var ctx = ContextoSesion.deSistema(EntradaAutenticacion.PROCESO_INGRESO, new Traza(entrada.trazaId()));
        String identificador = entrada.identificador().strip();
        return aparte.en(() -> datos.conContexto(ctx, dsl -> dsl.fetchSingle(DE_SERVICIO, identificador, identificador)
                .get(0, Boolean.class)));
    }
}
