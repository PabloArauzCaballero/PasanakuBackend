package bo.aportaya.identidad.web;

import bo.aportaya.identidad.aplicacion.CU08DarDeBaja;
import bo.aportaya.identidad.aplicacion.CU08InformeDeAccesos;
import bo.aportaya.identidad.aplicacion.CU08RevisarAccesos;
import bo.aportaya.identidad.aplicacion.GobiernoDeAccesos;
import bo.aportaya.identidad.aplicacion.SolicitudesDeFicha;
import bo.aportaya.identidad.dominio.SolicitudDeFicha;
import bo.aportaya.identidad.web.generado.modelo.CuentaSinFicha;
import bo.aportaya.identidad.web.generado.modelo.EntradaDeFicha;
import bo.aportaya.identidad.web.generado.modelo.EntradaDeResolucionDeRol;
import bo.aportaya.identidad.web.generado.modelo.TableroDeFichas;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/** CU-08 · la ficha de una cuenta interna entre dos personas: aca solo se traduce. */
abstract class RutasDeFichas extends RutasDeRevisiones {

    private final SolicitudesDeFicha fichas;
    private final SesionDeLaPeticion deQuien;

    protected RutasDeFichas(
            GobiernoDeAccesos gobierno,
            CU08DarDeBaja baja,
            CU08InformeDeAccesos informe,
            CU08RevisarAccesos revisiones,
            SolicitudesDeFicha fichas,
            SesionDeLaPeticion sesion) {
        super(gobierno, baja, informe, revisiones, sesion);
        this.fichas = fichas;
        this.deQuien = sesion;
    }

    @Override
    @Permiso("ACCESOS_ADMINISTRAR")
    @PermisoAlternativo({"USUARIOS_INTERNOS_GESTIONAR", "LECTURA_GENERAL"})
    public ResponseEntity<TableroDeFichas> consultarCuentasSinFicha() {
        var t = fichas.tablero(deQuien.actual());
        return ResponseEntity.ok(new TableroDeFichas()
                .sinFicha(t.sinFicha().stream()
                        .map(c -> new CuentaSinFicha()
                                .usuarioId(c.usuarioId())
                                .nombre(c.nombre())
                                .roles(c.roles()))
                        .toList())
                .pendientes(t.pendientes().stream().map(RutasDeFichas::aSalida).toList()));
    }

    @Override
    @Permiso("ACCESOS_ADMINISTRAR")
    @PermisoAlternativo("USUARIOS_INTERNOS_GESTIONAR")
    public ResponseEntity<bo.aportaya.identidad.web.generado.modelo.SolicitudDeFicha> pedirFichaDeCuentaInterna(
            UUID idempotencyKey, UUID id, EntradaDeFicha entrada) {
        var s = fichas.pedir(
                new SolicitudesDeFicha.Pedido(
                        id,
                        entrada.getDepartamento(),
                        entrada.getCargo(),
                        entrada.getMotivo(),
                        entrada.getEvidenciaMfa()),
                deQuien.actual());
        return ResponseEntity.status(HttpStatus.CREATED).body(aSalida(s));
    }

    @Override
    @Permiso("ACCESOS_ADMINISTRAR")
    @PermisoAlternativo("USUARIOS_INTERNOS_GESTIONAR")
    public ResponseEntity<bo.aportaya.identidad.web.generado.modelo.SolicitudDeFicha> aprobarSolicitudDeFicha(
            UUID idempotencyKey, UUID solicitudId, EntradaDeResolucionDeRol entrada) {
        return ResponseEntity.ok(
                aSalida(fichas.aprobar(solicitudId, entrada.getMotivo(), entrada.getEvidenciaMfa(), deQuien.actual())));
    }

    @Override
    @Permiso("ACCESOS_ADMINISTRAR")
    @PermisoAlternativo("USUARIOS_INTERNOS_GESTIONAR")
    public ResponseEntity<bo.aportaya.identidad.web.generado.modelo.SolicitudDeFicha> rechazarSolicitudDeFicha(
            UUID idempotencyKey, UUID solicitudId, EntradaDeResolucionDeRol entrada) {
        return ResponseEntity.ok(aSalida(
                fichas.rechazar(solicitudId, entrada.getMotivo(), entrada.getEvidenciaMfa(), deQuien.actual())));
    }

    private static bo.aportaya.identidad.web.generado.modelo.SolicitudDeFicha aSalida(SolicitudDeFicha s) {
        return new bo.aportaya.identidad.web.generado.modelo.SolicitudDeFicha()
                .id(s.id())
                .usuarioId(s.usuarioId())
                .usuarioNombre(s.usuarioNombre().orElse(null))
                .departamento(s.departamento())
                .cargo(s.cargo())
                .motivo(s.motivo())
                .estado(bo.aportaya.identidad.web.generado.modelo.SolicitudDeFicha.EstadoEnum.fromValue(s.estado()))
                .pedidaPor(s.pedidaPor())
                .pedidaPorNombre(s.pedidaPorNombre().orElse(null))
                .pedidaEn(s.pedidaEn());
    }
}
