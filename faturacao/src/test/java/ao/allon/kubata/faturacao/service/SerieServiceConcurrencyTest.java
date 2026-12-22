package ao.allon.kubata.faturacao.service;

import ao.allon.kubata.faturacao.domain.Serie;
import ao.allon.kubata.faturacao.domain.enums.TipoDocumento;
import ao.allon.kubata.faturacao.repository.ClienteRepository;
import ao.allon.kubata.faturacao.repository.FaturaRepository;
import ao.allon.kubata.faturacao.repository.SerieRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.Set;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SerieServiceConcurrencyTest {

    @Mock
    private SerieRepository serieRepository;
    @Mock
    private FaturaRepository faturaRepository;
    @Mock
    private ClienteRepository clienteRepository;

    @Test
    void zeroDuplicacaoDeNumerosSobConcorrencia() throws Exception {
        Serie serie = new Serie();
        serie.setId(1L);
        serie.setAtiva(true);
        serie.setAno(LocalDate.now().getYear());
        serie.setTipoDocumento(TipoDocumento.FATURA_RECIBO);
        serie.setUltimoNumero(0L);

        AtomicLong dbCounter = new AtomicLong(0L);
        when(serieRepository.findByIdForUpdate(1L)).thenAnswer(inv -> {
            Serie snapshot = new Serie();
            snapshot.setId(1L);
            snapshot.setAtiva(true);
            snapshot.setAno(LocalDate.now().getYear());
            snapshot.setTipoDocumento(TipoDocumento.FATURA_RECIBO);
            snapshot.setUltimoNumero(dbCounter.get());
            return java.util.Optional.of(snapshot);
        });
        when(serieRepository.save(any(Serie.class))).thenAnswer(inv -> {
            Serie saved = inv.getArgument(0);
            dbCounter.set(saved.getUltimoNumero());
            return saved;
        });

        SerieService service = new SerieService(serieRepository, faturaRepository, clienteRepository);

        int threads = 20;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        Set<Long> gerados = ConcurrentHashMap.newKeySet();

        for (int i = 0; i < threads; i++) {
            pool.submit(() -> {
                start.await();
                gerados.add(service.getProximoNumero(serie));
                return null;
            });
        }

        start.countDown();
        pool.shutdown();
        pool.awaitTermination(10, TimeUnit.SECONDS);

        assertEquals(threads, gerados.size());
        assertEquals(Long.valueOf(threads), dbCounter.get());
    }
}
