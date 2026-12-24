package ao.allon.kubata.core.repository;

import ao.allon.kubata.core.domain.ContaCorrente;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ContaCorrenteRepository extends JpaRepository<ContaCorrente, Long> {

    Optional<ContaCorrente> findByEmpresaIdAndTipoAndEntidadeId(
            Long empresaId, ContaCorrente.TipoContaCorrente tipo, Long entidadeId);

    List<ContaCorrente> findByTipoAndEntidadeId(
            ContaCorrente.TipoContaCorrente tipo, Long entidadeId);

    List<ContaCorrente> findByTipoOrderByDescricaoAsc(ContaCorrente.TipoContaCorrente tipo);
}
