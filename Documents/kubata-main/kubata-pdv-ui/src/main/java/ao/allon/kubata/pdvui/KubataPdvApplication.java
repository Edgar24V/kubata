package ao.allon.kubata.pdvui;

import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

@SpringBootApplication
@ComponentScan(
        basePackages = {
                "ao.allon.kubata.pdvui",
                "ao.allon.kubata.pdvservice",
                "ao.allon.kubata.faturacao",
                "ao.allon.kubata.contabilidade",
                "ao.allon.kubata.core"
        },
        // O KubataApplication do módulo faturacao não deve ser apanhado pelo scan:
        // os seus @EnableJpaRepositories/@EntityScan duplicariam os beans JPA.
        excludeFilters = {
                // O KubataApplication do módulo faturacao não deve ser apanhado pelo scan:
                // os seus @EnableJpaRepositories/@EntityScan duplicariam os beans JPA.
                @ComponentScan.Filter(
                        type = FilterType.REGEX,
                        pattern = "ao\\.allon\\.kubata\\.faturacao\\.KubataApplication"),
                // O customizer de porta da API de integração forçaria a porta 8080,
                // colidindo com as restantes aplicações Kubata no mesmo posto.
                @ComponentScan.Filter(
                        type = FilterType.REGEX,
                        pattern = "ao\\.allon\\.kubata\\.faturacao\\.config\\.ApiServerConfig"),
                // Evita conflito de beans/entidades legados (Imposto, MotivoIsencao) entre
                // kubata-contabilidade e kubata-faturacao.
                @ComponentScan.Filter(
                        type = FilterType.REGEX,
                        pattern = "ao\\.allon\\.kubata\\.contabilidade\\.config\\.ContabilidadeConfig"),
                @ComponentScan.Filter(
                        type = FilterType.REGEX,
                        pattern = "ao\\.allon\\.kubata\\.contabilidade\\.service\\.ImpostoService"),
                @ComponentScan.Filter(
                        type = FilterType.REGEX,
                        pattern = "ao\\.allon\\.kubata\\.contabilidade\\.repository\\.(Imposto|MotivoIsencao)Repository")
        })
@EntityScan(basePackages = {
        "ao.allon.kubata.core.domain",
        "ao.allon.kubata.faturacao.domain",
        "ao.allon.kubata.contabilidade.domain",
        "ao.allon.kubata.pdvservice.domain"
})
@EnableJpaRepositories(
        basePackages = {
                "ao.allon.kubata.core.repository",
                "ao.allon.kubata.faturacao.repository",
                "ao.allon.kubata.contabilidade.repository",
                "ao.allon.kubata.pdvservice.repository"
        },
        excludeFilters = @ComponentScan.Filter(
                type = FilterType.REGEX,
                pattern = "ao\\.allon\\.kubata\\.contabilidade\\.repository\\.(Imposto|MotivoIsencao)Repository")
)
public class KubataPdvApplication {
}
