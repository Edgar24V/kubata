package ao.allon.kubata.core.service;

import ao.allon.kubata.core.domain.ContaCorrente;
import ao.allon.kubata.core.domain.Empresa;
import ao.allon.kubata.core.domain.MovimentoContaCorrente;
import ao.allon.kubata.core.repository.ContaCorrenteRepository;
import ao.allon.kubata.core.repository.EmpresaRepository;
import ao.allon.kubata.core.repository.MovimentoContaCorrenteRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Serviço de contas correntes de clientes e fornecedores.
 *
 * <p>É alimentado exclusivamente pelos listeners de integração automática
 * (Tesouraria) sobre eventos de domínio como {@code FaturaEmitidaEvent},
 * {@code CompraRegistadaEvent} e {@code RecebimentoRegistadoEvent}. Nenhum
 * módulo escreve diretamente nestas tabelas.</p>
 */
@Service
public class ContaCorrenteService {

    private final ContaCorrenteRepository contaCorrenteRepository;
    private final MovimentoContaCorrenteRepository movimentoRepository;
    private final EmpresaRepository empresaRepository;

    public ContaCorrenteService(ContaCorrenteRepository contaCorrenteRepository,
                                MovimentoContaCorrenteRepository movimentoRepository,
                                EmpresaRepository empresaRepository) {
        this.contaCorrenteRepository = contaCorrenteRepository;
        this.movimentoRepository = movimentoRepository;
        this.empresaRepository = empresaRepository;
    }

    /**
     * Obtém a conta corrente da entidade, criando-a se ainda não existir.
     * Se {@code empresaId} for nulo, assume a empresa predefinida ativa.
     */
    @Transactional
    public ContaCorrente obterOuCriar(Long empresaId, ContaCorrente.TipoContaCorrente tipo,
                                      Long entidadeId, String descricao) {
        if (tipo == null) {
            throw new IllegalArgumentException("O tipo de conta corrente é obrigatório.");
        }
        if (entidadeId == null) {
            throw new IllegalArgumentException("O identificador da entidade é obrigatório.");
        }
        Long empresa = resolverEmpresaId(empresaId);
        return contaCorrenteRepository.findByTipoAndEntidadeId(tipo, entidadeId).stream()
                .filter(c -> Objects.equals(c.getEmpresaId(), empresa))
                .findFirst()
                .orElseGet(() -> contaCorrenteRepository.save(new ContaCorrente(empresa, tipo, entidadeId, descricao)));
    }

    /**
     * Regista um movimento de conta corrente e devolve-o já persistido.
     * O documento de origem é sempre gravado para efeitos de rastreabilidade.
     */
    @Transactional
    public MovimentoContaCorrente lancar(Long empresaId,
                                         ContaCorrente.TipoContaCorrente tipoConta,
                                         Long entidadeId,
                                         MovimentoContaCorrente.TipoMovimentoContaCorrente tipoMovimento,
                                         BigDecimal valor,
                                         String documentoOrigem,
                                         String tipoDocumento,
                                         String descricao,
                                         LocalDate data,
                                         Long usuarioId) {
        if (tipoMovimento == null) {
            throw new IllegalArgumentException("O tipo de movimento é obrigatório.");
        }
        if (valor == null || valor.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("O valor do movimento deve ser positivo.");
        }
        ContaCorrente conta = obterOuCriar(empresaId, tipoConta, entidadeId, descricao);
        MovimentoContaCorrente movimento = new MovimentoContaCorrente(
                conta,
                tipoMovimento,
                valor,
                documentoOrigem,
                tipoDocumento,
                descricao,
                data != null ? data : LocalDate.now(),
                usuarioId);
        return movimentoRepository.save(movimento);
    }

    /** Saldo da conta corrente: total de débitos menos total de créditos. */
    @Transactional(readOnly = true)
    public BigDecimal saldo(Long contaCorrenteId) {
        BigDecimal debitos = movimentoRepository.sumValorByContaAndTipo(
                contaCorrenteId, MovimentoContaCorrente.TipoMovimentoContaCorrente.DEBITO);
        BigDecimal creditos = movimentoRepository.sumValorByContaAndTipo(
                contaCorrenteId, MovimentoContaCorrente.TipoMovimentoContaCorrente.CREDITO);
        return (debitos != null ? debitos : BigDecimal.ZERO)
                .subtract(creditos != null ? creditos : BigDecimal.ZERO);
    }

    @Transactional(readOnly = true)
    public List<MovimentoContaCorrente> extracto(Long contaCorrenteId, LocalDate inicio, LocalDate fim) {
        if (inicio != null && fim != null) {
            return movimentoRepository.findByContaCorrenteIdAndDataMovimentoBetweenOrderByDataMovimentoAscIdAsc(
                    contaCorrenteId, inicio, fim);
        }
        return movimentoRepository.findByContaCorrenteIdOrderByDataMovimentoAscIdAsc(contaCorrenteId);
    }

    @Transactional(readOnly = true)
    public Optional<ContaCorrente> findConta(Long empresaId, ContaCorrente.TipoContaCorrente tipo, Long entidadeId) {
        Long empresa = resolverEmpresaId(empresaId);
        return contaCorrenteRepository.findByTipoAndEntidadeId(tipo, entidadeId).stream()
                .filter(c -> Objects.equals(c.getEmpresaId(), empresa))
                .findFirst();
    }

    @Transactional(readOnly = true)
    public List<ContaCorrente> listar(ContaCorrente.TipoContaCorrente tipo) {
        return contaCorrenteRepository.findByTipoOrderByDescricaoAsc(tipo);
    }

    private Long resolverEmpresaId(Long empresaId) {
        if (empresaId != null) {
            return empresaId;
        }
        return empresaRepository.findFirstByPredefinidaTrueAndAtivaTrue()
                .map(Empresa::getId)
                .orElse(null);
    }
}
