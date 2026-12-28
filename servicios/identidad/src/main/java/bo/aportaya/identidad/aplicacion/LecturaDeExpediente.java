package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.dominio.PermisosEfectivos;
import bo.aportaya.identidad.dominio.LoQueLeeLaPersona;
import bo.aportaya.identidad.infraestructura.AccesosRepositorio;
import bo.aportaya.identidad.infraestructura.MedidasDeCuentaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;

/**
 * CU-134 · quien lee un expediente y que ve. La politica de fila solo se los muestra al personal, asi que la titular no los
 * alcanza con su rol: se comprueba que el expediente sea suyo y lo lee el proceso, ya recortado. El personal lee con el suyo,
 * con permiso y con rastro.
 */
record LecturaDeExpediente(
        Datos datos, MedidasDeCuentaRepositorio medidas, AccesosRepositorio accesos, EfectosDeMedida efectos) {

    Optional<CU134GestionarMedida.Vista> de(
            UUID expedienteId, ContextoSesion ctx, String ipOrigen, OffsetDateTime ahora) {
        return datos.conContexto(ctx, dsl -> {
            if (Datos.comoSistema(dsl, () -> medidas.esDeLaTitular(dsl, expedienteId, ctx.usuarioId()))) {
                return Optional.of(Datos.comoSistema(dsl, () -> efectos.vista(dsl, expedienteId, ctx)));
            }
            var ajena = medidas.consultar(dsl, expedienteId)
                    .filter(e -> !e.usuarioId().equals(ctx.usuarioId()));
            return ajena.map(e -> {
                if (!PermisosEfectivos.de(accesos.asignacionesDe(dsl, ctx.usuarioId()), ahora)
                        .contains("PARTICIPANTES_LEER")) {
                    throw new AccessDeniedException("expediente ajeno");
                }
                RastroDeMedida.siEsAjena(dsl, ctx, e.usuarioId(), ipOrigen, ahora);
                return efectos.vista(dsl, expedienteId);
            });
        });
    }

    /** Lo que ve la titular: lo escrito para ella y revisado; ni motivo, ni notas, ni linea de tiempo internas. */
    static CU134GestionarMedida.Vista paraLaTitular(CU134GestionarMedida.Vista v) {
        return new CU134GestionarMedida.Vista(
                v.expediente().paraLaTitular(v.textos()),
                List.of(),
                v.apelacion(),
                v.estadoCuenta(),
                LoQueLeeLaPersona.visibles(v.textos()));
    }
}
