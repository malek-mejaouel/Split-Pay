package com.splitpay.budget.config;

import java.util.List;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Proprietes de configuration specifiques au budget-service. */
@Getter
@Setter
@ConfigurationProperties(prefix = "budget")
public class BudgetProperties {

    private Rabbit rabbitmq = new Rabbit();
    private Events events = new Events();
    private Membership membership = new Membership();
    private Defaults defaults = new Defaults();

    @Getter
    @Setter
    public static class Rabbit {
        private String exchange = "splitpay.events";
        private String queue = "budget.queue";
        /** Cles de routing consommees, toutes publiees par l'expense-service. */
        private List<String> routingKeys = List.of("expense.created", "expense.updated", "expense.cancelled");
        private String deadLetterExchange = "splitpay.events.dlx";
        private String deadLetterQueue = "budget.queue.dlq";
        private String deadLetterRoutingKey = "budget.dead";
    }

    @Getter
    @Setter
    public static class Events {
        /** Valeur ecrite dans le champ "producer" de chaque enveloppe publiee. */
        private String producer = "budget-service";
    }

    @Getter
    @Setter
    public static class Membership {
        /**
         * Quand vrai, l'appartenance au groupe est verifiee aupres du user-service
         * (GET /api/groups/{id}/members). Desactive uniquement pour tester en
         * isolation (profil dev sans user-service).
         */
        private boolean enforcementEnabled = true;
    }

    @Getter
    @Setter
    public static class Defaults {
        /** Seuil d'alerte (en % du plafond d'une categorie) quand la requete n'en fournit pas. */
        private int alertThresholdPercent = 80;
    }
}
