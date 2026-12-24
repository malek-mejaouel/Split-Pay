package tn.esprit.splitpay.recurring.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Proprietes de configuration specifiques au service de depenses recurrentes.
 * Miroir de {@code SavingsProperties} (savings-service) pour rester homogene
 * avec le reste du projet.
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "recurring")
public class RecurringProperties {

    private Rabbit rabbitmq = new Rabbit();
    private Events events = new Events();
    private Scheduler scheduler = new Scheduler();

    @Getter
    @Setter
    public static class Rabbit {
        private String exchange = "splitpay.events";
        private String queue = "recurring.queue";
        /** Cle de routing publiee (vers le notification-service). */
        private String publishRoutingKey = "recurring.occurrence.ready";
        /** Cle de routing consommee (publiee par le expense-service). */
        private String consumeRoutingKey = "expense.created";
        private String deadLetterExchange = "splitpay.events.dlx";
        private String deadLetterQueue = "recurring.queue.dlq";
        private String deadLetterRoutingKey = "recurring.dead";
    }

    @Getter
    @Setter
    public static class Events {
        /** Valeur ecrite dans le champ "producer" de chaque enveloppe publiee. */
        private String producer = "recurring-service";
    }

    @Getter
    @Setter
    public static class Scheduler {
        /** V1 : false. La planification automatique est une evolution future. */
        private boolean enabled = false;
    }
}
