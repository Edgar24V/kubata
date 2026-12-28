package ao.allon.kubata.pdvservice.repository;

import ao.allon.kubata.pdvservice.domain.PagamentoDocumento;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PagamentoDocumentoRepository extends JpaRepository<PagamentoDocumento, Long> {
    Optional<PagamentoDocumento> findFirstByIdempotencyKeyOrderById(String idempotencyKey);
    List<PagamentoDocumento> findByFaturaId(Long faturaId);
    List<PagamentoDocumento> findByCaixaId(Long caixaId);
}
