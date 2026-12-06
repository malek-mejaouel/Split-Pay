package com.splitpay.savings.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Proprietes de configuration specifiques au service d'epargne.
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "savings")
public class SavingsProperties {

    private Rabbit rabbitmq = new Rabbit();
    private Goal goal = new Goal();
    private Kyc kyc = new Kyc();
    private Events events = new Events();

    @Getter
    @Setter
    public static class Rabbit {
        private String exchange = "splitpay.events";
        private String queue = "savings.queue";
        /** Cle de routing consommee par ce service ({@code user.registered}). */
        private String routingKey = "user.registered";
        private String deadLetterExchange = "splitpay.events.dlx";
        private String deadLetterQueue = "savings.queue.dlq";
        private String deadLetterRoutingKey = "savings.dead";
    }

    @Getter
    @Setter
    public static class Goal {
        /** Nombre maximum d'objectifs IN_PROGRESS par utilisateur. */
        private int maxInProgressPerUser = 10;
    }

    @Getter
    @Setter
    public static class Kyc {
        /**
         * Quand vrai, la creation d'un objectif est refusee tant que le KYC de
         * l'utilisateur n'est pas VALIDATED (verifie aupres du user-service).
         * Desactive uniquement en dev local.
         */
        private boolean enforcementEnabled = true;
    }

    @Getter
    @Setter
    public static class Events {
        /** Valeur ecrite dans le champ "producer" de chaque enveloppe publiee. */
        private String producer = "savings-service";
    }
}
