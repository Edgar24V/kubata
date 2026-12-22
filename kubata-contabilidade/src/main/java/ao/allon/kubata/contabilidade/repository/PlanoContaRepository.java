package ao.allon.kubata.contabilidade.repository;

import ao.allon.kubata.contabilidade.domain.PlanoConta;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository("pdvPlanoContaRepository")
public interface PlanoContaRepository extends JpaRepository<PlanoConta, Long> {
    Optional<PlanoConta> findByCodigo(String codigo);
}
