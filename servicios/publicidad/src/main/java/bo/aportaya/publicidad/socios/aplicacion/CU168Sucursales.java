package bo.aportaya.publicidad.socios.aplicacion;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.publicidad.dominio.Sucursal;
import bo.aportaya.publicidad.infraestructura.PerfilDeSocioRepositorio;
import bo.aportaya.publicidad.infraestructura.SucursalesRepositorio;
import bo.aportaya.publicidad.socios.dominio.AccesoDelSocio;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.dominio.PaqueteDeSocio;
import bo.aportaya.publicidad.socios.dominio.PermisoDelSocio;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.jooq.DSLContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * CU-168 · las sucursales de un negocio. Escribe solo ADMIN; las mira cualquier rol del negocio, y quien compra ve las
 * ACTIVAS de un negocio ACTIVO. Quien no representa al negocio recibe 404. El id se deriva de la clave del alta: repetirla
 * devuelve la misma sucursal.
 */
@Service
public class CU168Sucursales {

    private final TransaccionDeSocios tx;
    private final RolesDelSocio roles;
    private final SucursalesRepositorio sucursales;
    private final PerfilDeSocioRepositorio perfiles;
    private final LimitesDelPaquete limites;
    private final Reloj reloj;
    private final int porNegocio;

    public CU168Sucursales(
            TransaccionDeSocios tx,
            RolesDelSocio roles,
            SucursalesRepositorio sucursales,
            PerfilDeSocioRepositorio perfiles,
            LimitesDelPaquete limites,
            Reloj reloj,
            @Value("${aportaya.publicidad.tienda.sucursales-por-negocio}") int porNegocio) {
        this.tx = tx;
        this.roles = roles;
        this.sucursales = sucursales;
        this.perfiles = perfiles;
        this.limites = limites;
        this.reloj = reloj;
        this.porNegocio = porNegocio;
    }

    /** Donde se retira una compra: las ACTIVAS; vacio (404) si el negocio no existe o no esta ACTIVO. */
    public Optional<List<Sucursal>> publicas(UUID socioId, ContextoSesion ctx) {
        return tx.en(ctx, dsl -> perfiles.activo(dsl, socioId)
                .map(s -> sucursales.delSocio(dsl, socioId, true, porNegocio)));
    }

    public List<Sucursal> delPortal(UUID socioId, ContextoSesion ctx) {
        return tx.en(ctx, dsl -> {
            AccesoDelSocio acceso =
                    roles.exigir(dsl, socioId, ctx, false, PermisoDelSocio.SUCURSALES_VER, "AP-CU168-01");
            return sucursales.delSocio(dsl, socioId, false, porNegocio).stream()
                    .filter(s -> acceso.alcanza(s.id()))
                    .toList();
        });
    }

    public Sucursal crear(UUID socioId, Sucursal.Datos d, String clave, ContextoSesion ctx) {
        validar(d);
        UUID id = UUID.nameUUIDFromBytes(("sucursal-socio:" + clave).getBytes(StandardCharsets.UTF_8));
        return conNombreUnico(() -> tx.en(ctx, dsl -> {
            AccesoDelSocio acceso = gestiona(dsl, socioId, ctx);
            if (!acceso.todasLasSucursales()) {
                throw ErrorDeSocio.rolInsuficiente("AP-CU168-01"); // quien esta limitado a algunas no abre otras
            }
            String estado = sucursales.bloquearSocio(dsl, socioId).orElseThrow(ErrorDeSocio::noEncontrado);
            var previa = sucursales.una(dsl, socioId, id);
            if (previa.isPresent()) {
                return previa.get();
            }
            if ("SUSPENDIDO".equals(estado) || "DADO_DE_BAJA".equals(estado)) {
                throw ErrorDeSocio.noOperable();
            }
            if (sucursales.cuantas(dsl, socioId) >= porNegocio) {
                throw new ErrorDeNegocio(
                        CodigoError.de(168, 4), "Un negocio puede tener hasta " + porNegocio + " sucursales.");
            }
            limites.exigirCupo(dsl, socioId, PaqueteDeSocio.Tope.SUCURSALES, () -> sucursales.cuantas(dsl, socioId));
            sucursales.crear(dsl, id, socioId, d, clave, ahora());
            return sucursales.una(dsl, socioId, id).orElseThrow();
        }));
    }

    public Sucursal editar(UUID socioId, UUID sucursalId, Sucursal.Datos d, boolean activa, ContextoSesion ctx) {
        validar(d);
        return conNombreUnico(() -> tx.en(ctx, dsl -> {
            if (!gestiona(dsl, socioId, ctx).alcanza(sucursalId)) {
                throw ErrorDeSocio.noEncontrado();
            }
            if (sucursales.editar(dsl, socioId, sucursalId, d, activa, ahora()) != 1) {
                throw ErrorDeSocio.noEncontrado();
            }
            return sucursales.una(dsl, socioId, sucursalId).orElseThrow();
        }));
    }

    private static void validar(Sucursal.Datos d) {
        d.horario().primerTramoInvalido().ifPresent(t -> {
            throw new ErrorDeNegocio(
                    CodigoError.de(168, 2),
                    "Revisa el horario: un tramo tiene que cerrar despues de abrir y no pisar a otro del mismo dia.",
                    Map.of("campo", "horario", "dia", t.dia(), "abre", t.abre()));
        });
    }

    private AccesoDelSocio gestiona(DSLContext dsl, UUID socioId, ContextoSesion ctx) {
        return roles.exigir(dsl, socioId, ctx, false, PermisoDelSocio.SUCURSALES_GESTIONAR, "AP-CU168-01");
    }

    private static Sucursal conNombreUnico(Supplier<Sucursal> escritura) {
        try {
            return escritura.get();
        } catch (RuntimeException e) {
            if (TransaccionDeSocios.violo(e, "uq_sucursal_socio_nombre")) {
                throw new ErrorDeSocio(
                        409, "AP-CU168-03", "Ya tenes una sucursal con ese nombre.", Map.of("campo", "nombre"));
            }
            throw e;
        }
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }
}
