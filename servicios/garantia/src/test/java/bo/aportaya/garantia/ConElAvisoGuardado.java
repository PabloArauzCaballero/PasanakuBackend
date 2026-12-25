package bo.aportaya.garantia;

import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento;
import bo.aportaya.garantia.aplicacion.RegistrarAvisoGuardado;
import bo.aportaya.garantia.dominio.AvisoGuardado;
import bo.aportaya.garantia.dominio.AvisoGuardado.Tipo;
import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

/**
 * DOBLE de {@code notificaciones} (regla 65): CU-25 de verdad y, apenas abre el expediente o rechaza el descargo, la
 * constancia de que el aviso se guardo (R-GAR-21). Sin esto ningun plazo corre y las pruebas de lo que pasa DESPUES de
 * vencer no tendrian caso. Lo que pasa cuando nadie confirma lo cubre {@code CU25ConstanciaDelAvisoTest}.
 */
final class ConElAvisoGuardado extends CU25DeclararIncumplimiento {

    private final Datos datos;
    private final ExpedienteRepositorio expedientes;
    private final RegistrarAvisoGuardado avisos;

    ConElAvisoGuardado(Datos datos, ExpedienteRepositorio expedientes, Outbox outbox, RegistrarAvisoGuardado avisos) {
        super(datos, expedientes, outbox, Reloj.delSistema(), BaseDeGarantia.SIN_FERIADOS, 5, 5);
        this.datos = datos;
        this.expedientes = expedientes;
        this.avisos = avisos;
    }

    @Override
    public void avisar(UUID expedienteId, ContextoSesion ctx) {
        super.avisar(expedienteId, ctx);
        UUID persona = datos.conContexto(
                ctx, dsl -> expedientes.ver(dsl, expedienteId).orElseThrow().usuarioId());
        avisar(Tipo.DESCARGO_HABILITADO, expedienteId, persona);
    }

    @Override
    public SalidaResolucion resolverDescargo(EntradaResolucion entrada, ContextoSesion ctx) {
        var salida = super.resolverDescargo(entrada, ctx);
        UUID persona = datos.conContexto(ctx, dsl -> expedientes
                .ver(dsl, entrada.expedienteId())
                .orElseThrow()
                .usuarioId());
        avisar(Tipo.DESCARGO_RESUELTO, entrada.expedienteId(), persona);
        return salida;
    }

    private void avisar(Tipo tipo, UUID expediente, UUID persona) {
        avisos.registrar(new AvisoGuardado(
                UUID.randomUUID(),
                UUID.randomUUID(),
                tipo,
                expediente,
                persona,
                OffsetDateTime.now(ZoneOffset.UTC),
                Optional.empty()));
    }
}
