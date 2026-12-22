package ao.allon.kubata.contabilidade.repository;

import ao.allon.kubata.contabilidade.domain.LancamentoContabil;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository("pdvLancamentoContabilRepository")
public interface LancamentoContabilRepository extends JpaRepository<LancamentoContabil, Long> {
    Optional<LancamentoContabil> findByOrigemTipoAndOrigemId(String origemTipo, Long origemId);
    List<LancamentoContabil> findByEstado(LancamentoContabil.Estado estado);
}
