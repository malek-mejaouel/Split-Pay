package com.splitpay.expense.messaging;

import com.splitpay.expense.config.RabbitConfig;
import com.splitpay.expense.domain.ArchivedGroup;
import com.splitpay.expense.repository.ArchivedGroupRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Consomme GroupArchived : plus aucune nouvelle depense ne peut etre creee dans ce groupe. */
@Component
public class GroupArchivedConsumer {

    private static final Logger log = LoggerFactory.getLogger(GroupArchivedConsumer.class);

    private final ArchivedGroupRepository archivedGroupRepository;

    public GroupArchivedConsumer(ArchivedGroupRepository archivedGroupRepository) {
        this.archivedGroupRepository = archivedGroupRepository;
    }

    @RabbitListener(queues = RabbitConfig.GROUP_ARCHIVED_QUEUE)
    @Transactional
    public void onGroupArchived(GroupArchivedEvent event) {
        if (event == null || event.groupId() == null) {
            log.warn("GroupArchived recu sans groupId : message ignore");
            return;
        }
        if (!archivedGroupRepository.existsById(event.groupId())) {
            archivedGroupRepository.save(new ArchivedGroup(event.groupId()));
        }
        log.info("GroupArchived recu : le groupe {} est archive, nouvelles depenses interdites", event.groupId());
    }
}
