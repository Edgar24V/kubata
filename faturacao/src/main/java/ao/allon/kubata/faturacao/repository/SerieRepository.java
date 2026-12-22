package ao.allon.kubata.faturacao.repository;

import ao.allon.kubata.faturacao.domain.Serie;
import ao.allon.kubata.faturacao.domain.enums.TipoDocumento;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface SerieRepository extends JpaRepository<Serie, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM Serie s WHERE s.id = :id")
    Optional<Serie> findByIdForUpdate(@Param("id") Long id);
    
    List<Serie> findByTipoDocumento(TipoDocumento tipoDocumento);
    
    List<Serie> findByAtivaTrue();
    
    Optional<Serie> findByTipoDocumentoAndPadraoTrue(TipoDocumento tipoDocumento);
    
    boolean existsByDesignacaoAndTipoDocumentoAndAno(String designacao, TipoDocumento tipoDocumento, Integer ano);
}
