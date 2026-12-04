package bo.aportaya.kyc.aplicacion;

import bo.aportaya.kyc.dominio.BorradorOnboardingDatos;
import bo.aportaya.kyc.dominio.ResumenDeDocumento;
import bo.aportaya.kyc.infraestructura.BorradorOnboardingRepositorio;
import bo.aportaya.kyc.infraestructura.RegistroRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * H4.S3.M4 (AMB-F5, opcion a) · el borrador del alta en kyc: guardarlo, leerlo y borrarlo, cada uno en su transaccion.
 *
 * <p>Guardar lo llama {@link GuardarBorradorOnboarding} despues de que identidad confirmo el correo (fuera de esta
 * transaccion). Leer y borrar los pide identidad por las operaciones internas {@code /kyc/borradores/*}: al confirmar
 * el correo devuelve el borrador vigente (o el documento de la cuenta incompleta), y al completar el alta lo borra.
 * Corre con el contexto del proceso del alta: no hay sesion de persona en ninguno de los tres caminos.
 */
@Service
public class BorradoresDelAlta {

    private final BorradorOnboardingRepositorio borradores;
    private final RegistroRepositorio registros;
    private final Datos datos;
    private final Reloj reloj;

    public BorradoresDelAlta(
            BorradorOnboardingRepositorio borradores, RegistroRepositorio registros, Datos datos, Reloj reloj) {
        this.borradores = borradores;
        this.registros = registros;
        this.datos = datos;
        this.reloj = reloj;
    }

    /** Lo que kyc sabe de un alta a medias: el borrador vigente de ese correo y el documento de la cuenta, si hay. */
    public record LoDelAlta(Optional<BorradorOnboardingDatos> borrador, Optional<ResumenDeDocumento> documento) {}

    @Transactional
    public BorradorOnboardingDatos guardar(BorradorOnboardingDatos borrador, String trazaId) {
        return datos.conContexto(
                contexto(trazaId),
                dsl -> borradores.guardar(dsl, borrador, reloj.ahora().atOffset(ZoneOffset.UTC)));
    }

    @Transactional(readOnly = true)
    public LoDelAlta consultar(String correo, UUID usuarioId, String trazaId) {
        return datos.conContexto(
                contexto(trazaId),
                dsl -> new LoDelAlta(
                        borradores.vigente(dsl, correo, reloj.ahora().atOffset(ZoneOffset.UTC)),
                        usuarioId == null ? Optional.empty() : registros.resumenDelDocumento(dsl, usuarioId)));
    }

    @Transactional
    public void eliminar(String correo, String trazaId) {
        datos.conContexto(contexto(trazaId), dsl -> {
            borradores.eliminar(dsl, correo);
            return null;
        });
    }

    private static ContextoSesion contexto(String trazaId) {
        return ContextoSesion.deSistema(CU02IniciarVerificacion.PROCESO_DE_ALTA, new Traza(trazaId));
    }
}
