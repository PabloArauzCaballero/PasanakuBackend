package bo.aportaya.auditoria.aplicacion;

import bo.aportaya.auditoria.dominio.FirmaDeRegistro;
import bo.aportaya.auditoria.infraestructura.OperacionDePlataformaRepositorio;
import bo.aportaya.auditoria.infraestructura.OperacionDePlataformaRepositorio.Registro;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * L6 · Records a finished deployment or a backup fact sent by the host scripts, signed with HMAC-SHA256.
 *
 * <p>Order matters: signature first, then the time window, then parsing, and only then the database. An unsigned or
 * stale request never reaches a query. With no secret configured everything is refused (fail closed) and the service
 * says so once at startup, without logging the secret or its length.
 */
@Service
public class RegistrarOperacionDePlataforma {

    private static final Logger BITACORA = LoggerFactory.getLogger(RegistrarOperacionDePlataforma.class);

    private final Datos datos;
    private final OperacionDePlataformaRepositorio repositorio;
    private final Reloj reloj;
    private final ObjectMapper mapper;
    private final String secreto;

    public RegistrarOperacionDePlataforma(
            Datos datos,
            OperacionDePlataformaRepositorio repositorio,
            Reloj reloj,
            ObjectMapper mapper,
            @Value("${aportaya.operacion.secreto-de-registro:}") String secreto) {
        this.datos = datos;
        this.repositorio = repositorio;
        this.reloj = reloj;
        this.mapper = mapper;
        this.secreto = secreto == null ? "" : secreto;
        if (this.secreto.isBlank()) {
            BITACORA.warn("APORTAYA_OPERACION_SECRETO_DE_REGISTRO sin configurar: el registro de despliegues y "
                    + "respaldos rechaza todo");
        }
    }

    @Transactional
    public Registro despliegue(String cargaUtil, String firma, ContextoSesion ctx) {
        verificar(cargaUtil, firma);
        var evento = CargaFirmada.despliegue(mapper, cargaUtil);
        enVentana(evento.emitidoEn());
        return datos.conContexto(ctx, dsl -> repositorio.registrarDespliegue(dsl, evento));
    }

    @Transactional
    public Registro respaldo(String cargaUtil, String firma, ContextoSesion ctx) {
        verificar(cargaUtil, firma);
        var evento = CargaFirmada.respaldo(mapper, cargaUtil);
        enVentana(evento.emitidoEn());
        return datos.conContexto(ctx, dsl -> repositorio.registrarRespaldo(dsl, evento));
    }

    private void verificar(String cargaUtil, String firma) {
        if (!FirmaDeRegistro.firmaValida(cargaUtil, firma, secreto)) {
            throw new FirmaRechazada();
        }
    }

    private void enVentana(Instant emitidoEn) {
        if (!FirmaDeRegistro.dentroDeLaVentana(emitidoEn, reloj.ahora())) {
            throw new FirmaRechazada();
        }
    }
}
