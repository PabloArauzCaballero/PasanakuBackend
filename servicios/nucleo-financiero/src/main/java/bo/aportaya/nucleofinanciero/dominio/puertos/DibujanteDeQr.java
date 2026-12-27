package bo.aportaya.nucleofinanciero.dominio.puertos;

import bo.aportaya.nucleofinanciero.dominio.CodigoDeComprobacion;

/** El QR que lleva a comprobar un extracto. Solo lleva el codigo: ni nombre, ni cuenta, ni importes. */
public interface DibujanteDeQr {

    /** @return la imagen en PNG */
    byte[] dibujar(CodigoDeComprobacion codigo);
}
