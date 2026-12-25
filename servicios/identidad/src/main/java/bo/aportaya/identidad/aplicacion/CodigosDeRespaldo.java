package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.dominio.AmbitoDeRol;
import bo.aportaya.identidad.dominio.CodigoDeRespaldo;
import bo.aportaya.identidad.dominio.RolesParaPersonalInterno;
import bo.aportaya.identidad.infraestructura.AccesosRepositorio;
import bo.aportaya.identidad.infraestructura.CodigosDeRespaldoRepositorio;
import bo.aportaya.identidad.infraestructura.UsuarioRepositorio;
import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * CU-195 · Los codigos de respaldo del operador. Los valores salen una sola vez, en la respuesta de quien confirma o
 * regenera; en la base queda solo su hash. Todo corre en la transaccion y con el contexto de sistema de quien llama.
 */
@Component
public class CodigosDeRespaldo {

    private final CodigosDeRespaldoRepositorio repositorio;
    private final UsuarioRepositorio usuarios;
    private final AccesosRepositorio accesos;
    private final BitacoraDeCuenta bitacora;
    private final SecureRandom azar = new SecureRandom();

    public CodigosDeRespaldo(
            CodigosDeRespaldoRepositorio repositorio,
            UsuarioRepositorio usuarios,
            AccesosRepositorio accesos,
            BitacoraDeCuenta bitacora) {
        this.repositorio = repositorio;
        this.usuarios = usuarios;
        this.accesos = accesos;
        this.bitacora = bitacora;
    }

    /**
     * El juego nuevo, que reemplaza al anterior. Vacio si no es del personal: la app y el portal de socios no los muestran, y
     * un codigo que nadie vio es una puerta que nadie sabe que existe.
     */
    public List<String> renovarSiEsOperador(DSLContext dsl, UUID usuarioId, OffsetDateTime ahora) {
        if (!esDelPersonal(dsl, usuarioId, ahora)) {
            return List.of();
        }
        List<String> nuevos = Stream.generate(() -> CodigoDeRespaldo.nuevo(azar))
                .limit(CodigoDeRespaldo.CANTIDAD)
                .toList();
        repositorio.reemplazar(
                dsl,
                usuarioId,
                nuevos.stream()
                        .map(CodigoDeRespaldo::normalizar)
                        .map(Optional::orElseThrow)
                        .toList(),
                ahora);
        return nuevos;
    }

    /** Operador con algun rol del personal. {@code ANUNCIANTE} es GLOBAL pero es de un socio: entra por otro portal. */
    boolean esDelPersonal(DSLContext dsl, UUID usuarioId, OffsetDateTime ahora) {
        return usuarios.perfilDe(dsl, usuarioId).esOperador()
                && accesos.codigosDeRolesVigentes(dsl, usuarioId, ahora).stream()
                        .anyMatch(codigo -> RolesParaPersonalInterno.admite(codigo, AmbitoDeRol.GLOBAL.name()));
    }

    /** Gasta el codigo si es del titular y nadie lo uso; deja rastro y pide el aviso al dueno. */
    public boolean gastar(DSLContext dsl, UUID usuarioId, String presentado, UUID correlacion, OffsetDateTime ahora) {
        var codigo = CodigoDeRespaldo.normalizar(presentado);
        if (codigo.isEmpty() || !repositorio.gastar(dsl, usuarioId, codigo.get(), ahora)) {
            return false;
        }
        bitacora.registrar(
                dsl,
                BitacoraDeCuenta.Accion.RESPALDO_USADO,
                usuarioId,
                BitacoraDeCuenta.titular(usuarioId),
                "Codigo de respaldo usado en lugar del autenticador",
                Map.of("disponibles", repositorio.disponibles(dsl, usuarioId)),
                correlacion,
                ahora);
        return true;
    }

    public int disponibles(DSLContext dsl, UUID usuarioId) {
        return repositorio.disponibles(dsl, usuarioId);
    }
}
