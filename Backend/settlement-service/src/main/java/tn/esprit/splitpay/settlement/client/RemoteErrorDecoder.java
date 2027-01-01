package tn.esprit.splitpay.settlement.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import feign.Response;
import feign.Util;
import feign.codec.ErrorDecoder;
import lombok.RequiredArgsConstructor;
import tn.esprit.splitpay.settlement.exception.RemoteNotFoundException;
import tn.esprit.splitpay.settlement.exception.RemoteServiceException;
import tn.esprit.splitpay.settlement.exception.TransferRefusedException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** Turns HTTP errors from the remote services into business exceptions. */
@RequiredArgsConstructor
public class RemoteErrorDecoder implements ErrorDecoder {

    private final ObjectMapper objectMapper;
    private final ErrorDecoder fallback = new Default();

    @Override
    public Exception decode(String methodKey, Response response) {
        int status = response.status();
        String body = readBody(response);
        if (status == 422) {
            return new TransferRefusedException(extractReason(body));
        }
        if (status == 404) {
            return new RemoteNotFoundException("Remote resource not found (" + methodKey + ")");
        }
        if (status >= 500) {
            return new RemoteServiceException("Remote service error " + status + " (" + methodKey + ")");
        }
        return fallback.decode(methodKey, response);
    }

    private String readBody(Response response) {
        if (response.body() == null) {
            return null;
        }
        try {
            return Util.toString(response.body().asReader(StandardCharsets.UTF_8));
        } catch (IOException e) {
            return null;
        }
    }

    /** Takes "reason", then "message", then "error" from a JSON body; else the raw body. */
    private String extractReason(String body) {
        if (body == null || body.isBlank()) {
            return "TRANSFER_REFUSED";
        }
        try {
            JsonNode node = objectMapper.readTree(body);
            for (String field : new String[]{"reason", "message", "error"}) {
                if (node.hasNonNull(field)) {
                    return node.get(field).asText();
                }
            }
        } catch (IOException ignored) {
            // not JSON: use the raw text
        }
        return body.length() > 255 ? body.substring(0, 255) : body;
    }
}
