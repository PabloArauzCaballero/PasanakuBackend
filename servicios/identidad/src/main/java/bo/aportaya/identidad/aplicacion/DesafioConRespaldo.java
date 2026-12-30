package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.dominio.CodigoDeRespaldo;
import bo.aportaya.identidad.dominio.OperacionAConfirmar;
import bo.aportaya.identidad.dominio.puertos.DesafioDeFactor;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.jooq.DSLContext;

/**
 * CU-195 · El desafio del INGRESO: donde se pide el TOTP admite tambien un codigo de respaldo. Es de este camino y no del
 * enrutador comun a proposito: el step-up de dinero y de gobierno sigue exigiendo el autenticador.
 */
final class DesafioConRespaldo implements DesafioDeFactor {

    private static final String TOTP = "TOTP";

    private final DesafioDeFactor base;
    private final CodigosDeRespaldo respaldos;
    private final DSLContext dsl;
    private final UUID correlacion;
    private final OffsetDateTime ahora;

    DesafioConRespaldo(
            DesafioDeFactor base, CodigosDeRespaldo respaldos, DSLContext dsl, UUID correlacion, OffsetDateTime ahora) {
        this.base = base;
        this.respaldos = respaldos;
        this.dsl = dsl;
        this.correlacion = correlacion;
        this.ahora = ahora;
    }

    @Override
    public UUID emitir(UUID usuarioId, String tipoDeFactor) {
        return base.emitir(usuarioId, tipoDeFactor);
    }

    @Override
    public UUID emitir(UUID usuarioId, String tipoDeFactor, String destino) {
        return base.emitir(usuarioId, tipoDeFactor, destino);
    }

    @Override
    public Emision emitirParaIngresar(UUID usuarioId, String tipoDeFactor, String destino, String ip) {
        return base.emitirParaIngresar(usuarioId, tipoDeFactor, destino, ip);
    }

    @Override
    public UUID emitir(UUID usuarioId, String tipoDeFactor, String destino, String ip) {
        return base.emitir(usuarioId, tipoDeFactor, destino, ip);
    }

    @Override
    public Emision emitirPorCorreo(UUID usuarioId, String destino, OperacionAConfirmar operacion, boolean deDinero) {
        return base.emitirPorCorreo(usuarioId, destino, operacion, deDinero);
    }

    @Override
    public boolean entregaPorCorreoConfirmada(UUID usuarioId) {
        return base.entregaPorCorreoConfirmada(usuarioId);
    }

    @Override
    public boolean validar(UUID usuarioId, String tipoDeFactor, String valorPresentado) {
        if (TOTP.equals(tipoDeFactor)
                && CodigoDeRespaldo.normalizar(valorPresentado).isPresent()) {
            return respaldos.gastar(dsl, usuarioId, valorPresentado, correlacion, ahora);
        }
        return base.validar(usuarioId, tipoDeFactor, valorPresentado);
    }

    /** Una operacion no admite codigos de respaldo. */
    @Override
    public boolean validarPara(
            OperacionAConfirmar operacion, UUID usuarioId, String tipoDeFactor, String valorPresentado) {
        return base.validarPara(operacion, usuarioId, tipoDeFactor, valorPresentado);
    }
}
