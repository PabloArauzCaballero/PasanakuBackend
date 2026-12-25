package bo.aportaya.conversaciones.web;

import bo.aportaya.conversaciones.aplicacion.chat.CU158Denuncias;
import bo.aportaya.conversaciones.web.chat.MapeoDeChat;
import bo.aportaya.conversaciones.web.generado.modelo.Denuncia;
import bo.aportaya.conversaciones.web.generado.modelo.EntradaDenuncia;
import bo.aportaya.conversaciones.web.generado.modelo.EntradaResolucion;
import bo.aportaya.conversaciones.web.generado.modelo.PaginaDeDenuncias;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.traza.Traza;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/**
 * CU-158 · denunciar un mensaje y moderarlo.
 *
 * <p>Archivo del lote L1 de la Ola 3 (docs/trabajo/2026-12-05-marketplace-socios/OLA-3/LOTES-OLA-3.md): cada lote
 * implementa solo sus rutas, sin tocar las de otro (regla 70.4.9). Mismo patron de cadena que publicidad
 * ({@code RutasDeResenasYSugerencias}): el controlador final hereda todas; las dependencias entran por setter.
 *
 * <p>Denunciar es de cualquier participante de la conversacion; listar y resolver exigen CONVERSACIONES_MODERAR.
 */
abstract class RutasDeModeracion extends RutasDeCarpetas {

    private ObjectProvider<CU158Denuncias> cu158;

    @Autowired
    void conModeracion(ObjectProvider<CU158Denuncias> cu158) {
        this.cu158 = cu158;
    }

    @Override
    @Permiso("PARTICIPANTE")
    @PermisoAlternativo("PORTAL_SOCIO")
    public ResponseEntity<Denuncia> denunciarMensaje(
            UUID conversacionId, UUID mensajeId, EntradaDenuncia entradaDenuncia) {
        Traza.marcarCasoDeUso("CU-158", mensajeId.toString());
        var v = cu158.getObject()
                .denunciar(
                        conversacionId,
                        mensajeId,
                        entradaDenuncia.getMotivo().getValue(),
                        entradaDenuncia.getDetalle(),
                        sesion().actual());
        return ResponseEntity.status(HttpStatus.CREATED).body(MapeoDeChat.denuncia(v));
    }

    @Override
    @Permiso("CONVERSACIONES_MODERAR")
    public ResponseEntity<PaginaDeDenuncias> listarDenunciasDeMensajes(String estado, Integer limite, String cursor) {
        Traza.marcarCasoDeUso("CU-158", "denuncias");
        return ResponseEntity.ok(MapeoDeChat.pagina(
                cu158.getObject().listar(estado, limite, cursor, RutasDeMensajes.ipDeLaPeticion(), sesion().actual())));
    }

    @Override
    @Permiso("CONVERSACIONES_MODERAR")
    public ResponseEntity<Denuncia> resolverDenunciaDeMensaje(UUID denunciaId, EntradaResolucion entradaResolucion) {
        Traza.marcarCasoDeUso("CU-158", denunciaId.toString());
        var v = cu158.getObject()
                .resolver(
                        denunciaId,
                        entradaResolucion.getDecision().getValue(),
                        entradaResolucion.getMotivo(),
                        sesion().actual());
        return ResponseEntity.ok(MapeoDeChat.denuncia(v));
    }
}
