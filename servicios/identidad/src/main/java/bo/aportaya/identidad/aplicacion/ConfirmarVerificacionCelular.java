package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.dominio.puertos.CodigoPorWhatsApp;
import bo.aportaya.identidad.infraestructura.VerificacionCelularRepositorio;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/** Comprueba en la pasarela el codigo que llego por WhatsApp y anota el resultado (CU-01, ADR-100). */
@Service
public class ConfirmarVerificacionCelular {

    private final VerificacionCelularRepositorio repositorio;
    private final CodigoPorWhatsApp pasarela;
    private final Reloj reloj;
    private final TransactionTemplate transaccion;

    public ConfirmarVerificacionCelular(
            VerificacionCelularRepositorio repositorio,
            CodigoPorWhatsApp pasarela,
            Reloj reloj,
            TransactionTemplate transaccion) {
        this.repositorio = repositorio;
        this.pasarela = pasarela;
        this.reloj = reloj;
        this.transaccion = transaccion;
    }

    /** Vuelve solo si quedo confirmado; cualquier otra cosa es un rechazo. */
    public void ejecutar(UUID id, String telefono, String codigo, String ip, String agente, ContextoSesion ctx) {
        if (!pasarela.habilitado()) {
            throw SolicitarVerificacionCelular.noDisponible();
        }
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        if (!transaccion.execute(s -> repositorio.gastarIntento(id, telefono, ahora, ctx))) {
            throw yaNoSirve();
        }
        switch (pasarela.comprobar(telefono, codigo)) {
            case CORRECTO -> {
                if (!transaccion.execute(s -> repositorio.consumir(id, ip, agente, ahora, ctx))) {
                    throw yaNoSirve();
                }
            }
            case INCORRECTO -> {
                anotar(id, "CODIGO_INCORRECTO", ip, agente, ahora, ctx);
                throw new ErrorDeNegocio(CodigoError.de(1, 26), "Ese codigo no es correcto. Revisalo.");
            }
            case YA_NO_SIRVE -> {
                anotar(id, "EXPIRADO", ip, agente, ahora, ctx);
                throw yaNoSirve();
            }
            case NO_DISPONIBLE -> {
                transaccion.executeWithoutResult(s -> repositorio.devolverIntento(id, ctx));
                throw SolicitarVerificacionCelular.noDisponible();
            }
        }
    }

    private void anotar(UUID id, String resultado, String ip, String agente, OffsetDateTime ahora, ContextoSesion ctx) {
        transaccion.executeWithoutResult(s -> repositorio.registrarFallo(id, resultado, ip, agente, ahora, ctx));
    }

    private static ErrorDeNegocio yaNoSirve() {
        return new ErrorDeNegocio(CodigoError.de(1, 27), "Ese codigo ya no sirve. Pedi uno nuevo.");
    }
}
