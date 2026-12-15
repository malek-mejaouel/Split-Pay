package tn.esprit.splitpay.settlement.dev;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.context.annotation.Profile;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Map;

/** TEMPORARY, "dev" profile only: records the events Settlement published (see {@link DevEventCapture}). */
@Component
@Profile("dev")
@RequiredArgsConstructor
public class DevEventListener {

    private final DevState state;
    private final ObjectMapper objectMapper;

    /** The JSON converter infers the parameter type, so the envelope is read as a plain map. */
    @RabbitListener(queues = "#{devEventsQueue.name}")
    public void capture(@Payload Map<String, Object> envelope,
                        @Header(AmqpHeaders.RECEIVED_ROUTING_KEY) String routingKey) throws JsonProcessingException {
        state.addEvent(new DevState.CapturedEvent(Instant.now(), routingKey, objectMapper.writeValueAsString(envelope)));
    }
}
