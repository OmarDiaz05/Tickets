package fes.proyecto.tickets.ptickets.repositories;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import fes.proyecto.tickets.ptickets.entities.FolioConsecutivo;

import jakarta.persistence.LockModeType;

public interface IFolioConsecutivoRepository extends JpaRepository<FolioConsecutivo, Integer> {

    /**
     * Fila del año con bloqueo de escritura (SELECT ... FOR UPDATE): otra transacción que pida la misma
     * fila espera hasta que esta confirme o se revierta.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT f FROM FolioConsecutivo f WHERE f.anio = :anio")
    Optional<FolioConsecutivo> bloquearPorAnio(@Param("anio") int anio);
}
