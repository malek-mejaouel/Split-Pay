package tn.esprit.splitpay.settlement.client;

import java.net.SocketTimeoutException;

final class RemoteFailures {

    private RemoteFailures() {
    }

    /**
     * True for a READ timeout: the request reached the remote service but the answer was lost.
     * A connect timeout means the request never arrived, so it is treated as "unavailable".
     */
    static boolean isReadTimeout(Throwable t) {
        for (Throwable c = t; c != null; c = c.getCause()) {
            if (c instanceof SocketTimeoutException) {
                String msg = c.getMessage() == null ? "" : c.getMessage().toLowerCase();
                return !msg.contains("connect");
            }
            if (c.getCause() == c) {
                break;
            }
        }
        return false;
    }
}
