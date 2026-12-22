package ao.allon.kubata.pdvservice.service;

import ao.allon.kubata.pdvservice.domain.PostoPdv;
import ao.allon.kubata.pdvservice.repository.PostoPdvRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
public class PostoPdvService {

    private final PostoPdvRepository postoPdvRepository;

    public PostoPdvService(PostoPdvRepository postoPdvRepository) {
        this.postoPdvRepository = postoPdvRepository;
    }

    @Transactional(readOnly = true)
    public List<PostoPdv> findAll() {
        return postoPdvRepository.findAll();
    }

    @Transactional(readOnly = true)
    public List<PostoPdv> findAtivos() {
        return postoPdvRepository.findByActiveTrueOrderByNome();
    }

    @Transactional(readOnly = true)
    public Optional<PostoPdv> findById(Long id) {
        return postoPdvRepository.findById(id);
    }

    @Transactional(readOnly = true)
    public Optional<PostoPdv> findByCodigo(String codigo) {
        return postoPdvRepository.findByCodigo(codigo);
    }

    @Transactional
    public PostoPdv save(PostoPdv posto) {
        if (posto.getCodigo() == null || posto.getCodigo().isBlank()) {
            throw new IllegalArgumentException("Código do posto é obrigatório.");
        }
        if (posto.getNome() == null || posto.getNome().isBlank()) {
            throw new IllegalArgumentException("Nome do posto é obrigatório.");
        }
        if (posto.getId() == null) {
            Optional<PostoPdv> existente = postoPdvRepository.findByCodigo(posto.getCodigo().trim());
            if (existente.isPresent()) {
                throw new IllegalArgumentException("Já existe um posto com o código " + posto.getCodigo());
            }
        }
        return postoPdvRepository.save(posto);
    }

    @Transactional
    public void desativar(Long id) {
        PostoPdv posto = postoPdvRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Posto não encontrado"));
        posto.setActive(false);
        postoPdvRepository.save(posto);
    }

    /**
     * Garante a existência de pelo menos um posto PDV padrão (MVP).
     */
    @Transactional
    public PostoPdv garantirPostoPadrao() {
        List<PostoPdv> ativos = postoPdvRepository.findByActiveTrueOrderByNome();
        if (!ativos.isEmpty()) {
            return ativos.get(0);
        }
        return postoPdvRepository.findByCodigo("PDV-01").orElseGet(() -> {
            PostoPdv padrao = new PostoPdv();
            padrao.setCodigo("PDV-01");
            padrao.setNome("Caixa Principal");
            padrao.setLocalizacao("Balcão 1");
            padrao.setPermitirStockNegativo(false);
            padrao.setActive(true);
            return postoPdvRepository.save(padrao);
        });
    }
}
